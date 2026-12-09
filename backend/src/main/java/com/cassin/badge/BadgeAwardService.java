package com.cassin.badge;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.cassin.badge.event.BadgeTrigger;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Cấp huy hiệu: với mỗi rule quan tâm sự kiện → tính tiến độ → cấp MỌI cấp đã đủ mốc mà chưa có.
 *
 * Nhảy nhiều cấp một lúc (vd nhập CSV 120 từ: 0 → cấp I và II) thì cấp đủ từng cấp; popup chỉ hiện cấp cao nhất
 * (BadgeService.unseen lo phần đó). Chạy lại bao nhiêu lần cũng an toàn: award() bỏ qua cấp đã có.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BadgeAwardService {
  private final BadgeRuleRegistry registry;
  private final BadgeTierRepository tierRepository;
  private final UserBadgeRepository userBadgeRepository;
  private final Clock clock;

  /** Các cấp VỪA được cấp trong lần gọi này (dùng cho log và test). */
  public record Awarded(String code, int level) {
  }

  /**
   * REQUIRES_NEW, KHÔNG phải REQUIRED: method này được gọi từ listener AFTER_COMMIT. Lúc đó transaction của
   * hành động học tập đã commit nhưng vẫn còn "gắn" vào thread (khi chạy đồng bộ, vd trong test).
   * REQUIRED sẽ nhập vào transaction đã xong đó → các INSERT không bao giờ được commit, huy hiệu mất im lặng.
   * REQUIRES_NEW luôn mở transaction mới, đúng cả khi chạy @Async lẫn đồng bộ.
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public List<Awarded> evaluate(BadgeTrigger event) {
    List<BadgeRule> rules = registry.listeningTo(event);
    if (rules.isEmpty()) {
      return List.of();
    }
    // [SỬA] Đọc bảng cấp (35 dòng) và các cấp người này đã có MỘT lần cho cả sự kiện,
    // thay vì mỗi rule một câu findByCode + mỗi cấp đã đạt một câu INSERT (kể cả cấp đã có).
    Map<String, List<BadgeTier>> tiersByCode = tierRepository.findAllOrdered().stream()
        .collect(Collectors.groupingBy(BadgeTier::badgeCode));
    Set<UserBadgeId> owned = ownedBy(event.userId());
    List<Awarded> awarded = new ArrayList<>();
    for (BadgeRule rule : rules) {
      awarded.addAll(evaluate(rule, event.userId(), tiersByCode.getOrDefault(rule.code(), List.of()), owned));
    }
    if (!awarded.isEmpty()) {
      log.info("Cấp huy hiệu cho user {}: {}", event.userId(), awarded);
    }
    return awarded;
  }

  /** Xét một huy hiệu cho một người, bỏ qua sự kiện (dùng khi cần chấm lại, vd job bù dữ liệu cũ). */
  @Transactional
  public List<Awarded> evaluate(BadgeRule rule, Long userId) {
    return evaluate(rule, userId, tierRepository.findByCode(rule.code()), ownedBy(userId));
  }

  /**
   * [SỬA] tiers: các cấp của huy hiệu, theo level tăng dần. owned: các cấp người này đã có lúc bắt đầu xét.
   *   - Đã có MỌI cấp → bỏ qua luôn, không chạy câu đếm tiến độ (huy hiệu đã tối đa thì không còn gì để cấp).
   *   - Cấp đã có → không gửi INSERT. Cấp chưa có vẫn đi qua award() "on conflict do nothing", nên hai sự kiện
   *     chạy song song cùng cấp một cấp vẫn chỉ một bên được tính là "vừa cấp", như trước.
   */
  private List<Awarded> evaluate(BadgeRule rule, Long userId, List<BadgeTier> tiers, Set<UserBadgeId> owned) {
    if (tiers.isEmpty() || tiers.stream().allMatch(tier -> owned.contains(idOf(userId, tier)))) {
      return List.of();
    }
    long progress = rule.progress(userId);
    Instant now = clock.instant();
    List<Awarded> awarded = new ArrayList<>();
    for (BadgeTier tier : tiers) {
      if (progress < tier.getTarget()) {
        break; // mốc tăng dần (V18 tự kiểm) → cấp này chưa đạt thì cấp sau cũng chưa
      }
      if (owned.contains(idOf(userId, tier))) {
        continue;
      }
      if (userBadgeRepository.award(userId, rule.code(), (short) tier.level(), now) == 1) {
        awarded.add(new Awarded(rule.code(), tier.level()));
      }
    }
    return awarded;
  }

  private Set<UserBadgeId> ownedBy(Long userId) {
    return userBadgeRepository.findByIdUserId(userId).stream().map(UserBadge::getId).collect(Collectors.toSet());
  }

  private static UserBadgeId idOf(Long userId, BadgeTier tier) {
    return new UserBadgeId(userId, tier.badgeCode(), (short) tier.level());
  }
}
