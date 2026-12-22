package com.cassin.user.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** [THÊM] Khóa tài khoản: lý do bắt buộc, người dùng sẽ thấy lý do này khi đăng nhập. */
public record LockUserRequest(
    @NotBlank(message = "Vui lòng nhập lý do khóa") @Size(max = 300, message = "Lý do tối đa 300 ký tự") String reason) {
}
