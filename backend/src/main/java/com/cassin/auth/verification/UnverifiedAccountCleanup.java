package com.cassin.auth.verification;

import java.time.Clock;
import java.time.Duration;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.cassin.user.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Mỗi giờ xóa tài khoản đăng ký quá 24 giờ mà chưa xác minh email.
 *
 * Ai đó đăng ký bằng email của NGƯỜI KHÁC sẽ không nhập được mã → tài khoản kẹt "chưa xác minh".
 * Xóa đi để chủ thật của email đăng ký được (hoặc đăng nhập Google). Tài khoản chưa xác minh
 * chưa từng đăng nhập nên không có dữ liệu học nào bị mất.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UnverifiedAccountCleanup {

  static final Duration MAX_AGE = Duration.ofHours(24);

  private final UserRepository users;
  private final Clock clock;

  @Scheduled(cron = "0 15 * * * *", zone = "Asia/Ho_Chi_Minh") // phút 15 mỗi giờ
  @Transactional
  public void deleteStaleUnverified() {
    int deleted = users.deleteUnverifiedCreatedBefore(clock.instant().minus(MAX_AGE));
    if (deleted > 0) {
      log.info("Đã xóa {} tài khoản chưa xác minh email quá {} giờ", deleted, MAX_AGE.toHours());
    }
  }
}
