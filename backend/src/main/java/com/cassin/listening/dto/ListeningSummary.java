package com.cassin.listening.dto;

import com.cassin.grammar.CefrLevel;
import com.cassin.listening.ListeningKind;

/**
 * [THÊM] Một dòng trong danh sách bài nghe của học viên.
 *
 * @param bestScore null = chưa nộp lần nào
 */
public record ListeningSummary(Long id, ListeningKind kind, CefrLevel level, String title, String topic,
    double durationSeconds, int questionCount, Integer bestScore, long attempts) {
}
