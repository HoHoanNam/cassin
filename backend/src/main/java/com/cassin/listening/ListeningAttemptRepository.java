package com.cassin.listening;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ListeningAttemptRepository extends JpaRepository<ListeningAttempt, Long> {

  /** Bài đã có người nộp → không xóa được, chỉ lưu trữ. */
  boolean existsByExerciseId(Long exerciseId);

  /** Điểm cao nhất + số lần nộp của học viên cho MỌI bài trong một câu SQL (tránh N+1). */
  @Query("""
      select new com.cassin.listening.ListeningBestScore(a.exercise.id, max(a.score), count(a))
      from ListeningAttempt a
      where a.user.id = :userId
      group by a.exercise.id
      """)
  List<ListeningBestScore> findBestScores(@Param("userId") Long userId);

  /** Số lượt nộp của mỗi bài (trang admin). */
  @Query("select a.exercise.id, count(a) from ListeningAttempt a group by a.exercise.id")
  List<Object[]> countByExercise();
}
