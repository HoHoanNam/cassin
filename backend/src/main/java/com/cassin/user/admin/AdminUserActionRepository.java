package com.cassin.user.admin;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminUserActionRepository extends JpaRepository<AdminUserAction, Long> {

  /** Nhật ký của một tài khoản, mới nhất trước (idx_admin_user_actions_target). */
  List<AdminUserAction> findByTargetUserIdOrderByCreatedAtDescIdDesc(Long targetUserId, Pageable pageable);
}
