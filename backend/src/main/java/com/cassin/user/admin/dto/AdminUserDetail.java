package com.cassin.user.admin.dto;

import java.time.Instant;
import java.util.List;

import com.cassin.auth.dto.SessionResponse;
import com.cassin.user.Role;
import com.cassin.user.UserStatus;

/**
 * [THÊM] Trang chi tiết một người dùng (GET /api/admin/users/{id}).
 *
 * @param lock     thông tin khóa, null = không bị khóa
 * @param sessions thiết bị đang đăng nhập (current luôn false: admin không ở trên thiết bị của họ)
 * @param actions  20 thao tác quản trị gần nhất lên tài khoản này
 * @param self     tài khoản này là chính admin đang xem → giao diện ẩn các nút không cho tự làm với mình
 */
public record AdminUserDetail(Long id, String email, String displayName, String avatarUrl, String bio, Role role,
    UserStatus status, boolean emailVerified, boolean hasPassword, boolean googleLinked, Instant createdAt,
    Instant lastLoginAt, LockInfo lock, LearningStats stats, List<SessionResponse> sessions,
    List<AdminUserActionResponse> actions, boolean self) {

  /** @param lockedBy email admin đã khóa, null nếu admin đó đã bị xóa */
  public record LockInfo(Instant lockedAt, String reason, String lockedBy) {
  }
}
