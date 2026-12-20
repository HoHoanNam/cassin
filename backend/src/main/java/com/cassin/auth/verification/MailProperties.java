package com.cassin.auth.verification;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * [THÊM] cassin.mail.* trong application.yml.
 *
 * Chọn cách gửi mã xác minh theo thứ tự (chỉ một bean VerificationCodeSender được tạo):
 *   1. có emailjs.private-key → EmailJsVerificationCodeSender (gửi bằng Gmail cá nhân qua EmailJS)
 *   2. có brevo-api-key        → BrevoVerificationCodeSender
 *   3. không có gì             → LoggingVerificationCodeSender (chỉ in mã ra log)
 *
 * @param brevoApiKey API key của Brevo (Dashboard → SMTP &amp; API → API Keys)
 * @param senderEmail email gửi đi qua Brevo, phải được xác minh là "sender" trong Brevo trước
 * @param senderName  tên hiển thị của người gửi (Brevo)
 * @param emailjs     [THÊM] cấu hình EmailJS
 */
@ConfigurationProperties(prefix = "cassin.mail")
public record MailProperties(String brevoApiKey, String senderEmail, String senderName, EmailJs emailjs) {

  /**
   * [THÊM] EmailJS (https://www.emailjs.com): Dashboard → Email Services / Email Templates / Account.
   * Template phải dùng các biến {{to_email}} (ô To Email), {{to_name}}, {{code}}.
   */
  public record EmailJs(String serviceId, String templateId, String publicKey, String privateKey) {
  }
}
