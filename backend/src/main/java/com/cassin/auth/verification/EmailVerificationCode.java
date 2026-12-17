package com.cassin.auth.verification;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [THÊM] Mã OTP đang chờ nhập của MỘT người dùng (bảng email_verification_codes, V19).
 *
 * Chỉ lưu bản băm của mã. Gửi lại mã = ghi đè dòng này (mã cũ hết hiệu lực ngay).
 * Các giới hạn chống lạm dụng nằm ngay trong entity để service không phải tự nhớ.
 */
@Entity
@Table(name = "email_verification_codes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmailVerificationCode {

  /** Mã sống 10 phút. */
  public static final Duration TTL = Duration.ofMinutes(10);
  /** Nhập sai quá 5 lần thì mã bị hủy, phải gửi lại. */
  public static final int MAX_ATTEMPTS = 5;
  /** Hai lần gửi cách nhau ít nhất 60 giây. */
  public static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
  /** Tối đa 5 lần gửi mỗi giờ cho một tài khoản (chống spam hộp thư người khác). */
  public static final int MAX_SENDS_PER_WINDOW = 5;
  public static final Duration SEND_WINDOW = Duration.ofHours(1);

  @Id
  @Column(name = "user_id")
  private Long userId;

  @Column(name = "code_hash", nullable = false, length = 100)
  private String codeHash;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(nullable = false)
  private int attempts;

  @Column(name = "sent_at", nullable = false)
  private Instant sentAt;

  @Column(name = "window_started_at", nullable = false)
  private Instant windowStartedAt;

  @Column(name = "sends_in_window", nullable = false)
  private int sendsInWindow;

  public EmailVerificationCode(Long userId, String codeHash, Instant now) {
    this.userId = userId;
    this.windowStartedAt = now;
    this.sendsInWindow = 0;
    replaceCode(codeHash, now);
  }

  /** Còn được gửi thêm mã lúc này không (đủ 60 giây từ lần trước, chưa quá số lần trong giờ). */
  public boolean canResend(Instant now) {
    if (now.isBefore(sentAt.plus(RESEND_COOLDOWN))) {
      return false;
    }
    return !now.isBefore(windowStartedAt.plus(SEND_WINDOW)) || sendsInWindow < MAX_SENDS_PER_WINDOW;
  }

  /** Thay bằng mã mới: hạn mới, đếm lại số lần sai, cộng một lần gửi vào khung giờ. */
  public void replaceCode(String codeHash, Instant now) {
    if (!now.isBefore(windowStartedAt.plus(SEND_WINDOW))) {
      windowStartedAt = now;
      sendsInWindow = 0;
    }
    this.codeHash = codeHash;
    this.expiresAt = now.plus(TTL);
    this.attempts = 0;
    this.sentAt = now;
    this.sendsInWindow++;
  }

  public boolean isExpired(Instant now) {
    return !now.isBefore(expiresAt);
  }

  public boolean isLocked() {
    return attempts >= MAX_ATTEMPTS;
  }

  /** Ghi nhận một lần nhập sai, trả về số lần còn được thử. */
  public int recordFailedAttempt() {
    attempts++;
    return Math.max(0, MAX_ATTEMPTS - attempts);
  }
}
