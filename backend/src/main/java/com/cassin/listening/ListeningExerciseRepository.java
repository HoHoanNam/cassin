package com.cassin.listening;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cassin.grammar.CefrLevel;

public interface ListeningExerciseRepository extends JpaRepository<ListeningExercise, Long> {

  /** Thứ tự cố định để "Bài tiếp theo" luôn giống nhau: trình độ → loại → mã dataset → id. */
  @Query("""
      select e from ListeningExercise e
      where e.status = :status
        and (:level is null or e.level = :level)
        and (:kind is null or e.kind = :kind)
      order by e.level, e.kind, e.slug nulls last, e.id
      """)
  List<ListeningExercise> findAllBy(@Param("status") ListeningStatus status, @Param("level") CefrLevel level,
      @Param("kind") ListeningKind kind);

  @Query("""
      select e from ListeningExercise e
      where (:status is null or e.status = :status)
        and (:level is null or e.level = :level)
        and (:kind is null or e.kind = :kind)
      order by e.level, e.kind, e.slug nulls last, e.id
      """)
  List<ListeningExercise> findForAdmin(@Param("status") ListeningStatus status, @Param("level") CefrLevel level,
      @Param("kind") ListeningKind kind);

  boolean existsBySlug(String slug);

  Optional<ListeningExercise> findBySlug(String slug);
}
