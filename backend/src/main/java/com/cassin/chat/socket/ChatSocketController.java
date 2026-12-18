package com.cassin.chat.socket;

import java.security.Principal;

import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import com.cassin.auth.AuthUser;
import com.cassin.chat.ChatNotifier;
import com.cassin.chat.ChatService;
import com.cassin.chat.dto.ReadRequest;
import com.cassin.chat.dto.SendMessageRequest;
import com.cassin.chat.dto.TypingRequest;
import com.cassin.common.BusinessException;
import com.cassin.common.dto.ErrorResponse;
import com.cassin.user.Role;

import lombok.RequiredArgsConstructor;

/**
 * [THÊM] Nhận khung STOMP từ trình duyệt, giống @RestController nhưng cho WebSocket.
 *
 *   SEND /app/chat.send   {conversationId?, body, clientId}  → lưu tin, đẩy cho học viên + mọi admin
 *   SEND /app/chat.typing {conversationId?}                  → báo "đang soạn tin" cho phía bên kia
 *   SEND /app/chat.read   {conversationId?, lastMessageId}   → đánh dấu đã đọc, báo "Đã xem"
 *
 * Học viên không gửi conversationId (luôn là cuộc của mình, không thể gửi vào cuộc của người khác).
 * Admin bắt buộc gửi conversationId.
 */
@Controller
@RequiredArgsConstructor
public class ChatSocketController {
  private final ChatService chat;
  private final ChatNotifier notifier;

  @MessageMapping("chat.send")
  public void send(@Payload SendMessageRequest request, Principal principal) {
    AuthUser user = userOf(principal);
    ChatService.Sent sent = user.role() == Role.ADMIN
        ? chat.sendAsAdmin(user, request.conversationId(), request.body(), request.clientId())
        : chat.sendAsUser(user, request.body(), request.clientId());
    notifier.message(sent); // transaction của chat.send... đã commit ở dòng trên
  }

  @MessageMapping("chat.typing")
  public void typing(@Payload(required = false) TypingRequest request, Principal principal) {
    AuthUser user = userOf(principal);
    if (user.role() == Role.ADMIN) {
      if (request != null && request.conversationId() != null) {
        notifier.typingFromAdmin(request.conversationId(), chat.ownerOf(request.conversationId()));
      }
    } else {
      chat.conversationIdOf(user.id()).ifPresent(notifier::typingFromUser);
    }
  }

  @MessageMapping("chat.read")
  public void read(@Payload ReadRequest request, Principal principal) {
    AuthUser user = userOf(principal);
    boolean admin = user.role() == Role.ADMIN;
    (admin ? chat.markReadAsAdmin(user, request.conversationId(), request.lastMessageId())
        : chat.markReadAsUser(user.id(), request.lastMessageId()))
        .ifPresent(read -> notifier.read(read, admin));
  }

  /** Lỗi nghiệp vụ (tin trống, quá dài...) chỉ gửi lại cho đúng phiên đã gây lỗi. */
  @MessageExceptionHandler(BusinessException.class)
  @SendToUser(destinations = "/queue/errors", broadcast = false)
  public ErrorResponse onError(BusinessException e) {
    return new ErrorResponse(e.getCode(), e.getMessage(), java.util.Map.of());
  }

  private static AuthUser userOf(Principal principal) {
    return ((StompPrincipal) principal).user();
  }
}
