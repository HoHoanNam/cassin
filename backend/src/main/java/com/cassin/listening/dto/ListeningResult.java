package com.cassin.listening.dto;

import java.util.List;

import com.cassin.listening.ListeningQuestionType;
import com.cassin.passage.RejectedReason;

/**
 * [THÊM] Kết quả sau khi nộp: điểm, từng câu đúng/sai kèm đáp án + giải thích, và kịch bản để nghe lại đối chiếu.
 *
 * @param nextId bài kế tiếp cùng trình độ + cùng loại (để bấm "Bài tiếp theo"), null nếu là bài cuối
 */
public record ListeningResult(Long attemptId, Long exerciseId, int score, int total, Integer bestScore,
    List<ScriptLineView> transcript, List<QuestionResult> questions, Long nextId) {

  public record ScriptLineView(String speaker, String text) {
  }

  /**
   * @param yourChoice      MCQ: vị trí đã chọn (null = bỏ trống)
   * @param yourText        BLANK: chữ đã gõ
   * @param correctOption   MCQ: vị trí đáp án đúng
   * @param acceptedAnswers BLANK: các đáp án được chấp nhận
   * @param rejectedReason  BLANK: sai định dạng (quá số từ...)
   */
  public record QuestionResult(Long id, int position, ListeningQuestionType type, String prompt, List<String> options,
      String instruction, Integer yourChoice, String yourText, boolean correct, Integer correctOption,
      List<String> acceptedAnswers, RejectedReason rejectedReason, String evidence, String explanation) {
  }
}
