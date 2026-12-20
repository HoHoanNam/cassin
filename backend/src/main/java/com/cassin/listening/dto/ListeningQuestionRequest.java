package com.cassin.listening.dto;

import java.util.List;

import com.cassin.listening.ListeningQuestionType;
import com.cassin.passage.AnswerKind;

import jakarta.validation.constraints.NotNull;

/**
 * [THÊM] Câu hỏi admin gửi lên. Chỉ hai dạng, ít field riêng → một record phẳng, field nào không thuộc dạng đó thì bỏ trống:
 *   MCQ   : options (3–4, đúng một correct = true)
 *   BLANK : answerKind, maxWords (bỏ trống khi NUMBER), acceptedAnswers
 * Độ dài và luật chi tiết kiểm ở domain (ListeningQuestion) để báo lỗi kèm số câu.
 */
public record ListeningQuestionRequest(
    @NotNull(message = "Vui lòng chọn dạng câu hỏi") ListeningQuestionType type,
    String prompt,
    String evidence,
    String explanation,
    List<OptionRequest> options,
    AnswerKind answerKind,
    Integer maxWords,
    List<String> acceptedAnswers) {

  public record OptionRequest(String content, boolean correct) {
  }
}
