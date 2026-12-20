package com.cassin.auth.verification;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Gửi mã xác minh qua EmailJS: EmailJS dùng chính tài khoản Gmail đã kết nối để gửi,
 * nên không cần domain riêng và mail đi từ địa chỉ Gmail thật (ít vào Spam hơn).
 *
 *   Backend ──HTTPS──▶ api.emailjs.com ──▶ Gmail đã kết nối ──▶ hộp thư người dùng
 *
 * Gói free: 200 email/tháng. Gọi từ server phải bật "Allow EmailJS API for non-browser applications"
 * (Account → Security) và gửi kèm private key (accessToken).
 * Nội dung email nằm trong template trên EmailJS; ở đây chỉ truyền biến to_email, to_name, code.
 */
@Slf4j
@Component
@ConditionalOnExpression("'${cassin.mail.emailjs.private-key:}' != ''")
class EmailJsVerificationCodeSender implements VerificationCodeSender {

  private static final String ENDPOINT = "https://api.emailjs.com/api/v1.0/email/send";

  private final RestClient http;
  private final MailProperties.EmailJs config;

  // [SỬA] Có 2 constructor nên phải chỉ rõ Spring dùng cái nào, nếu không Spring tìm constructor rỗng và báo lỗi
  @Autowired
  EmailJsVerificationCodeSender(MailProperties props) {
    this(RestClient.create(), props);
  }

  /** Cho unit test truyền RestClient giả. */
  EmailJsVerificationCodeSender(RestClient http, MailProperties props) {
    this.http = http;
    this.config = props.emailjs();
  }

  @Override
  public void send(String email, String displayName, String code) {
    Map<String, Object> body = Map.of(
        "service_id", config.serviceId(),
        "template_id", config.templateId(),
        "user_id", config.publicKey(),
        "accessToken", config.privateKey(),
        "template_params", Map.of("to_email", email, "to_name", displayName, "code", code));
    try {
      http.post()
          .uri(ENDPOINT)
          .contentType(MediaType.APPLICATION_JSON)
          .body(body)
          .retrieve()
          .toBodilessEntity();
    } catch (RestClientException e) {
      // Không ném tiếp: tài khoản đã tạo, người dùng bấm "Gửi lại mã" là thử lại được.
      log.error("Gửi mã xác minh tới {} qua EmailJS thất bại: {}", email, e.getMessage());
    }
  }
}
