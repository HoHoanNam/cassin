package com.cassin.auth.verification;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Chưa cấu hình dịch vụ email (EMAILJS_PRIVATE_KEY và BREVO_API_KEY đều trống): in mã ra log để vẫn đăng ký và test được trên máy dev.
 * Lúc deploy cho người dùng thật phải đặt BREVO_API_KEY, nếu không họ không bao giờ nhận được mã.
 */
@Slf4j
@Component
// [SỬA] chỉ khi chưa cấu hình cả Brevo lẫn EmailJS
@ConditionalOnExpression("'${cassin.mail.brevo-api-key:}' == '' and '${cassin.mail.emailjs.private-key:}' == ''")
class LoggingVerificationCodeSender implements VerificationCodeSender {

  @Override
  public void send(String email, String displayName, String code) {
    log.warn("Chưa cấu hình gửi email (EMAILJS_* hoặc BREVO_API_KEY). Mã xác minh cho {}: {}", email, code);
  }
}
