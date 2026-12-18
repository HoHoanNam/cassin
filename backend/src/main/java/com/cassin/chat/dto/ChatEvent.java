package com.cassin.chat.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * [THÊM] Sự kiện realtime đẩy qua WebSocket. Một kiểu duy nhất, phân biệt bằng {@code type}:
 *
 *   MESSAGE  tin mới                         → message
 *   TYPING   phía kia đang soạn tin          → conversationId, fromAdmin
 *   READ     phía kia đã đọc tới tin nào     → conversationId, fromAdmin (ai đọc), lastReadId
 *   PRESENCE admin vào / rời Cassin          → adminOnline
 *
 * Field không dùng = null và không xuất hiện trong JSON.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChatEvent(
    Type type,
    Long conversationId,
    ChatMessageResponse message,
    Boolean fromAdmin,
    Long lastReadId,
    Boolean adminOnline) {

  public enum Type { MESSAGE, TYPING, READ, PRESENCE }

  public static ChatEvent message(ChatMessageResponse message) {
    return new ChatEvent(Type.MESSAGE, message.conversationId(), message, message.fromAdmin(), null, null);
  }

  public static ChatEvent typing(Long conversationId, boolean fromAdmin) {
    return new ChatEvent(Type.TYPING, conversationId, null, fromAdmin, null, null);
  }

  public static ChatEvent read(Long conversationId, boolean byAdmin, long lastReadId) {
    return new ChatEvent(Type.READ, conversationId, null, byAdmin, lastReadId, null);
  }

  public static ChatEvent presence(boolean adminOnline) {
    return new ChatEvent(Type.PRESENCE, null, null, null, null, adminOnline);
  }
}
