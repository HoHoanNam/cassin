package com.cassin.user.admin;

import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import com.cassin.user.Role;
import com.cassin.user.User;
import com.cassin.user.UserStatus;

/**
 * [THÊM] Ghép điều kiện lọc cho danh sách người dùng. Mỗi hàm trả về một điều kiện; tham số trống = không lọc.
 *
 *   GET /api/admin/users?q=lan&role=USER&status=LOCKED&provider=GOOGLE
 *        → WHERE (email LIKE '%lan%' OR display_name LIKE '%lan%') AND role = 'USER'
 *            AND locked_at IS NOT NULL AND google_sub IS NOT NULL
 */
final class UserSpecifications {
  private UserSpecifications() {
  }

  static Specification<User> search(String q) {
    if (q == null || q.isBlank()) {
      return null;
    }
    String pattern = "%" + q.strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%")
        .replace("_", "\\_") + "%";
    return (root, query, cb) -> cb.or(
        cb.like(cb.lower(root.get("email")), pattern, '\\'),
        cb.like(cb.lower(root.get("displayName")), pattern, '\\'));
  }

  static Specification<User> role(Role role) {
    return role == null ? null : (root, query, cb) -> cb.equal(root.get("role"), role);
  }

  /** Cùng luật với User.status(): khóa được ưu tiên hơn "chưa xác minh". */
  static Specification<User> status(UserStatus status) {
    if (status == null) {
      return null;
    }
    return switch (status) {
      case LOCKED -> (root, query, cb) -> cb.isNotNull(root.get("lockedAt"));
      case UNVERIFIED -> (root, query, cb) -> cb.and(cb.isNull(root.get("lockedAt")),
          cb.isFalse(root.get("emailVerified")));
      case ACTIVE -> (root, query, cb) -> cb.and(cb.isNull(root.get("lockedAt")),
          cb.isTrue(root.get("emailVerified")));
    };
  }

  static Specification<User> provider(SignInProvider provider) {
    if (provider == null) {
      return null;
    }
    return switch (provider) {
      case GOOGLE -> (root, query, cb) -> cb.isNotNull(root.get("googleSub"));
      case PASSWORD -> (root, query, cb) -> cb.isNotNull(root.get("passwordHash"));
    };
  }
}
