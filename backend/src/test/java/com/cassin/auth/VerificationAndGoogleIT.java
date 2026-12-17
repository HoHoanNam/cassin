package com.cassin.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.cassin.support.ApiClient;
import com.cassin.support.ApiSession;
import com.cassin.support.IntegrationTest;
import com.cassin.support.MutableClock;
import com.cassin.support.TestAuthConfig;
import com.cassin.user.User;
import com.cassin.user.UserRepository;

/** [THÊM] Mã OTP khi đăng ký + đăng nhập Google, chạy thật tới PostgreSQL. */
@IntegrationTest
class VerificationAndGoogleIT {

  @Autowired MockMvc mvc;
  @Autowired MutableClock clock;
  @Autowired UserRepository users;
  @Autowired com.cassin.auth.verification.UnverifiedAccountCleanup cleanup;

  ApiClient api;

  @BeforeEach
  void setUp() {
    clock.reset();
    api = new ApiClient(mvc);
  }

  private ResultActions postJson(String url, String json) throws Exception {
    return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private ResultActions login(String email, String password) throws Exception {
    return postJson("/api/auth/login", """
        {"email": "%s", "password": "%s"}""".formatted(email, password));
  }

  private ResultActions verifyCode(String email, String code) throws Exception {
    return postJson("/api/auth/verify-email", """
        {"email": "%s", "code": "%s"}""".formatted(email, code));
  }

  private ResultActions google(String credential) throws Exception {
    return postJson("/api/auth/google", """
        {"credential": "%s"}""".formatted(credential));
  }

  private static String other(String code) {
    return code.equals("000000") ? "111111" : "000000";
  }

  // ------------------------------ OTP ------------------------------

  @Test
  @DisplayName("Đăng ký → chưa đăng nhập được (403) → nhập mã → đăng nhập được")
  void register_verify_login() throws Exception {
    String email = ApiClient.uniqueEmail("otp");
    api.registerUnverified(email, ApiClient.PASSWORD);

    login(email, ApiClient.PASSWORD)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
    // sai mật khẩu vẫn là 401 như cũ: không lộ "email này đang chờ xác minh"
    login(email, "sai-mat-khau-1").andExpect(status().isUnauthorized());

    ApiSession session = api.verify(email, TestAuthConfig.lastCode(email));
    mvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value(email));
    login(email, ApiClient.PASSWORD).andExpect(status().isOk());
  }

