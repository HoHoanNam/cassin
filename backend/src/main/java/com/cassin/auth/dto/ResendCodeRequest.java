package com.cassin.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** [THÊM] Bấm "Gửi lại mã". */
public record ResendCodeRequest(@NotBlank(message = "Vui lòng nhập email") String email) {}
