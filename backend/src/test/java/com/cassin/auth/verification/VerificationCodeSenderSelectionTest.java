package com.cassin.auth.verification;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * [THÊM] Spring tạo được ĐÚNG MỘT bean gửi mã theo cấu hình: EmailJS → Brevo → log.
 * (Bắt lỗi kiểu "No default constructor found" ngay khi chạy test, không đợi tới lúc deploy.)
 */
class VerificationCodeSenderSelectionTest {

  @Configuration
  @EnableConfigurationProperties(MailProperties.class)
  @Import({ EmailJsVerificationCodeSender.class, BrevoVerificationCodeSender.class, LoggingVerificationCodeSender.class })
  static class Senders {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Senders.class);

  @Test
  @DisplayName("Có EmailJS (kể cả có Brevo) → EmailJS")
  void emailJs() {
    runner.withPropertyValues("cassin.mail.emailjs.service-id=s", "cassin.mail.emailjs.template-id=t",
        "cassin.mail.emailjs.public-key=p", "cassin.mail.emailjs.private-key=k", "cassin.mail.brevo-api-key=b")
        .run(ctx -> {
          assertThat(ctx).hasNotFailed();
          assertThat(ctx).getBean(VerificationCodeSender.class).isInstanceOf(EmailJsVerificationCodeSender.class);
        });
  }

  @Test
  @DisplayName("Chỉ có Brevo → Brevo")
  void brevo() {
    runner.withPropertyValues("cassin.mail.brevo-api-key=b", "cassin.mail.sender-email=a@b.c")
        .run(ctx -> assertThat(ctx).getBean(VerificationCodeSender.class)
            .isInstanceOf(BrevoVerificationCodeSender.class));
  }

  @Test
  @DisplayName("Không cấu hình gì → chỉ in mã ra log")
  void logging() {
    runner.run(ctx -> assertThat(ctx).getBean(VerificationCodeSender.class)
        .isInstanceOf(LoggingVerificationCodeSender.class));
  }
}
