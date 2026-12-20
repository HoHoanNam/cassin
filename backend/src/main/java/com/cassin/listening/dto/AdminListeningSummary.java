package com.cassin.listening.dto;

import java.time.Instant;

import com.cassin.grammar.CefrLevel;
import com.cassin.listening.ListeningKind;
import com.cassin.listening.ListeningStatus;

/** [THÊM] Một dòng trong danh sách bài nghe của admin. */
public record AdminListeningSummary(Long id, String slug, ListeningKind kind, CefrLevel level, String title,
    String topic, ListeningStatus status, double durationSeconds, int audioBytes, String audioUrl, long attempts,
    Instant publishedAt) {
}
