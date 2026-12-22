package com.cassin.user.admin;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.cassin.auth.AccountStateCache;
import com.cassin.auth.RefreshTokenRepository;
import com.cassin.auth.RefreshTokenService;
import com.cassin.auth.dto.SessionResponse;
import com.cassin.common.BusinessException;
import com.cassin.common.dto.PageResponse;
import com.cassin.user.Role;
import com.cassin.user.User;
import com.cassin.user.UserRepository;
import com.cassin.user.UserStatus;
import com.cassin.user.admin.dto.AdminUserActionResponse;
import com.cassin.user.admin.dto.AdminUserDetail;
import com.cassin.user.admin.dto.AdminUserOverview;
import com.cassin.user.admin.dto.AdminUserSummary;
import com.cassin.user.avatar.AvatarStorage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Quản lý người dùng (ADMIN).
 *
 * Luật bảo vệ (kiểm ở đây, không chỉ ẩn nút trên giao diện):
 *   1. Không thao tác lên CHÍNH MÌNH (khóa, đăng xuất mọi thiết bị, đổi vai trò, xóa)  → 409 CANNOT_MODIFY_SELF
 *      → không ai tự khóa / tự hạ quyền nhầm, và luôn còn ít nhất một admin (người đang thao tác).
 *   2. Không khóa / xóa một ADMIN khác: phải hạ về USER trước                         → 409 TARGET_IS_ADMIN
 *      → hai bước có chủ đích, khó bấm nhầm, và nhật ký ghi rõ từng bước.
 *   3. Xóa phải gõ lại đúng email của tài khoản                                      → 400 CONFIRM_EMAIL_MISMATCH
 *
 * Mọi thao tác: ghi nhật ký (admin_user_actions) + evict AccountStateCache để có hiệu lực ngay,
 * không đợi access token 15 phút hết hạn.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {
  private static final int MAX_PAGE_SIZE = 100;
  private static final int RECENT_ACTIONS = 20;
  private static final List<String> SORTABLE = List.of("createdAt", "lastLoginAt", "displayName", "email");

  private final UserRepository users;
  private final RefreshTokenRepository refreshTokens;
  private final RefreshTokenService refreshTokenService;
  private final AdminUserActionRepository actions;
  private final LearningStatsQuery learningStats;
  private final AccountStateCache accountStates;
  private final Optional<AvatarStorage> avatarStorage;
  private final Clock clock;

  // ─────────────── Đọc ───────────────

  @Transactional(readOnly = true)
  public PageResponse<AdminUserSummary> list(String q, Role role, UserStatus status, SignInProvider provider,
      String sort, int page, int size) {
    List<Specification<User>> filters = new ArrayList<>();
    for (Specification<User> s : List.of(
        nullSafe(UserSpecifications.search(q)), nullSafe(UserSpecifications.role(role)),
        nullSafe(UserSpecifications.status(status)), nullSafe(UserSpecifications.provider(provider)))) {
      filters.add(s);
    }
    Page<User> result = users.findAll(Specification.allOf(filters), pageable(sort, page, size));

    // Số thiết bị đang đăng nhập: MỘT truy vấn cho cả trang (tránh N+1)
    List<Long> ids = result.getContent().stream().map(User::getId).toList();
    Map<Long, Long> sessions = ids.isEmpty() ? Map.of()
        : refreshTokens.countActiveSessions(ids, clock.instant()).stream()
            .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));

    return PageResponse.from(result.map(u -> new AdminUserSummary(u.getId(), u.getEmail(), u.getDisplayName(),
        u.getAvatarUrl(), u.getRole(), u.status(), u.hasPassword(), u.getGoogleSub() != null,
        sessions.getOrDefault(u.getId(), 0L), u.getCreatedAt(), u.getLastLoginAt())));
  }

  @Transactional(readOnly = true)
  public AdminUserOverview overview() {
    Instant weekAgo = clock.instant().minus(Duration.ofDays(7));
    return new AdminUserOverview(users.count(), users.countByRole(Role.ADMIN), users.countByLockedAtIsNotNull(),
        users.countByEmailVerifiedFalse(), users.countByCreatedAtAfter(weekAgo),
        users.countByLastLoginAtAfter(weekAgo));
  }

  @Transactional(readOnly = true)
  public AdminUserDetail detail(Long userId, Long adminId) {
    User u = find(userId);
    AdminUserDetail.LockInfo lock = u.isLocked()
        ? new AdminUserDetail.LockInfo(u.getLockedAt(), u.getLockedReason(),
            u.getLockedBy() == null ? null : u.getLockedBy().getEmail())
        : null;
    List<SessionResponse> sessions = refreshTokens.findActiveSessions(userId, clock.instant()).stream()
        .map(t -> SessionResponse.of(t, false))
        .toList();
    List<AdminUserActionResponse> history = actions
        .findByTargetUserIdOrderByCreatedAtDescIdDesc(userId, PageRequest.of(0, RECENT_ACTIONS)).stream()
        .map(a -> new AdminUserActionResponse(a.getId(), a.getAction(), a.getDetail(), a.getAdminEmail(),
            a.getCreatedAt()))
        .toList();
    return new AdminUserDetail(u.getId(), u.getEmail(), u.getDisplayName(), u.getAvatarUrl(), u.getBio(),
        u.getRole(), u.status(), u.isEmailVerified(), u.hasPassword(), u.getGoogleSub() != null, u.getCreatedAt(),
        u.getLastLoginAt(), lock, learningStats.of(userId), sessions, history, userId.equals(adminId));
  }

  // ─────────────── Thao tác ───────────────

  /** Khóa: ghi lý do, đăng xuất mọi thiết bị. Khóa lại người đang khóa = đổi lý do. */
  @Transactional
  public AdminUserDetail lock(Long userId, String reason, Long adminId) {
    User admin = find(adminId);
    User target = guard(userId, adminId);
    if (target.getRole() == Role.ADMIN) {
      throw targetIsAdmin();
    }
    Instant now = clock.instant();
    target.lock(reason, admin, now);
    refreshTokenService.revokeAll(userId);
    log(admin, target, AdminUserActionType.LOCK, reason.strip(), now);
    return detail(userId, adminId);
  }

  @Transactional
  public AdminUserDetail unlock(Long userId, Long adminId) {
    User admin = find(adminId);
    User target = guard(userId, adminId);
    if (target.isLocked()) {
      Instant now = clock.instant();
      target.unlock(now);
      log(admin, target, AdminUserActionType.UNLOCK, null, now);
    }
    return detail(userId, adminId);
  }

  /** Đăng xuất mọi thiết bị, KHÔNG khóa: người dùng đăng nhập lại được ngay. */
  @Transactional
  public AdminUserDetail logoutAll(Long userId, Long adminId) {
    User admin = find(adminId);
    User target = guard(userId, adminId);
    int sessions = refreshTokens.findActiveSessions(userId, clock.instant()).size();
    refreshTokenService.revokeAll(userId);
    log(admin, target, AdminUserActionType.LOGOUT_ALL, sessions + " thiết bị", clock.instant());
    return detail(userId, adminId);
  }

  /**
   * Đổi vai trò. Đăng xuất mọi thiết bị của người đó: lần đăng nhập sau nhận giao diện đúng vai trò mới.
   * (Quyền ở backend đã đổi NGAY nhờ AccountStateCache, kể cả trước khi họ đăng nhập lại.)
   */
  @Transactional
  public AdminUserDetail changeRole(Long userId, Role role, Long adminId) {
    User admin = find(adminId);
    User target = guard(userId, adminId);
    if (target.getRole() != role) {
      if (role == Role.ADMIN && target.isLocked()) {
        throw new BusinessException(HttpStatus.CONFLICT, "TARGET_LOCKED",
            "Tài khoản đang bị khóa, hãy mở khóa trước khi cấp quyền quản trị");
      }
      Role before = target.getRole();
      target.changeRole(role);
      refreshTokenService.revokeAll(userId);
      log(admin, target, AdminUserActionType.CHANGE_ROLE, before + " → " + role, clock.instant());
    }
    return detail(userId, adminId);
  }

  /**
   * Xóa vĩnh viễn: DB tự xóa theo mọi dữ liệu của người đó (ON DELETE CASCADE: bộ từ, tiến độ, bài làm,
   * huy hiệu, phiên, chat...). Bài đọc / bài nghe họ từng soạn giữ lại (created_by → NULL).
   * Ảnh đại diện trên Cloudinary xóa sau khi DB đã xóa xong.
   */
  @Transactional
  public void delete(Long userId, String confirmEmail, Long adminId) {
    User admin = find(adminId);
    User target = guard(userId, adminId);
    if (target.getRole() == Role.ADMIN) {
      throw targetIsAdmin();
    }
    if (confirmEmail == null || !User.normalizeEmail(confirmEmail).equals(target.getEmail())) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "CONFIRM_EMAIL_MISMATCH",
          "Email xác nhận không khớp với tài khoản cần xóa");
    }
    log(admin, target, AdminUserActionType.DELETE, target.getDisplayName(), clock.instant());
    users.delete(target);
    users.flush(); // lỗi khóa ngoại (nếu có) lộ ra ngay tại đây, trước khi xóa ảnh
    avatarStorage.ifPresent(store -> {
      if (target.getAvatarUrl() != null) {
        store.delete(userId);
      }
    });
  }

  // ─────────────── helpers ───────────────

  private User guard(Long userId, Long adminId) {
    if (userId.equals(adminId)) {
      throw new BusinessException(HttpStatus.CONFLICT, "CANNOT_MODIFY_SELF",
          "Không thể thực hiện thao tác này trên chính tài khoản của bạn");
    }
    User target = find(userId);
    evictAfterCommit(userId);
    return target;
  }

  /**
   * Xóa trạng thái đã nhớ SAU KHI transaction commit: nếu xóa ngay, một request của người đó chen vào
   * giữa lúc này và lúc commit sẽ nạp lại trạng thái CŨ và nhớ thêm 30 giây.
   */
  private void evictAfterCommit(Long userId) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          accountStates.evict(userId);
        }
      });
    } else {
      accountStates.evict(userId);
    }
  }

  private void log(User admin, User target, AdminUserActionType type, String detail, Instant now) {
    actions.save(AdminUserAction.of(admin, target, type, detail, now));
    log.info("Admin {} {} user {} ({})", admin.getEmail(), type, target.getEmail(), detail);
  }

  private User find(Long userId) {
    return users.findById(userId)
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy người dùng"));
  }

  private static Pageable pageable(String sort, int page, int size) {
    // sort dạng "lastLoginAt,desc"; trường lạ → mặc định mới tạo trước (không cho sắp theo cột tùy ý)
    String field = "createdAt";
    boolean asc = false;
    if (sort != null && !sort.isBlank()) {
      String[] parts = sort.split(",");
      if (SORTABLE.contains(parts[0])) {
        field = parts[0];
        asc = parts.length > 1 && parts[1].equalsIgnoreCase("asc");
      }
    }
    var order = asc ? org.springframework.data.domain.Sort.Order.asc(field)
        : org.springframework.data.domain.Sort.Order.desc(field).nullsLast();
    return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE),
        org.springframework.data.domain.Sort.by(order, org.springframework.data.domain.Sort.Order.desc("id")));
  }

  private static Specification<User> nullSafe(Specification<User> spec) {
    return spec == null ? Specification.unrestricted() : spec;
  }

  private static BusinessException targetIsAdmin() {
    return new BusinessException(HttpStatus.CONFLICT, "TARGET_IS_ADMIN",
        "Không thể thao tác với tài khoản quản trị. Hãy hạ vai trò về USER trước.");
  }
}
