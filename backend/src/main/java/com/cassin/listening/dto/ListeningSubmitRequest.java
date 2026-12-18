package com.cassin.listening.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** [THÊM] Nộp bài nghe. Câu không gửi = bỏ trống. */
public record ListeningSubmitRequest(
    @NotNull @Size(max = 5, message = "Tối đa 5 câu trả lời") List<@Valid @NotNull Answer> answers) {

  /** MCQ gửi choice (vị trí lựa chọn), BLANK gửi text. */
  public record Answer(
      @NotNull Long questionId,
      Integer choice,
      @Size(max = 100, message = "Câu trả lời tối đa 100 ký tự") String text) {
  }
}
