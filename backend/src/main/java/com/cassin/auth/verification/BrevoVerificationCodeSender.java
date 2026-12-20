package com.cassin.auth.verification;

import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.HtmlUtils;

import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Gửi mã xác minh qua API gửi email của Brevo (HTTPS, không dùng SMTP).
 *
 * Vì sao API HTTPS thay cho SMTP: nhiều dịch vụ hosting miễn phí chặn cổng SMTP (25/465/587),
 * còn HTTPS thì luôn mở. Không cần thêm thư viện: dùng RestClient có sẵn của Spring.
 */
@Slf4j
@Component
// [SỬA] EmailJS được ưu tiên: chỉ dùng Brevo khi chưa cấu hình EmailJS
@ConditionalOnExpression("'${cassin.mail.brevo-api-key:}' != '' and '${cassin.mail.emailjs.private-key:}' == ''")
class BrevoVerificationCodeSender implements VerificationCodeSender {

  private static final String ENDPOINT = "https://api.brevo.com/v3/smtp/email";

  private final RestClient http;
  private final MailProperties props;

  BrevoVerificationCodeSender(MailProperties props) {
    this.http = RestClient.create();
    this.props = props;
  }

  @Override
  public void send(String email, String displayName, String code) {
    String name = HtmlUtils.htmlEscape(displayName);
    String html = """
        <div style="font-family:Arial,sans-serif;color:#23264a;max-width:480px">
          <p>Chào %s,</p>
          <p>Mã xác minh tài khoản Cassin của bạn là:</p>
          <p style="font-size:32px;font-weight:700;letter-spacing:8px;color:#1f4fb5">%s</p>
          <p>Mã có hiệu lực trong 10 phút. Nếu bạn không đăng ký Cassin, hãy bỏ qua email này.</p>
        </div>
        """.formatted(name, code);
    Map<String, Object> body = Map.of(
        "sender", Map.of("name", props.senderName(), "email", props.senderEmail()),
        "to", List.of(Map.of("email", email, "name", displayName)),
        "subject", "Mã xác minh Cassin: " + code,
        "htmlContent", html,
        "textContent", "Mã xác minh tài khoản Cassin của bạn là " + code + ". Mã có hiệu lực trong 10 phút.");
    try {
      http.post()
          .uri(ENDPOINT)
          .header("api-key", props.brevoApiKey())
          .contentType(MediaType.APPLICATION_JSON)
          .body(body)
          .retrieve()
          .toBodilessEntity();
    } catch (RestClientException e) {
      // Không ném tiếp: tài khoản đã tạo, người dùng bấm "Gửi lại mã" là thử lại được.
      log.error("Gửi mã xác minh tới {} thất bại: {}", email, e.getMessage());
    }
  }
}
