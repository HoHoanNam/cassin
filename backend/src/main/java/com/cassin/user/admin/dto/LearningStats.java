package com.cassin.user.admin.dto;

import java.time.LocalDate;

/**
 * [THÊM] Thống kê học tập của một người (trang chi tiết). Đếm trực tiếp từ các bảng, không lưu riêng.
 *
 * @param decks             bộ từ cá nhân đã tạo
 * @param words             từ trong sổ từ cá nhân
 * @param learningCards     nghĩa đang học (có tiến độ ôn tập)
 * @param reviews           tổng số lượt ôn thẻ
 * @param quizAttempts      lượt làm quiz ngữ pháp
 * @param readingSubmitted  bài đọc đã nộp
 * @param listeningAttempts lượt nộp bài nghe
 * @param badges            huy hiệu đã đạt
 * @param studyDays         số ngày có học
 * @param lastStudyDay      ngày học gần nhất (null = chưa học)
 * @param reports           báo lỗi nội dung đã gửi
 */
public record LearningStats(long decks, long words, long learningCards, long reviews, long quizAttempts,
    long readingSubmitted, long listeningAttempts, long badges, long studyDays, LocalDate lastStudyDay,
    long reports) {
}
