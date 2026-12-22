package com.cassin.auth;

import java.util.UUID;

import com.cassin.user.Role;

/**
 * Người đang đăng nhập, dựng lại từ token ở mỗi request.
 * Không phải entity: không truy vấn database, chỉ chứa những gì cần để kiểm tra quyền.
 */
public record AuthUser(Long id, String email, Role role, UUID sessionId) {

  /**
   * [THÊM] sessionId = familyId của refresh token đã sinh ra access token này (claim "sid"), tức là một thiết bị.
   * null với token phát trước khi có claim này, và với AuthUser dựng tay trong test.
   */
  public AuthUser(Long id, String email, Role role) {
    this(id, email, role, null);
  }
}
