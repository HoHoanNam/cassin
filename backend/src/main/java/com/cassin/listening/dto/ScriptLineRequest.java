package com.cassin.listening.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** [THÊM] Một câu trong kịch bản. */
public record ScriptLineRequest(
    @NotBlank(message = "Vui lòng nhập người nói") @Size(max = 40, message = "Tên người nói tối đa 40 ký tự") String speaker,
    @NotBlank(message = "Lời thoại không được trống") @Size(max = 1000, message = "Mỗi câu tối đa 1000 ký tự") String text) {
}
