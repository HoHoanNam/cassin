package com.cassin.listening;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.cassin.grammar.CefrLevel;
import com.cassin.user.User;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [THÊM] Một bài nghe: audio + kịch bản + câu hỏi. Aggregate root của nhóm listening, bảo đảm:
 *   - số câu hỏi đúng loại bài (CLIP 1 câu, TOPIC 5 câu), TOPIC phải có chủ đề
 *   - câu bằng chứng của mỗi câu hỏi CÓ THẬT trong kịch bản
 *   - audio đúng giới hạn độ dài / dung lượng (ListeningRules)
 * Bài không sửa nội dung sau khi tạo: muốn sửa thì xóa (nếu chưa ai làm) rồi tạo lại — audio và kịch bản đi liền nhau.
 */
@Entity
@Table(name = "listening_exercises")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ListeningExercise {
  public static final int MAX_TITLE = 150;
  public static final int MAX_TOPIC = 60;
  public static final int MAX_SLUG = 40;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(length = MAX_SLUG, unique = true)
  private String slug;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private ListeningKind kind;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 2)
  private CefrLevel level;

  @Column(nullable = false, length = MAX_TITLE)
  private String title;

  @Column(length = MAX_TOPIC)
  private String topic;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private ListeningStatus status;

  @Column(name = "audio_url", nullable = false, length = 500)
  private String audioUrl;

  @Column(name = "audio_key", nullable = false, length = 200)
  private String audioKey;

  @Column(name = "audio_seconds", nullable = false, precision = 5, scale = 1)
  private BigDecimal audioSeconds;

  @Column(name = "audio_bytes", nullable = false)
  private int audioBytes;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "created_by")
  private User createdBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "published_at")
  private Instant publishedAt;

  @ElementCollection
  @CollectionTable(name = "listening_script_lines", joinColumns = @JoinColumn(name = "exercise_id"))
  @OrderColumn(name = "position")
  private List<ScriptLine> script = new ArrayList<>();

  @OneToMany(mappedBy = "exercise", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position")
  private List<ListeningQuestion> questions = new ArrayList<>();

  /**
   * Bài mới ở trạng thái DRAFT, CHƯA có audio. Kiểm tra toàn bộ nội dung TRƯỚC khi tải audio lên
   * (nội dung sai thì khỏi tốn một lần upload). Gắn audio bằng attachAudio().
   */
  public static ListeningExercise draft(String slug, ListeningKind kind, CefrLevel level, String title, String topic,
      List<ScriptLine> script, User createdBy, Instant now) {
    if (kind == null || level == null) {
      throw new IllegalArgumentException("Vui lòng chọn loại bài và trình độ");
    }
    if (ListeningQuestion.isBlank(title) || title.strip().length() > MAX_TITLE) {
      throw new IllegalArgumentException("Tiêu đề trống hoặc dài quá " + MAX_TITLE + " ký tự");
    }
    if (slug != null && !slug.isBlank() && !slug.strip().matches("[a-z0-9][a-z0-9-]{0," + (MAX_SLUG - 1) + "}")) {
      throw new IllegalArgumentException("Mã bài chỉ gồm chữ thường, số và dấu gạch, tối đa " + MAX_SLUG + " ký tự");
    }
    String cleanTopic = topic == null || topic.isBlank() ? null : topic.strip();
    if (kind == ListeningKind.TOPIC && cleanTopic == null) {
      throw new IllegalArgumentException("Bài nghe theo chủ đề phải có chủ đề");
    }
    if (cleanTopic != null && cleanTopic.length() > MAX_TOPIC) {
      throw new IllegalArgumentException("Chủ đề dài quá " + MAX_TOPIC + " ký tự");
    }
    if (script == null || script.isEmpty() || script.size() > ListeningRules.MAX_SCRIPT_LINES) {
      throw new IllegalArgumentException("Kịch bản cần từ 1 đến " + ListeningRules.MAX_SCRIPT_LINES + " câu");
    }
    ListeningExercise e = new ListeningExercise();
    for (ScriptLine line : script) {
      if (ListeningQuestion.isBlank(line.getSpeaker()) || line.getSpeaker().strip().length() > ScriptLine.MAX_SPEAKER) {
        throw new IllegalArgumentException("Tên người nói trống hoặc dài quá " + ScriptLine.MAX_SPEAKER + " ký tự");
      }
      if (ListeningQuestion.isBlank(line.getText()) || line.getText().strip().length() > ScriptLine.MAX_TEXT) {
        throw new IllegalArgumentException("Lời thoại trống hoặc dài quá " + ScriptLine.MAX_TEXT + " ký tự");
      }
      e.script.add(new ScriptLine(line.getSpeaker().strip(), line.getText().strip()));
    }
    e.slug = slug == null || slug.isBlank() ? null : slug.strip();
    e.kind = kind;
    e.level = level;
    e.title = title.strip();
    e.topic = cleanTopic;
    e.status = ListeningStatus.DRAFT;
    e.createdBy = createdBy;
    e.createdAt = now;
    e.updatedAt = now;
    return e;
  }

  /** Thêm câu hỏi MCQ, kiểm bằng chứng có trong kịch bản. */
  public void addMcq(String prompt, String evidence, String explanation, List<ListeningOption> options) {
    requireRoom();
    ListeningQuestion q = ListeningQuestion.mcq(this, questions.size(), prompt, evidence, explanation, options);
    requireEvidence(q);
    questions.add(q);
  }

  public void addBlank(String prompt, String evidence, String explanation,
      com.cassin.passage.AnswerKind kind, Integer maxWords, List<String> answers) {
    requireRoom();
    ListeningQuestion q = ListeningQuestion.blank(this, questions.size(), prompt, evidence, explanation, kind,
        maxWords, answers);
    requireEvidence(q);
    questions.add(q);
  }

  /** Gọi sau khi đã thêm câu hỏi: đủ số câu của loại bài chưa. */
  public void requireComplete() {
    int expected = ListeningRules.questionCount(kind);
    if (questions.size() != expected) {
      throw new IllegalArgumentException("Bài " + ListeningRules.label(kind) + " cần đúng " + expected + " câu hỏi");
    }
  }

  /** Kiểm tra audio có hợp lệ với loại bài không (trước khi upload). */
  public void checkAudio(double seconds, int bytes) {
    String problem = ListeningRules.checkAudio(kind, seconds, bytes);
    if (problem != null) {
      throw new IllegalArgumentException(problem);
    }
  }

  public void attachAudio(String url, String key, double seconds, int bytes) {
    checkAudio(seconds, bytes);
    this.audioUrl = url;
    this.audioKey = key;
    this.audioSeconds = BigDecimal.valueOf(seconds).setScale(1, RoundingMode.HALF_UP);
    this.audioBytes = bytes;
  }

  /** Admin bị xóa thì bài vẫn còn (created_by ON DELETE SET NULL). */
  public void assignCreator(User admin) {
    this.createdBy = admin;
  }

  public void publish(Instant now) {
    if (status == ListeningStatus.PUBLISHED) {
      return;
    }
    this.status = ListeningStatus.PUBLISHED;
    if (publishedAt == null) {
      this.publishedAt = now;
    }
    this.updatedAt = now;
  }

  public void archive(Instant now) {
    if (status == ListeningStatus.DRAFT) {
      throw new IllegalStateException("Bài nháp chưa publish, hãy xóa thay vì lưu trữ");
    }
    this.status = ListeningStatus.ARCHIVED;
    this.updatedAt = now;
  }

  public boolean isPublished() {
    return status == ListeningStatus.PUBLISHED;
  }

  public double durationSeconds() {
    return audioSeconds == null ? 0 : audioSeconds.doubleValue();
  }

  public List<ScriptLine> getScript() {
    return Collections.unmodifiableList(script);
  }

  public List<ListeningQuestion> getQuestions() {
    return Collections.unmodifiableList(questions);
  }

  public ListeningQuestion question(Long questionId) {
    return questions.stream().filter(q -> q.getId().equals(questionId)).findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Câu hỏi " + questionId + " không thuộc bài nghe này"));
  }

  private void requireRoom() {
    if (questions.size() >= ListeningRules.questionCount(kind)) {
      throw new IllegalArgumentException("Bài " + ListeningRules.label(kind) + " chỉ có "
          + ListeningRules.questionCount(kind) + " câu hỏi");
    }
  }

  private void requireEvidence(ListeningQuestion q) {
    String evidence = q.getEvidence();
    boolean found = script.stream().anyMatch(line -> line.getText().contains(evidence));
    if (!found) {
      throw new IllegalArgumentException(ListeningQuestion.label(q.getPosition())
          + "câu bằng chứng phải trích NGUYÊN VĂN từ một câu trong kịch bản");
    }
  }
}
