package com.cassin.chat.socket;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import com.cassin.auth.AccountStateCache;
import com.cassin.auth.AuthUser;
import com.cassin.auth.JwtService;
import com.cassin.chat.ChatNotifier;
import com.cassin.user.Role;

import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;

/**
 * [THÊM] Cổng an ninh của WebSocket: mọi khung STOMP từ trình duyệt đều đi qua đây TRƯỚC khi tới controller.
 *
 *   Trình duyệt                     StompAuthInterceptor                       Kết quả
 *   CONNECT  Authorization: Bearer  → kiểm JWT như REST → gắn StompPrincipal   ✓ / ERROR + đóng kết nối
 *   SUBSCRIBE /user/queue/chat      → ai đăng nhập cũng được (chỉ nhận tin CỦA MÌNH)
 *   SUBSCRIBE /topic/admin/chat     → chỉ ADMIN                                 học viên → ERROR
 *   SUBSCRIBE /topic/khác           → từ chối (danh sách trắng)
 *
 * Vì sao không dùng JwtAuthenticationFilter của REST? Trình duyệt KHÔNG cho JavaScript gắn header
 * Authorization vào yêu cầu mở WebSocket. Nên handshake HTTP để mở (permitAll ở SecurityConfig),
 * token đi trong khung CONNECT đầu tiên, và chưa CONNECT hợp lệ thì không làm được gì.
 */
@Component
@RequiredArgsConstructor
public class StompAuthInterceptor implements ChannelInterceptor {
  private static final String BEARER = "Bearer ";

  private final JwtService jwtService;
  // [THÊM] Tài khoản bị khóa / xóa: không cho kết nối, không cho gửi tiếp trên kết nối đang mở
  private final AccountStateCache accountStates;

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    if (accessor == null || accessor.getCommand() == null) {
      return message; // heartbeat
    }
    StompCommand command = accessor.getCommand();
    if (command == StompCommand.CONNECT) {
      accessor.setUser(new StompPrincipal(authenticate(accessor.getFirstNativeHeader("Authorization"))));
      return message;
    }
    if (command == StompCommand.DISCONNECT) {
      return message;
    }
    if (!(accessor.getUser() instanceof StompPrincipal principal)) {
      throw new MessageDeliveryException("Chưa đăng nhập");
    }
    requireActive(principal.user()); // [THÊM]
    if (command == StompCommand.SUBSCRIBE) {
      checkSubscription(accessor.getDestination(), principal.user());
    }
    return message;
  }

  private AuthUser authenticate(String header) {
    if (header == null || !header.startsWith(BEARER)) {
      throw new MessageDeliveryException("Thiếu access token");
    }
    try {
      AuthUser user = jwtService.parse(header.substring(BEARER.length()).trim());
      requireActive(user); // [THÊM]
      return user;
    } catch (JwtException | IllegalArgumentException e) {
      // Hết hạn / sai chữ ký: client lấy token mới (refresh) rồi kết nối lại.
      throw new MessageDeliveryException("Access token không hợp lệ hoặc đã hết hạn");
    }
  }

  /**
   * [THÊM] WebSocket sống lâu hơn access token: kiểm lại ở mỗi khung tin rằng tài khoản còn, không bị khóa
   * và [SỬA] thiết bị này chưa bị đăng xuất.
   */
  private void requireActive(AuthUser user) {
    if (accountStates.get(user.id(), user.sessionId()).filter(s -> !s.locked()).isEmpty()) {
      throw new MessageDeliveryException("Tài khoản đã bị khóa, bị đăng xuất hoặc không còn tồn tại");
    }
  }

  static void checkSubscription(String destination, AuthUser user) {
    if (destination == null) {
      throw new MessageDeliveryException("Thiếu destination");
    }
    boolean allowed = switch (destination) {
      case "/user" + ChatNotifier.USER_QUEUE, "/user/queue/errors", ChatNotifier.PRESENCE_TOPIC -> true;
      case ChatNotifier.ADMIN_TOPIC -> user.role() == Role.ADMIN;
      default -> false;
    };
    if (!allowed) {
      throw new MessageDeliveryException("Không được nghe " + destination);
    }
  }
}
