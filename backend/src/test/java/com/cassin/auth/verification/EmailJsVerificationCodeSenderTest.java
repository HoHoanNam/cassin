package com.cassin.auth.verification;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** [THÊM] Request gửi sang EmailJS đúng định dạng; EmailJS báo lỗi thì không làm hỏng luồng đăng ký. */
class EmailJsVerificationCodeSenderTest {
  private MockRestServiceServer server;
  private EmailJsVerificationCodeSender sender;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    MailProperties props = new MailProperties("", "", "Cassin",
        new MailProperties.EmailJs("service_x", "template_y", "public_z", "private_w"));
    sender = new EmailJsVerificationCodeSender(builder.build(), props);
  }

  @Test
  @DisplayName("Gửi đủ khóa + biến to_email, to_name, code")
  void sendsTemplateParams() {
    server.expect(requestTo("https://api.emailjs.com/api/v1.0/email/send"))
        .andExpect(method(HttpMethod.POST))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.service_id").value("service_x"))
        .andExpect(jsonPath("$.template_id").value("template_y"))
        .andExpect(jsonPath("$.user_id").value("public_z"))
        .andExpect(jsonPath("$.accessToken").value("private_w"))
        .andExpect(jsonPath("$.template_params.to_email").value("lan@example.com"))
        .andExpect(jsonPath("$.template_params.to_name").value("Lan"))
        .andExpect(jsonPath("$.template_params.code").value("482913"))
        .andRespond(withSuccess("OK", MediaType.TEXT_PLAIN));

    sender.send("lan@example.com", "Lan", "482913");
    server.verify();
  }

  @Test
  @DisplayName("EmailJS trả lỗi → chỉ ghi log, không ném lỗi ra ngoài")
  void swallowsErrors() {
    server.expect(requestTo("https://api.emailjs.com/api/v1.0/email/send"))
        .andRespond(withBadRequest().body("The Public Key is invalid"));
    sender.send("lan@example.com", "Lan", "482913");
    server.verify();
  }
}
