package com.cassin.listening.dto;

import java.util.List;

import com.cassin.grammar.CefrLevel;
import com.cassin.listening.ListeningKind;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * [THÊM] Phần JSON (part "data") khi admin tạo bài nghe. File audio đi kèm ở part "audio".
 *
 * @param slug mã ổn định (vd. "b1-c07") để script nạp dataset chạy lại không tạo trùng; tạo tay thì để trống
 */
public record ListeningRequest(
    @Size(max = 40, message = "Mã bài tối đa 40 ký tự") String slug,
    @NotNull(message = "Vui lòng chọn loại bài") ListeningKind kind,
    @NotNull(message = "Vui lòng chọn trình độ") CefrLevel level,
    @NotBlank(message = "Vui lòng nhập tiêu đề") @Size(max = 150, message = "Tiêu đề tối đa 150 ký tự") String title,
    @Size(max = 60, message = "Chủ đề tối đa 60 ký tự") String topic,
    @NotEmpty(message = "Vui lòng nhập kịch bản") @Size(max = 80, message = "Kịch bản tối đa 80 câu")
    List<@Valid @NotNull ScriptLineRequest> script,
    @NotEmpty(message = "Vui lòng thêm câu hỏi") @Size(max = 5, message = "Tối đa 5 câu hỏi")
    List<@Valid @NotNull ListeningQuestionRequest> questions,
    // true: publish luôn sau khi tạo (script nạp dataset dùng)
    boolean publish) {
}
