package com.cassin.user.admin;

import java.sql.Date;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.cassin.user.admin.dto.LearningStats;

import lombok.RequiredArgsConstructor;

/**
 * [THÊM] Đếm dữ liệu học tập của một người trong MỘT câu SQL (mỗi cột là một truy vấn con theo user_id).
 * Dùng SQL thuần thay vì JPA: chỉ cần con số, không cần nạp entity; mọi bảng đều có index theo user_id.
 */
@Component
@RequiredArgsConstructor
class LearningStatsQuery {
  private static final String SQL = """
      SELECT
        (SELECT count(*) FROM decks d WHERE d.owner_id = :id)                                   AS decks,
        (SELECT count(*) FROM words w WHERE w.owner_id = :id)                                   AS words,
        (SELECT count(*) FROM card_progresses p WHERE p.user_id = :id)                          AS learning_cards,
        (SELECT count(*) FROM review_events r WHERE r.user_id = :id)                            AS reviews,
        (SELECT count(*) FROM quiz_attempts q WHERE q.user_id = :id)                            AS quiz_attempts,
        (SELECT count(*) FROM reading_attempts a WHERE a.user_id = :id AND a.submitted_at IS NOT NULL)
                                                                                                AS reading_submitted,
        (SELECT count(*) FROM listening_attempts l WHERE l.user_id = :id)                       AS listening_attempts,
        (SELECT count(DISTINCT b.badge_code) FROM user_badges b WHERE b.user_id = :id)          AS badges,
        (SELECT count(*) FROM study_days s WHERE s.user_id = :id)                               AS study_days,
        (SELECT max(s.study_date) FROM study_days s WHERE s.user_id = :id)                      AS last_study_day,
        (SELECT count(*) FROM content_reports c WHERE c.reporter_id = :id)                      AS reports
      """.replace(":id", "?");

  private final JdbcTemplate jdbc;

  LearningStats of(Long userId) {
    Object[] args = new Object[11];
    java.util.Arrays.fill(args, userId);
    return jdbc.queryForObject(SQL, (rs, row) -> {
      Date last = rs.getDate("last_study_day");
      return new LearningStats(rs.getLong("decks"), rs.getLong("words"), rs.getLong("learning_cards"),
          rs.getLong("reviews"), rs.getLong("quiz_attempts"), rs.getLong("reading_submitted"),
          rs.getLong("listening_attempts"), rs.getLong("badges"), rs.getLong("study_days"),
          last == null ? null : last.toLocalDate(), rs.getLong("reports"));
    }, args);
  }
}
