package com.cassin.user;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// Interface để tương tác với bảng users trong DB
// Sinh ra các lệnh SQL thông qua tên method (Method naming conventions)
// [SỬA] + JpaSpecificationExecutor: trang quản lý người dùng ghép điều kiện lọc tùy ý (tìm, vai trò, trạng thái...)
public interface UserRepository extends JpaRepository<User, Long>,
    org.springframework.data.jpa.repository.JpaSpecificationExecutor<User> {
  // Dùng Spring Data JPA tự tạo câu truy vấn:
  // SELECT EXISTS(SELECT 1 FROM users WHERE email = ? LIMIT 1)
  boolean existsByEmail(String email);

  // Tự động sinh SELECT * FROM users WHERE email = ?
  Optional<User> findByEmail(String email);

  // [THÊM] Đăng nhập Google: tìm theo mã tài khoản Google (không đổi kể cả khi đổi email Google).
  Optional<User> findByGoogleSub(String googleSub);

  // [THÊM] Dọn tài khoản đăng ký nhưng không xác minh email (UnverifiedAccountCleanup).
  // Câu DELETE chạy thẳng ở DB nên mã OTP của họ bị xóa theo nhờ ON DELETE CASCADE (V19).
  @Modifying
  @Query(
      "delete from User u where u.emailVerified = false and u.createdAt < :cutoff")
  int deleteUnverifiedCreatedBefore(@Param("cutoff") Instant cutoff);

  // ===== [THÊM] Số liệu cho đầu trang quản lý người dùng =====
  long countByRole(Role role);

  long countByLockedAtIsNotNull();

  long countByEmailVerifiedFalse();

  long countByCreatedAtAfter(Instant since);

  long countByLastLoginAtAfter(Instant since);
}
