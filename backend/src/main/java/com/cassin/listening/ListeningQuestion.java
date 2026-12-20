package com.cassin.listening;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.cassin.passage.AnswerKind;
import com.cassin.passage.BlankAnswerRules;
import com.cassin.passage.RejectedReason;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [THÊM] Câu hỏi của bài nghe. Hai dạng (MCQ, BLANK) dùng chung một class: chỉ khác vài cột,
 * không đáng tách kế thừa như ReadingQuestion. Câu BLANK chấm y hệt đọc hiểu (BlankAnswerRules).
 */
@Entity
@Table(name = "listening_questions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ListeningQuestion {
  public static final int MAX_PROMPT = 500;
  public static final int MAX_ACCEPTED_ANSWERS = 5;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "exercise_id", nullable = false)
  private ListeningExercise exercise;

  @Column(nullable = false)
  private int position;

  @Enumerated(EnumType.STRING)
  @Column(name = "question_type", nullable = false, length = 10)
  private ListeningQuestionType type;

  @Column(nullable = false, columnDefinition = "TEXT")
  private String prompt;

  @Column(nullable = false, columnDefinition = "TEXT")
  private String evidence;

  @Column(nullable = false, columnDefinition = "TEXT")
  private String explanation;

  @Enumerated(EnumType.STRING)
  @Column(name = "answer_kind", length = 20)
  private AnswerKind answerKind;

  @Column(name = "max_words")
  private Integer maxWords;

  @ElementCollection
  @CollectionTable(name = "listening_options", joinColumns = @JoinColumn(name = "question_id"))
  @OrderColumn(name = "position")
  private List<ListeningOption> options = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "listening_blank_answers", joinColumns = @JoinColumn(name = "question_id"))
  @OrderColumn(name = "position")
  @Column(name = "answer", nullable = false, length = 100)
  private List<String> acceptedAnswers = new ArrayList<>();

  static ListeningQuestion mcq(ListeningExercise exercise, int position, String prompt, String evidence,
      String explanation, List<ListeningOption> options) {
    ListeningQuestion q = base(exercise, position, ListeningQuestionType.MCQ, prompt, evidence, explanation);
    String label = label(position);
    if (options == null || options.size() < ListeningRules.MIN_OPTIONS || options.size() > ListeningRules.MAX_OPTIONS) {
      throw new IllegalArgumentException(label + "câu chọn đáp án cần 3 hoặc 4 lựa chọn");
    }
    Set<String> seen = new HashSet<>();
    for (ListeningOption o : options) {
      if (isBlank(o.getContent())) {
        throw new IllegalArgumentException(label + "lựa chọn không được để trống");
      }
      if (!seen.add(o.getContent().strip().toLowerCase())) {
        throw new IllegalArgumentException(label + "hai lựa chọn không được trùng nhau");
      }
    }
    if (options.stream().filter(ListeningOption::isCorrect).count() != 1) {
      throw new IllegalArgumentException(label + "cần đúng một lựa chọn đúng");
    }
    options.forEach(o -> q.options.add(new ListeningOption(o.getContent().strip(), o.isCorrect())));
    return q;
  }

  static ListeningQuestion blank(ListeningExercise exercise, int position, String prompt, String evidence,
      String explanation, AnswerKind kind, Integer maxWords, List<String> answers) {
    ListeningQuestion q = base(exercise, position, ListeningQuestionType.BLANK, prompt, evidence, explanation);
    String label = label(position);
    if (prompt.split(BlankAnswerRules.BLANK_MARKER, -1).length - 1 != 1) {
      throw new IllegalArgumentException(label + "đề phải có đúng một chỗ trống \"" + BlankAnswerRules.BLANK_MARKER + "\"");
    }
    if (kind == null) {
      throw new IllegalArgumentException(label + "vui lòng chọn loại đáp án");
    }
    if (kind == AnswerKind.NUMBER) {
      maxWords = null;
    } else if (maxWords == null || maxWords < 1 || maxWords > 3) {
      throw new IllegalArgumentException(label + "số từ tối đa phải từ 1 đến 3");
    }
    if (answers == null || answers.isEmpty() || answers.size() > MAX_ACCEPTED_ANSWERS) {
      throw new IllegalArgumentException(label + "cần từ 1 đến " + MAX_ACCEPTED_ANSWERS + " đáp án được chấp nhận");
    }
    Set<String> seen = new HashSet<>();
    for (String answer : answers) {
      if (isBlank(answer) || answer.strip().length() > 100) {
        throw new IllegalArgumentException(label + "đáp án trống hoặc dài quá 100 ký tự");
      }
      if (BlankAnswerRules.check(kind, maxWords, answer) != null) {
        throw new IllegalArgumentException(label + "đáp án \"" + answer.strip() + "\" không đúng yêu cầu "
            + BlankAnswerRules.instruction(kind, maxWords));
      }
      if (!seen.add(BlankAnswerRules.normalize(answer))) {
        throw new IllegalArgumentException(label + "hai đáp án không được trùng nhau");
      }
    }
    q.answerKind = kind;
    q.maxWords = maxWords;
    answers.forEach(a -> q.acceptedAnswers.add(a.strip()));
    return q;
  }

  private static ListeningQuestion base(ListeningExercise exercise, int position, ListeningQuestionType type,
      String prompt, String evidence, String explanation) {
    String label = label(position);
    if (isBlank(prompt) || prompt.strip().length() > MAX_PROMPT) {
      throw new IllegalArgumentException(label + "đề trống hoặc dài quá " + MAX_PROMPT + " ký tự");
    }
    if (isBlank(explanation)) {
      throw new IllegalArgumentException(label + "vui lòng nhập giải thích");
    }
    if (isBlank(evidence)) {
      throw new IllegalArgumentException(label + "vui lòng nhập câu bằng chứng trong kịch bản");
    }
    ListeningQuestion q = new ListeningQuestion();
    q.exercise = exercise;
    q.position = position;
    q.type = type;
    q.prompt = prompt.strip();
    q.evidence = evidence.strip();
    q.explanation = explanation.strip();
    return q;
  }

  /**
   * Chấm một câu.
   *
   * @param choice MCQ: vị trí lựa chọn (null = bỏ trống)
   * @param text   BLANK: chữ học viên gõ
   */
  public Outcome grade(Integer choice, String text) {
    if (type == ListeningQuestionType.MCQ) {
      if (choice == null) {
        return new Outcome(false, null);
      }
      if (choice < 0 || choice >= options.size()) {
        throw new IllegalArgumentException("Lựa chọn không thuộc câu hỏi " + id);
      }
      return new Outcome(options.get(choice).isCorrect(), null);
    }
    String normalized = BlankAnswerRules.normalize(text);
    if (normalized.isEmpty()) {
      return new Outcome(false, null);
    }
    RejectedReason reason = BlankAnswerRules.check(answerKind, maxWords, text);
    if (reason != null) {
      return new Outcome(false, reason);
    }
    return new Outcome(acceptedAnswers.stream().map(BlankAnswerRules::normalize).anyMatch(normalized::equals), null);
  }

  /** Vị trí lựa chọn đúng (MCQ), null với BLANK. */
  public Integer correctOption() {
    for (int i = 0; i < options.size(); i++) {
      if (options.get(i).isCorrect()) {
        return i;
      }
    }
    return null;
  }

  /** "NO MORE THAN TWO WORDS AND/OR A NUMBER" (BLANK), null với MCQ. */
  public String instruction() {
    return type == ListeningQuestionType.BLANK ? BlankAnswerRules.instruction(answerKind, maxWords) : null;
  }

  public List<ListeningOption> getOptions() {
    return Collections.unmodifiableList(options);
  }

  public List<String> getAcceptedAnswers() {
    return Collections.unmodifiableList(acceptedAnswers);
  }

  static String label(int position) {
    return "Câu " + (position + 1) + ": ";
  }

  static boolean isBlank(String s) {
    return s == null || s.isBlank();
  }

  /** Kết quả chấm. rejectedReason chỉ có ở BLANK khi sai định dạng (quá số từ...). */
  public record Outcome(boolean correct, RejectedReason rejectedReason) {
  }
}
