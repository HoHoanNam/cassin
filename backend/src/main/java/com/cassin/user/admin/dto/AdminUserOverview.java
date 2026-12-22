package com.cassin.user.admin.dto;

/**
 * [THÊM] Số liệu đầu trang (GET /api/admin/users/overview).
 *
 * @param newLast7Days    tài khoản tạo trong 7 ngày qua
 * @param activeLast7Days có đăng nhập (mở phiên mới) trong 7 ngày qua
 */
public record AdminUserOverview(long total, long admins, long locked, long unverified, long newLast7Days,
    long activeLast7Days) {
}
