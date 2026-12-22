package com.cassin.user.admin.dto;

import java.time.Instant;

import com.cassin.user.admin.AdminUserActionType;

/** [THÊM] Một dòng nhật ký quản trị. */
public record AdminUserActionResponse(Long id, AdminUserActionType action, String detail, String adminEmail,
    Instant createdAt) {
}
