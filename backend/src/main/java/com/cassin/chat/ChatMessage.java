package com.cassin.chat;

import java.time.Instant;

import com.cassin.user.User;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** [THÊM] Một tin nhắn (V20). Không sửa, không xóa: chỉ thêm mới. */
@Entity
@Table(name = "chat_messages")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage {
  public static final int MAX_LENGTH = 2000;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "conversation_id", nullable = false, updatable = false)
  private ChatConversation conversation;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "sender_id", updatable = false)
  private User sender;

  @Column(name = "from_admin", nullable = false, updatable = false)
  private boolean fromAdmin;

  @Column(nullable = false, length = MAX_LENGTH, updatable = false)
  private String body;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  static ChatMessage of(ChatConversation conversation, User sender, boolean fromAdmin, String body, Instant now) {
    ChatMessage message = new ChatMessage();
    message.conversation = conversation;
    message.sender = sender;
    message.fromAdmin = fromAdmin;
    message.body = body;
    message.createdAt = now;
    return message;
  }
}
