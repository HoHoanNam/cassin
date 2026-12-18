package com.cassin.chat;

import java.time.Instant;

import com.cassin.user.User;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [THÊM] Cuộc trò chuyện giữa MỘT học viên và đội admin (V20). Mỗi học viên có đúng 1 dòng.
 *
 * Trạng thái đã đọc của mỗi phía là "đọc tới tin id nào" (chỉ tăng, không giảm):
 *
 *   tin: 101 102 103 104 105
 *                 ▲         ▲
 *   adminLastReadId=103     userLastReadId=105  → admin còn 2 tin chưa đọc (104, 105 nếu do học viên gửi)
 */
@Entity
@Table(name = "chat_conversations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatConversation {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false, unique = true, updatable = false)
  private User user;

  @Column(name = "last_message_at")
  private Instant lastMessageAt;

  @Column(name = "user_last_read_id", nullable = false)
  private long userLastReadId;

  @Column(name = "admin_last_read_id", nullable = false)
  private long adminLastReadId;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  public static ChatConversation start(User user, Instant now) {
    ChatConversation conversation = new ChatConversation();
    conversation.user = user;
    conversation.createdAt = now;
    return conversation;
  }

  /** Có tin mới: cập nhật thời điểm (để sắp hộp thư) và người gửi coi như đã đọc tới tin của chính mình. */
  void onMessage(ChatMessage message) {
    lastMessageAt = message.getCreatedAt();
    markRead(message.isFromAdmin(), message.getId());
  }

  /**
   * Đánh dấu đã đọc tới tin {@code messageId}. Chỉ tiến lên: client gửi id cũ (2 tab, mạng chậm) thì bỏ qua.
   *
   * @return true nếu thật sự thay đổi (để biết có cần báo cho phía bên kia "Đã xem" không)
   */
  boolean markRead(boolean byAdmin, long messageId) {
    if (byAdmin) {
      if (messageId <= adminLastReadId) {
        return false;
      }
      adminLastReadId = messageId;
    } else {
      if (messageId <= userLastReadId) {
        return false;
      }
      userLastReadId = messageId;
    }
    return true;
  }

  public long lastReadIdOf(boolean admin) {
    return admin ? adminLastReadId : userLastReadId;
  }
}
