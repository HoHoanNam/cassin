package com.cassin.listening;

/** [THÊM] Điểm cao nhất + số lần nộp của MỘT học viên cho một bài (gom bằng một câu SQL). */
public record ListeningBestScore(Long exerciseId, Integer bestScore, Long attempts) {
}
