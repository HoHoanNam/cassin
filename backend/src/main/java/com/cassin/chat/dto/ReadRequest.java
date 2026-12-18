package com.cassin.chat.dto;

/** [THÊM] /app/chat.read: đã đọc tới tin {@code lastMessageId}. Học viên bỏ trống conversationId. */
public record ReadRequest(Long conversationId, Long lastMessageId) {}
