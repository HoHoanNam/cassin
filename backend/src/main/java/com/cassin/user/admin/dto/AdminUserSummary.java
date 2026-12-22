package com.cassin.user.admin.dto;

import java.time.Instant;

import com.cassin.user.Role;
import com.cassin.user.UserStatus;

/**
 * [THÊM] Một dòng trong bảng người dùng (GET /api/admin/users).
 *
 * @param hasPassword    đăng nhập được bằng email + mật khẩu
 * @param googleLinked   đã liên kết tài khoản Google
 * @param activeSessions số thiết bị đang đăng nhập
 */
public record AdminUserSummary(Long id, String email, String displayName, String avatarUrl, Role role,
    UserStatus status, boolean hasPassword, boolean googleLinked, long activeSessions, Instant createdAt,
    Instant lastLoginAt) {
}
