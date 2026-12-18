package com.cassin.chat;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import com.cassin.chat.dto.ChatEvent;

import lombok.RequiredArgsConstructor;

/**
 * [THÊM] Đẩy sự kiện chat tới đúng người. Ba "địa chỉ" (destination):
 *
 *   /user/{userId}/queue/chat  → MỘT học viên (mọi tab đang mở của người đó)
 *   /topic/admin/chat          → MỌI admin đang mở trang (chỉ ADMIN được subscribe, xem StompAuthInterceptor)
 *   /topic/chat/presence       → mọi người đã đăng nhập: admin online / offline
 *
 * convertAndSendToUser("42", "/queue/chat", ...) được Spring đổi thành địa chỉ riêng của các phiên
 * WebSocket mà Principal.getName() = "42", nên học viên khác không thể nghe lén dù đoán được đường dẫn.
 */
@Component
@RequiredArgsConstructor
public class ChatNotifier {
  public static final String USER_QUEUE = "/queue/chat";
  public static final String ADMIN_TOPIC = "/topic/admin/chat";
  public static final String PRESENCE_TOPIC = "/topic/chat/presence";

  private final SimpMessagingTemplate broker;

  public void message(ChatService.Sent sent) {
    ChatEvent event = ChatEvent.message(sent.message());
    toUser(sent.ownerUserId(), event);
    toAdmins(event);
  }

  public void read(ChatService.Read read, boolean byAdmin) {
    ChatEvent event = ChatEvent.read(read.conversationId(), byAdmin, read.lastReadId());
    // Gửi cả 2 phía dù ai đọc: phía còn lại thấy "Đã xem", phía đọc đồng bộ số chưa đọc giữa các tab
    // (học viên mở 2 tab, admin khác cùng xem hộp thư).
    toAdmins(event);
    toUser(read.ownerUserId(), event);
  }

  public void typingFromUser(Long conversationId) {
    toAdmins(ChatEvent.typing(conversationId, false));
  }

  public void typingFromAdmin(Long conversationId, Long ownerUserId) {
    toUser(ownerUserId, ChatEvent.typing(conversationId, true));
  }

  public void presence(boolean adminOnline) {
    broker.convertAndSend(PRESENCE_TOPIC, ChatEvent.presence(adminOnline));
  }

  private void toUser(Long userId, ChatEvent event) {
    broker.convertAndSendToUser(String.valueOf(userId), USER_QUEUE, event);
  }

  private void toAdmins(ChatEvent event) {
    broker.convertAndSend(ADMIN_TOPIC, event);
  }
}
