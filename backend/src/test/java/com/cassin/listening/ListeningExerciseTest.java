package com.cassin.listening;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.cassin.grammar.CefrLevel;
import com.cassin.passage.AnswerKind;
import com.cassin.passage.RejectedReason;

/** [THÊM] Luật của bài nghe (domain thuần, không DB). */
class ListeningExerciseTest {
  static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");
  static final List<ScriptLine> SCRIPT = List.of(
      new ScriptLine("Receptionist", "Good morning. Your appointment is on Friday at four."),
      new ScriptLine("Patient", "Great. My name is Brown, B-R-O-W-N."));

  static ListeningExercise clip() {
    return ListeningExercise.draft("b1-c01", ListeningKind.CLIP, CefrLevel.B1, "Dentist", null, SCRIPT, null, NOW);
  }

  static List<ListeningOption> options() {
    return List.of(new ListeningOption("Thursday", false), new ListeningOption("Friday", true),
        new ListeningOption("Monday", false));
  }

  @Test
  @DisplayName("Bài nghe nhanh đúng 1 câu; bằng chứng phải có trong kịch bản")
  void clipRules() {
    ListeningExercise e = clip();
    assertThatThrownBy(e::requireComplete).hasMessageContaining("đúng 1 câu");
    assertThatThrownBy(() -> e.addMcq("When?", "on Saturday", "x", options()))
        .hasMessageContaining("NGUYÊN VĂN");
    e.addMcq("When?", "on Friday at four", "Thứ Sáu", options());
    e.requireComplete();
    assertThatThrownBy(() -> e.addMcq("Again?", "on Friday at four", "x", options()))
        .hasMessageContaining("chỉ có 1 câu");
  }

  @Test
  @DisplayName("Bài theo chủ đề phải có chủ đề và đúng 5 câu")
  void topicRules() {
    assertThatThrownBy(() -> ListeningExercise.draft("b1-t01", ListeningKind.TOPIC, CefrLevel.B1, "T", " ", SCRIPT,
        null, NOW)).hasMessageContaining("chủ đề");
    ListeningExercise e = ListeningExercise.draft("b1-t01", ListeningKind.TOPIC, CefrLevel.B1, "T", "Health", SCRIPT,
        null, NOW);
    e.addMcq("When?", "on Friday at four", "x", options());
    assertThatThrownBy(e::requireComplete).hasMessageContaining("đúng 5 câu");
  }

  @Test
  @DisplayName("MCQ: 3–4 lựa chọn, đúng một đáp án đúng, không trùng")
  void mcqValidation() {
    ListeningExercise e = clip();
    assertThatThrownBy(() -> e.addMcq("Q", "on Friday at four", "x",
        List.of(new ListeningOption("a", true), new ListeningOption("b", false))))
        .hasMessageContaining("3 hoặc 4");
    assertThatThrownBy(() -> e.addMcq("Q", "on Friday at four", "x",
        List.of(new ListeningOption("a", true), new ListeningOption("b", true), new ListeningOption("c", false))))
        .hasMessageContaining("đúng một");
    assertThatThrownBy(() -> e.addMcq("Q", "on Friday at four", "x",
        List.of(new ListeningOption("a", true), new ListeningOption("A ", false), new ListeningOption("c", false))))
        .hasMessageContaining("trùng");
  }

  @Test
  @DisplayName("Audio sai giới hạn → lỗi; mã bài chỉ chữ thường, số, gạch")
  void audioAndSlug() {
    assertThatThrownBy(() -> clip().attachAudio("u", "k", 31, 1000)).hasMessageContaining("30 giây");
    assertThatThrownBy(() -> ListeningExercise.draft("B1 C01", ListeningKind.CLIP, CefrLevel.B1, "T", null, SCRIPT,
        null, NOW)).hasMessageContaining("Mã bài");
  }

  @Test
  @DisplayName("Chấm: MCQ theo vị trí, BLANK theo luật IELTS (định dạng rồi mới so đáp án)")
  void grading() {
    ListeningExercise mcq = clip();
    mcq.addMcq("When?", "on Friday at four", "x", options());
    ListeningQuestion q = mcq.getQuestions().get(0);
    assertThat(q.grade(1, null).correct()).isTrue();
    assertThat(q.grade(0, null).correct()).isFalse();
    assertThat(q.grade(null, null).correct()).isFalse();
    assertThatThrownBy(() -> q.grade(3, null)).isInstanceOf(IllegalArgumentException.class);

    ListeningExercise blank = clip();
    blank.addBlank("Surname: ____", "B-R-O-W-N", "Đánh vần", AnswerKind.WORDS, 1, List.of("Brown"));
    ListeningQuestion b = blank.getQuestions().get(0);
    assertThat(b.grade(null, " brown. ").correct()).isTrue();
    assertThat(b.grade(null, "Mr Brown").rejectedReason()).isEqualTo(RejectedReason.OVER_WORD_LIMIT);
    assertThat(b.grade(null, "Browne").correct()).isFalse();
    assertThat(b.instruction()).isEqualTo("ONE WORD ONLY");
  }

  @Test
  @DisplayName("Lượt nộp: chấm cả bài, câu không gửi = bỏ trống, câu lạ → lỗi")
  void attempt() {
    ListeningExercise e = clip();
    e.addMcq("When?", "on Friday at four", "x", options());
    ReflectionTestUtils.setField(e.getQuestions().get(0), "id", 7L);

    ListeningAttempt right = ListeningAttempt.grade(null, e, Map.of(7L, new ListeningAttempt.Input(1, null)), NOW);
    assertThat(right.getScore()).isEqualTo(1);
    assertThat(right.getTotal()).isEqualTo(1);
    ListeningAttempt empty = ListeningAttempt.grade(null, e, Map.of(), NOW);
    assertThat(empty.getScore()).isZero();
    assertThat(empty.getAnswers().get(0).getChoice()).isNull();
    assertThatThrownBy(() -> ListeningAttempt.grade(null, e, Map.of(99L, new ListeningAttempt.Input(0, null)), NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("Publish ⇄ lưu trữ; bài nháp không lưu trữ được")
  void status() {
    ListeningExercise e = clip();
    assertThatThrownBy(() -> e.archive(NOW)).isInstanceOf(IllegalStateException.class);
    e.publish(NOW);
    assertThat(e.isPublished()).isTrue();
    e.archive(NOW);
    assertThat(e.getStatus()).isEqualTo(ListeningStatus.ARCHIVED);
    e.publish(NOW.plusSeconds(5));
    assertThat(e.getPublishedAt()).isEqualTo(NOW); // giữ thời điểm publish đầu tiên
  }
}
