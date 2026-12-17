package com.cassin.auth.google;

/**
 * [THÊM] Thông tin lấy từ ID token Google đã kiểm tra chữ ký.
 *
 * @param subject       claim "sub": mã tài khoản Google, không bao giờ đổi
 * @param email         email của tài khoản Google
 * @param emailVerified Google đã xác nhận email này là của người dùng chưa
 * @param name          tên hiển thị (có thể null)
 */
public record GoogleIdentity(String subject, String email, boolean emailVerified, String name) {
}
