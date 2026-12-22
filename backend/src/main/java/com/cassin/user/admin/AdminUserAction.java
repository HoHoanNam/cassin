package com.cassin.user.admin;

import java.time.Instant;

import com.cassin.user.User;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [THÊM] Một dòng nhật ký: admin nào đã làm gì với tài khoản nào, lúc nào.
 * Lưu id (để lọc) + email chụp tại thời điểm thao tác (để đọc được kể cả khi tài khoản đã bị xóa).
 * Chỉ thêm, không sửa, không xóa.
 */
@Entity
@Table(name = "admin_user_actions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminUserAction {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "admin_id")
  private Long adminId;

  @Column(name = "admin_email", nullable = false)
  private String adminEmail;

  @Column(name = "target_user_id")
  private Long targetUserId;

  @Column(name = "target_email", nullable = false)
  private String targetEmail;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private AdminUserActionType action;

  @Column(length = 300)
  private String detail;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  static AdminUserAction of(User admin, User target, AdminUserActionType action, String detail, Instant now) {
    AdminUserAction a = new AdminUserAction();
    a.adminId = admin.getId();
    a.adminEmail = admin.getEmail();
    a.targetUserId = target.getId();
    a.targetEmail = target.getEmail();
    a.action = action;
    a.detail = detail == null || detail.length() <= 300 ? detail : detail.substring(0, 300);
    a.createdAt = now;
    return a;
  }
}
