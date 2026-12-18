package com.cassin.listening;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cassin.common.BusinessException;
import com.cassin.grammar.CefrLevel;
import com.cassin.listening.dto.ListeningResult;
import com.cassin.listening.dto.ListeningSubmitRequest;
import com.cassin.listening.dto.ListeningSummary;
import com.cassin.listening.dto.ListeningView;
import com.cassin.user.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * [THÊM] Luyện nghe, phía HỌC VIÊN.
 *
 * Luật:
 *   1. chỉ thấy bài PUBLISHED; bài nháp / lưu trữ coi như không tồn tại     → 404 LISTENING_NOT_FOUND
 *   2. nộp: câu lạ, gửi trùng một câu, chọn lựa chọn không có                → 400 INVALID_ANSWER
 *   3. nộp bao nhiêu lần cũng được; danh sách hiện điểm CAO NHẤT + số lần nộp
 *   4. kết quả của lượt nộp của người khác coi như không tồn tại             → 404 ATTEMPT_NOT_FOUND
 */
@Service
@RequiredArgsConstructor
public class ListeningService {
  private final ListeningExerciseRepository exerciseRepository;
  private final ListeningAttemptRepository attemptRepository;
  private final UserRepository userRepository;
  private final ListeningMapper mapper;
  private final Clock clock;

  /** Toàn bộ bài đã publish (vài trăm dòng nhẹ, không cần phân trang). level / kind bỏ trống = tất cả. */
  @Transactional(readOnly = true)
  public List<ListeningSummary> list(CefrLevel level, ListeningKind kind, Long userId) {
    Map<Long, ListeningBestScore> best = bestScores(userId);
    return exerciseRepository.findAllBy(ListeningStatus.PUBLISHED, level, kind).stream()
        .map(e -> mapper.toSummary(e, best.get(e.getId())))
        .toList();
  }

  @Transactional(readOnly = true)
  public ListeningView get(Long exerciseId) {
    return mapper.toView(findPublished(exerciseId));
  }

  @Transactional
  public ListeningResult submit(Long exerciseId, ListeningSubmitRequest request, Long userId) {
    ListeningExercise exercise = findPublished(exerciseId);
    Map<Long, ListeningAttempt.Input> inputs = new HashMap<>();
    for (ListeningSubmitRequest.Answer answer : request.answers()) {
      if (inputs.put(answer.questionId(), new ListeningAttempt.Input(answer.choice(), answer.text())) != null) {
        throw invalidAnswer("Câu hỏi " + answer.questionId() + " được gửi hai lần");
      }
    }
    ListeningAttempt attempt;
    try {
      attempt = ListeningAttempt.grade(userRepository.getReferenceById(userId), exercise, inputs, Instant.now(clock));
    } catch (IllegalArgumentException ex) {
      throw invalidAnswer(ex.getMessage());
    }
    attemptRepository.save(attempt);
    return toResult(attempt, userId);
  }

  /** Xem lại kết quả một lượt đã nộp. */
  @Transactional(readOnly = true)
  public ListeningResult result(Long attemptId, Long userId) {
    ListeningAttempt attempt = attemptRepository.findById(attemptId)
        .filter(a -> a.isOwnedBy(userId))
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Không tìm thấy lượt nộp bài"));
    return toResult(attempt, userId);
  }

  // ─────────────── helpers ───────────────

  private ListeningResult toResult(ListeningAttempt attempt, Long userId) {
    ListeningExercise e = attempt.getExercise();
    ListeningBestScore best = bestScores(userId).get(e.getId());
    Integer bestScore = best == null ? attempt.getScore() : Math.max(best.bestScore(), attempt.getScore());
    return mapper.toResult(attempt, bestScore, nextId(e));
  }

  /** Bài kế tiếp cùng trình độ + cùng loại theo thứ tự danh sách. */
  private Long nextId(ListeningExercise current) {
    List<ListeningExercise> same = exerciseRepository.findAllBy(ListeningStatus.PUBLISHED, current.getLevel(),
        current.getKind());
    for (int i = 0; i < same.size() - 1; i++) {
      if (same.get(i).getId().equals(current.getId())) {
        return same.get(i + 1).getId();
      }
    }
    return null;
  }

  private Map<Long, ListeningBestScore> bestScores(Long userId) {
    return attemptRepository.findBestScores(userId).stream()
        .collect(Collectors.toMap(ListeningBestScore::exerciseId, Function.identity()));
  }

  private ListeningExercise findPublished(Long exerciseId) {
    return exerciseRepository.findById(exerciseId)
        .filter(ListeningExercise::isPublished) // luật 1
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "LISTENING_NOT_FOUND", "Không tìm thấy bài nghe"));
  }

  private static BusinessException invalidAnswer(String message) {
    return new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ANSWER", message);
  }
}
