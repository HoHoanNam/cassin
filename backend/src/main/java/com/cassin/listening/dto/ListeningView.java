package com.cassin.listening.dto;

import java.util.List;

import com.cassin.grammar.CefrLevel;
import com.cassin.listening.ListeningKind;
import com.cassin.listening.ListeningQuestionType;

/**
 * [THÊM] Bài nghe để LÀM: audio + câu hỏi. KHÔNG có kịch bản, đáp án, giải thích (chỉ trả sau khi nộp).
 */
public record ListeningView(Long id, ListeningKind kind, CefrLevel level, String title, String topic,
    String audioUrl, double durationSeconds, List<QuestionView> questions) {

  /**
   * @param options     MCQ: nội dung các lựa chọn theo thứ tự (học viên gửi lại VỊ TRÍ đã chọn)
   * @param instruction BLANK: "NO MORE THAN TWO WORDS"
   */
  public record QuestionView(Long id, int position, ListeningQuestionType type, String prompt, List<String> options,
      String instruction) {
  }
}
