package com.cassin.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** [THÊM] Nhập mã OTP 6 số gửi tới email lúc đăng ký. */
public record VerifyEmailRequest(
    @NotBlank(message = "Vui lòng nhập email") String email,
    @NotBlank(message = "Vui lòng nhập mã xác minh")
    @Pattern(regexp = "\\s*\\d{6}\\s*", message = "Mã xác minh gồm 6 chữ số") String code) {}
