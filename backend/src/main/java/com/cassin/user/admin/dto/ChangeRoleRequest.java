package com.cassin.user.admin.dto;

import com.cassin.user.Role;

import jakarta.validation.constraints.NotNull;

/** [THÊM] Đổi vai trò USER ⇄ ADMIN. */
public record ChangeRoleRequest(@NotNull(message = "Vui lòng chọn vai trò") Role role) {
}
