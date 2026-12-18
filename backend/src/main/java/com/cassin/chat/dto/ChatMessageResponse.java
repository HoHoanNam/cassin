package com.cassin.chat.dto;

import java.time.Instant;

import com.cassin.chat.ChatMessage;

/**
 * [THÊM] Một tin nhắn gửi cho client (REST lẫn WebSocket).
 * clientId: mã tạm do người GỬI tự sinh, gửi kèm lúc gửi; server trả lại nguyên vẹn để client
 * thay bong bóng "đang gửi" bằng tin thật. Tin tải từ lịch sử thì clientId = null.
 */
public record ChatMessageResponse(
    Long id,
    Long conversationId,
    boolean fromAdmin,
    String senderName,
    String body,
    Instant createdAt,
    String clientId) {

  public static final String SUPPORT_NAME = "Cassin hỗ trợ";

  public static ChatMessageResponse of(ChatMessage message, String clientId) {
    String senderName = message.getSender() == null ? SUPPORT_NAME : message.getSender().getDisplayName();
    return new ChatMessageResponse(message.getId(), message.getConversation().getId(), message.isFromAdmin(),
        senderName, message.getBody(), message.getCreatedAt(), clientId);
  }
}
