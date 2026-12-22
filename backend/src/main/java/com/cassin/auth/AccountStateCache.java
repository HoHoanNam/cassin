package com.cassin.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.cassin.user.Role;
import com.cassin.user.UserRepository;

/**
 * [THÊM] Trạng thái HIỆN TẠI của tài khoản (vai trò, có bị khóa không), dùng ở mỗi request.
 *
 * Vấn đề: access token (JWT) tự chứa vai trò và sống 15 phút. Admin khóa / hạ quyền / xóa ai đó thì
 * token đang cầm vẫn hợp lệ thêm tối đa 15 phút, vì server không lưu token.
 *
 * Cách giải: mỗi request, JwtAuthenticationFilter hỏi lớp này "user X bây giờ ra sao?" thay vì tin vai trò
 * trong token. Để không truy vấn DB ở MỌI request, kết quả được nhớ 30 giây; thao tác của admin gọi evict()
 * nên có hiệu lực NGAY trên máy chủ này (Render free chạy đúng 1 máy chủ).
 *
 *   Request ──▶ đọc JWT ──▶ AccountStateCache.get(userId) ──▶ không còn / bị khóa → coi như chưa đăng nhập (401)
 *                                    │ nhớ 30 giây                 còn          → vai trò lấy từ DB, không từ token
 *                                    ▼
 *                               users (1 truy vấn / người / 30 giây)
 */
@Component
public class AccountStateCache {
  static final Duration TTL = Duration.ofSeconds(30);
  /** Chặn bộ nhớ phình vô hạn: quá mức này thì xóa hết, các request sau tự nạp lại. */
  private static final int MAX_ENTRIES = 10_000;

  private final UserRepository users;
  private final RefreshTokenRepository refreshTokens; // [THÊM]
  private final Clock clock;
  private final ConcurrentHashMap<Long, Entry> cache = new ConcurrentHashMap<>();

  public AccountStateCache(UserRepository users, RefreshTokenRepository refreshTokens, Clock clock) {
    this.users = users;
    this.refreshTokens = refreshTokens;
    this.clock = clock;
  }

  /**
   * Vai trò hiện tại + bị khóa không + [THÊM] các thiết bị còn đăng nhập (familyId của refresh token).
   * empty = tài khoản không còn (đã bị xóa).
   */
  public record AccountState(Role role, boolean locked, Set<UUID> activeSessions) {
  }

  private record Entry(Optional<AccountState> state, Instant expiresAt) {
  }

  public Optional<AccountState> get(Long userId) {
    Instant now = clock.instant();
    Entry entry = cache.get(userId);
    if (entry != null && entry.expiresAt().isAfter(now)) {
      return entry.state();
    }
    Optional<AccountState> state = users.findById(userId)
        .map(u -> new AccountState(u.getRole(), u.isLocked(),
            Set.copyOf(refreshTokens.findActiveFamilies(userId))));
    if (cache.size() >= MAX_ENTRIES) {
      cache.clear();
    }
    cache.put(userId, new Entry(state, now.plus(TTL)));
    return state;
  }

  /**
   * [THÊM] Như get(userId) nhưng còn bắt access token phải thuộc một thiết bị CÒN đăng nhập.
   * sessionId null (token cũ chưa có claim "sid") → chỉ kiểm tài khoản.
   *
   * Không thấy sessionId trong bản nhớ: có thể thiết bị vừa đăng nhập SAU lúc nhớ (chưa tới 30 giây)
   * → đọc lại DB đúng một lần rồi mới kết luận. Phiên bị thu hồi thì lần đọc lại cũng không có → empty → 401.
   */
  public Optional<AccountState> get(Long userId, UUID sessionId) {
    Optional<AccountState> state = get(userId);
    if (sessionId == null || state.isEmpty() || state.get().activeSessions().contains(sessionId)) {
      return state;
    }
    evict(userId);
    return get(userId).filter(s -> s.activeSessions().contains(sessionId));
  }

  /** Gọi sau khi khóa / mở khóa / đổi vai trò / xóa: request kế tiếp của người đó đọc lại từ DB. */
  public void evict(Long userId) {
    cache.remove(userId);
  }

  /**
   * [THÊM] Xóa bản nhớ SAU KHI transaction commit. Xóa ngay trong transaction thì một request chạy song song
   * có thể đọc lại dữ liệu CŨ (chưa commit) và nhớ tiếp thêm 30 giây. Không có transaction → xóa luôn.
   */
  public void evictAfterCommit(Long userId) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          evict(userId);
        }
      });
    } else {
      evict(userId);
    }
  }
}
