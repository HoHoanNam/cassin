package com.cassin.user;

/**
 * [THÊM] Trạng thái tài khoản, TÍNH từ dữ liệu (không lưu cột riêng):
 *   LOCKED     : admin đã khóa (locked_at khác null), dù email đã xác minh hay chưa
 *   UNVERIFIED : đăng ký bằng email nhưng chưa nhập mã OTP
 *   ACTIVE     : dùng bình thường
 */
public enum UserStatus {
  ACTIVE, LOCKED, UNVERIFIED
}
