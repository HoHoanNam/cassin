package com.cassin.auth.verification;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cassin.common.BusinessException;
import com.cassin.user.User;

import lombok.RequiredArgsConstructor;

/**
 * [THÊM] Mã OTP 6 số xác minh email lúc đăng ký.
 *
 *   issue()  : tạo mã mới (ghi đè mã cũ), băm rồi lưu, gửi mã gốc tới hộp thư
 *   check()  : so mã người dùng nhập; đúng thì xóa mã, sai thì đếm lần sai
 *
 * Mã chỉ sống 10 phút, sai 5 lần là hủy, và chỉ lưu bản băm BCrypt: lộ database cũng không đọc được mã.
 */
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

  private static final SecureRandom RANDOM = new SecureRandom();

  private final EmailVerificationCodeRepository codes;
  private final PasswordEncoder passwordEncoder;
  private final VerificationCodeSender sender;
  private final Clock clock;

  /** Gửi mã cho người vừa đăng ký: luôn gửi, ghi đè mã cũ nếu có. */
  @Transactional
  public void issue(User user) {
    Instant now = clock.instant();
    String code = newCode();
    String hash = passwordEncoder.encode(code);
    codes.findById(user.getId()).ifPresentOrElse(
        existing -> existing.replaceCode(hash, now),
        () -> codes.save(new EmailVerificationCode(user.getId(), hash, now)));
    sender.send(user.getEmail(), user.getDisplayName(), code);
  }

  /**
   * Người dùng bấm "Gửi lại mã". Chưa đủ 60 giây hoặc đã gửi quá 5 lần trong giờ thì lặng lẽ bỏ qua
   * (giao diện đã có đồng hồ đếm ngược; trả lỗi riêng sẽ để lộ email nào đang chờ xác minh).
   */
  @Transactional
  public void resend(User user) {
    Instant now = clock.instant();
    EmailVerificationCode existing = codes.findById(user.getId()).orElse(null);
    if (existing != null && !existing.canResend(now)) {
      return;
    }
    issue(user);
  }

  /** Bỏ mã đang chờ (tài khoản vừa được xác minh bằng cách khác, vd liên kết Google). */
  @Transactional
  public void discard(User user) {
    codes.deleteById(user.getId());
  }

  /**
   * Kiểm tra mã. Đúng → xóa mã (dùng một lần). Sai → ném lỗi 400 kèm số lần còn lại.
   *
   * noRollbackFor: lần nhập sai PHẢI được lưu dù sau đó ném lỗi, nếu không giới hạn 5 lần vô tác dụng.
   */
  @Transactional(noRollbackFor = BusinessException.class)
  public void check(User user, String code) {
    Instant now = clock.instant();
    EmailVerificationCode stored = codes.findById(user.getId())
        .orElseThrow(EmailVerificationService::invalid);
    if (stored.isExpired(now)) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "CODE_EXPIRED",
          "Mã đã hết hạn. Bấm \"Gửi lại mã\" để nhận mã mới.");
    }
    if (stored.isLocked()) {
      throw tooManyAttempts();
    }
    if (code == null || !passwordEncoder.matches(code.strip(), stored.getCodeHash())) {
      int left = stored.recordFailedAttempt();
      if (left == 0) {
        throw tooManyAttempts();
      }
      throw new BusinessException(HttpStatus.BAD_REQUEST, "CODE_INVALID",
          "Mã không đúng. Bạn còn " + left + " lần thử.");
    }
    codes.delete(stored);
  }

  static BusinessException invalid() {
    return new BusinessException(HttpStatus.BAD_REQUEST, "CODE_INVALID", "Mã không đúng hoặc đã hết hạn.");
  }

  private static BusinessException tooManyAttempts() {
    return new BusinessException(HttpStatus.BAD_REQUEST, "CODE_LOCKED",
        "Bạn đã nhập sai quá nhiều lần. Bấm \"Gửi lại mã\" để nhận mã mới.");
  }

  /** 6 chữ số, có thể bắt đầu bằng 0 (000123). */
  static String newCode() {
    return String.format("%06d", RANDOM.nextInt(1_000_000));
  }
}
