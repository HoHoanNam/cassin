package com.cassin.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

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
  private final Clock clock;
  private final ConcurrentHashMap<Long, Entry> cache = new ConcurrentHashMap<>();

  public AccountStateCache(UserRepository users, Clock clock) {
    this.users = users;
    this.clock = clock;
  }

  /** Vai trò hiện tại + bị khóa không. empty = tài khoản không còn (đã bị xóa). */
  public record AccountState(Role role, boolean locked) {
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
        .map(u -> new AccountState(u.getRole(), u.isLocked()));
    if (cache.size() >= MAX_ENTRIES) {
      cache.clear();
    }
    cache.put(userId, new Entry(state, now.plus(TTL)));
    return state;
  }

  /** Gọi sau khi khóa / mở khóa / đổi vai trò / xóa: request kế tiếp của người đó đọc lại từ DB. */
  public void evict(Long userId) {
    cache.remove(userId);
  }
}
