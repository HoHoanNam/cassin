package com.cassin.listening;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.cassin.user.User;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [THÊM] Một lần nộp bài nghe. Khác đọc hiểu: không có "lượt đang làm dở" (nghe xong trả lời luôn),
 * nên tạo lượt = chấm luôn. Nghe lại bài = một lượt mới, điểm cao nhất được giữ ở danh sách.
 */
@Entity
@Table(name = "listening_attempts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ListeningAttempt {
  /** Chữ học viên gõ dài hơn mức này thì cắt (đáp án thật tối đa 3 từ + 1 số). */
  static final int MAX_TEXT = 200;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "exercise_id", nullable = false)
  private ListeningExercise exercise;

  @Column(nullable = false)
  private int score;

  @Column(nullable = false)
  private int total;

  @Column(name = "submitted_at", nullable = false)
  private Instant submittedAt;

  @ElementCollection
  @CollectionTable(name = "listening_attempt_answers", joinColumns = @JoinColumn(name = "attempt_id"))
  @OrderColumn(name = "position")
  private List<ListeningAnswer> answers = new ArrayList<>();

  /**
   * Chấm và tạo lượt nộp. Câu không có trong inputs = bỏ trống.
   *
   * @param inputs key = id câu hỏi. Id lạ → IllegalArgumentException (service đổi thành 400)
   */
  public static ListeningAttempt grade(User user, ListeningExercise exercise, Map<Long, Input> inputs, Instant now) {
    inputs.keySet().forEach(exercise::question);
    ListeningAttempt attempt = new ListeningAttempt();
    attempt.user = user;
    attempt.exercise = exercise;
    attempt.submittedAt = now;
    int correct = 0;
    for (ListeningQuestion q : exercise.getQuestions()) {
      Input input = inputs.getOrDefault(q.getId(), new Input(null, null));
      String text = input.text() == null ? null
          : input.text().length() > MAX_TEXT ? input.text().substring(0, MAX_TEXT) : input.text();
      Integer choice = q.getType() == ListeningQuestionType.MCQ ? input.choice() : null;
      ListeningQuestion.Outcome outcome = q.grade(choice, q.getType() == ListeningQuestionType.BLANK ? text : null);
      attempt.answers.add(new ListeningAnswer(q.getId(), choice,
          q.getType() == ListeningQuestionType.BLANK ? text : null, outcome));
      if (outcome.correct()) {
        correct++;
      }
    }
    attempt.score = correct;
    attempt.total = exercise.getQuestions().size();
    return attempt;
  }

  public boolean isOwnedBy(Long userId) {
    return user.getId().equals(userId);
  }

  public List<ListeningAnswer> getAnswers() {
    return Collections.unmodifiableList(answers);
  }

  /** Câu trả lời học viên gửi lên: MCQ dùng choice, BLANK dùng text. */
  public record Input(Integer choice, String text) {
  }
}
