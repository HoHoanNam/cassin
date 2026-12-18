package com.cassin.chat.dto;

import java.time.Instant;

/** [THÊM] Một dòng hộp thư admin, đọc thẳng từ JPQL (ChatConversationRepository.findInbox). */
public record ConversationRow(
    Long conversationId,
    Long userId,
    String displayName,
    String email,
    String avatarUrl,
    Instant lastMessageAt,
    long userLastReadId,
    long unread) {}
