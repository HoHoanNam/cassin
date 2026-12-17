package com.cassin.auth.verification;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * [THÊM] cassin.mail.* trong application.yml.
 *
 * @param brevoApiKey API key của Brevo (Dashboard → SMTP &amp; API → API Keys). Trống = chỉ in mã ra log.
 * @param senderEmail email gửi đi, phải được xác minh là "sender" trong Brevo trước
 * @param senderName  tên hiển thị của người gửi
 */
@ConfigurationProperties(prefix = "cassin.mail")
public record MailProperties(String brevoApiKey, String senderEmail, String senderName) {
}