  @Test
  @DisplayName("Sai mã: đếm lần thử thật sự được lưu; sai 5 lần thì khóa mã")
  void wrongCode_attemptsPersist_thenLocked() throws Exception {
    String email = ApiClient.uniqueEmail("otp-wrong");
    api.registerUnverified(email, ApiClient.PASSWORD);
    String code = TestAuthConfig.lastCode(email);

    verifyCode(email, other(code))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("còn 4")));
    for (int i = 0; i < 3; i++) {
      verifyCode(email, other(code)).andExpect(jsonPath("$.code").value("CODE_INVALID"));
    }
    verifyCode(email, other(code)).andExpect(jsonPath("$.code").value("CODE_LOCKED"));
    verifyCode(email, code).andExpect(jsonPath("$.code").value("CODE_LOCKED"));

    // gửi lại mã mới (sau 60 giây) thì nhập được
    clock.advance(Duration.ofSeconds(61));
    postJson("/api/auth/resend-code", """
        {"email": "%s"}""".formatted(email)).andExpect(status().isNoContent());
    api.verify(email, TestAuthConfig.lastCode(email));
  }

  @Test
  @DisplayName("Mã hết hạn sau 10 phút")
  void code_expiresAfterTenMinutes() throws Exception {
    String email = ApiClient.uniqueEmail("otp-exp");
    api.registerUnverified(email, ApiClient.PASSWORD);
    clock.advance(Duration.ofMinutes(10).plusSeconds(1));
    verifyCode(email, TestAuthConfig.lastCode(email)).andExpect(jsonPath("$.code").value("CODE_EXPIRED"));
  }

  @Test
  @DisplayName("resend-code luôn 204, kể cả email không tồn tại hoặc đã xác minh")
  void resend_alwaysNoContent() throws Exception {
    String verified = ApiClient.uniqueEmail("otp-done");
    api.register(verified, ApiClient.PASSWORD);
    for (String email : new String[] { verified, ApiClient.uniqueEmail("ma") }) {
      postJson("/api/auth/resend-code", """
          {"email": "%s"}""".formatted(email)).andExpect(status().isNoContent());
    }
  }

  @Test
  @DisplayName("Đăng ký lại email đã xác minh → 409; email chưa xác minh → thay mật khẩu, gửi mã mới")
  void reRegister() throws Exception {
    String verified = ApiClient.uniqueEmail("dup");
    api.register(verified, ApiClient.PASSWORD);
    postJson("/api/auth/register", """
        {"email": "%s", "password": "%s", "displayName": "X"}""".formatted(verified, "khac-12345"))
        .andExpect(status().isConflict());

    String pending = ApiClient.uniqueEmail("pending");
    api.registerUnverified(pending, "mat-khau-dau-1");
    clock.advance(Duration.ofSeconds(61));
    api.registerUnverified(pending, "mat-khau-moi-2");
    api.verify(pending, TestAuthConfig.lastCode(pending));
    login(pending, "mat-khau-dau-1").andExpect(status().isUnauthorized());
    login(pending, "mat-khau-moi-2").andExpect(status().isOk());
  }

  @Test
  @DisplayName("Tài khoản chưa xác minh quá 24 giờ bị dọn, tài khoản đã xác minh giữ nguyên")
  void cleanup_deletesOnlyStaleUnverified() throws Exception {
    String stale = ApiClient.uniqueEmail("stale");
    String kept = ApiClient.uniqueEmail("kept");
    api.registerUnverified(stale, ApiClient.PASSWORD);
    api.register(kept, ApiClient.PASSWORD);

    clock.advance(Duration.ofHours(25));
    cleanup.deleteStaleUnverified();

    assertThat(users.findByEmail(stale)).isEmpty();
    assertThat(users.findByEmail(kept)).isPresent();
  }

  // ------------------------------ Google ------------------------------

  @Test
  @DisplayName("Google cùng email với tài khoản cũ → CÙNG user_id, mật khẩu cũ vẫn dùng được")
  void google_linksExistingAccount_keepsDataAndPassword() throws Exception {
    String email = ApiClient.uniqueEmail("link");
    api.register(email, ApiClient.PASSWORD);
    Long idBefore = users.findByEmail(email).orElseThrow().getId();

    MvcResult result = google("google:sub-" + idBefore + "-x:" + email.toUpperCase())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.email").value(email))
        .andReturn();
    ApiSession session = ApiSession.from(email, result);
    mvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, session.bearer()))
        .andExpect(status().isOk());

    User after = users.findByEmail(email).orElseThrow();
    assertThat(after.getId()).isEqualTo(idBefore);
    assertThat(after.getGoogleSub()).isEqualTo("sub-" + idBefore + "-x");
    login(email, ApiClient.PASSWORD).andExpect(status().isOk());

    // lần sau tìm theo google_sub, kể cả khi Google báo email khác (người dùng đổi email Google)
    google("google:sub-" + idBefore + "-x:" + ApiClient.uniqueEmail("doi"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.email").value(email));
  }

  @Test
  @DisplayName("Google với email mới → tạo tài khoản không mật khẩu; đăng nhập mật khẩu bị từ chối")
  void google_newAccount() throws Exception {
    String email = ApiClient.uniqueEmail("gnew");
    google("google:sub-new-" + email.hashCode() + ":" + email)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.email").value(email));
    User created = users.findByEmail(email).orElseThrow();
    assertThat(created.isEmailVerified()).isTrue();
    assertThat(created.hasPassword()).isFalse();
    login(email, "bat-ky-12345").andExpect(status().isUnauthorized());
    // đăng ký lại bằng email đó → 409 (đã là tài khoản thật)
    postJson("/api/auth/register", """
        {"email": "%s", "password": "%s", "displayName": "X"}""".formatted(email, "khac-12345"))
        .andExpect(status().isConflict());
  }

  @Test
  @DisplayName("Người lạ đăng ký trước email của bạn (chưa xác minh) → bạn vào bằng Google, mật khẩu của người lạ bị xóa")
  void google_takesOverUnverifiedSquatter() throws Exception {
    String email = ApiClient.uniqueEmail("squat");
    api.registerUnverified(email, "mat-khau-ke-la-1");
    google("google:sub-owner-" + email.hashCode() + ":" + email).andExpect(status().isOk());

    login(email, "mat-khau-ke-la-1").andExpect(status().isUnauthorized());
    verifyCode(email, TestAuthConfig.lastCode(email)).andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName("Google chưa xác minh email → 401; token giả → 401")
  void google_rejections() throws Exception {
    google("google:sub-u:" + ApiClient.uniqueEmail("gu") + ":unverified")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("GOOGLE_EMAIL_UNVERIFIED"));
    google("rac").andExpect(status().isUnauthorized());
  }

  @Test
  @DisplayName("GET /api/auth/config công khai")
  void config_isPublic() throws Exception {
    mvc.perform(get("/api/auth/config")).andExpect(status().isOk());
  }
}
