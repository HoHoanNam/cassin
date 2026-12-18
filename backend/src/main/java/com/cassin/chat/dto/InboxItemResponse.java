package com.cassin.chat.dto;

import java.time.Instant;

/** [THÊM] Một cuộc trò chuyện trong hộp thư admin. */
public record InboxItemResponse(
    Long conversationId,
    Long userId,
    String displayName,
    String email,
    String avatarUrl,
    Instant lastMessageAt,
    String lastMessagePreview,
    boolean lastMessageFromAdmin,
    long unread,
    long userLastReadId) {}
