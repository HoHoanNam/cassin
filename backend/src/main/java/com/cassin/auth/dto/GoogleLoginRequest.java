package com.cassin.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** [THÊM] credential = ID token mà nút "Đăng nhập với Google" trả về cho frontend. */
public record GoogleLoginRequest(@NotBlank String credential) {}
