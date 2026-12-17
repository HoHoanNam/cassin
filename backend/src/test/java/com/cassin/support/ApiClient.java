package com.cassin.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * [THÊM] Các bước lặp lại ở mọi IT: tạo tài khoản, đăng nhập.
 *
 * Mỗi test tạo người dùng MỚI với email ngẫu nhiên → các test không giẫm dữ liệu của nhau,
 * không cần xóa bảng sau mỗi test, chạy theo thứ tự nào cũng được.
 * (KHÔNG dùng @Transactional trên lớp test: nó bọc mọi thứ vào một transaction rồi rollback,
 *  làm sai đúng hành vi đang muốn kiểm tra, vd noRollbackFor của RefreshTokenService.rotate.)
 */
public final class ApiClient {

  public static final String PASSWORD = "matkhau-it-123";

  private final MockMvc mvc;

  public ApiClient(MockMvc mvc) {
    this.mvc = mvc;
  }

  public static String uniqueEmail(String prefix) {
    return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@it.local";
  }

  /** Đăng ký + đăng nhập một người học mới. */
  public ApiSession newLearner() throws Exception {
    String email = uniqueEmail("learner");
    register(email, PASSWORD);
    return login(email, PASSWORD);
  }

  /** [SỬA] Đăng ký rồi nhập luôn mã OTP (đọc từ TestAuthConfig) → tài khoản đã xác minh, đăng nhập được. */
  public void register(String email, String password) throws Exception {
    registerUnverified(email, password);
    ApiSession session = verify(email, TestAuthConfig.lastCode(email));
    // Nhập mã xong là đã đăng nhập (1 phiên). Đăng xuất luôn để test chỉ thấy các phiên do chính nó tạo
    // bằng login(), giống hành vi trước khi có OTP.
    mvc.perform(post("/api/auth/logout").cookie(session.refreshCookie()))
        .andExpect(status().isNoContent());
  }

  /** [THÊM] Chỉ đăng ký, chưa nhập mã. */
  public void registerUnverified(String email, String password) throws Exception {
    mvc.perform(post("/api/auth/register")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {"email": "%s", "password": "%s", "displayName": "IT"}
            """.formatted(email, password)))
        .andExpect(status().isCreated());
  }

  /** [THÊM] Nhập mã OTP đúng → đăng nhập luôn. */
  public ApiSession verify(String email, String code) throws Exception {
    MvcResult result = mvc.perform(post("/api/auth/verify-email")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {"email": "%s", "code": "%s"}
            """.formatted(email, code)))
        .andExpect(status().isOk())
        .andReturn();
    return ApiSession.from(email, result);
  }

  public ApiSession login(String email, String password) throws Exception {
    return login(email, password, null);
  }

  /** [THÊM] Đăng nhập "từ một thiết bị": gửi kèm header User-Agent (null = không gửi). */
  public ApiSession login(String email, String password, String userAgent) throws Exception {
    MockHttpServletRequestBuilder request = post("/api/auth/login");
    if (userAgent != null) {
      request.header(HttpHeaders.USER_AGENT, userAgent);
    }
    MvcResult result = mvc.perform(request
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
            {"email": "%s", "password": "%s"}
            """.formatted(email, password)))
        .andExpect(status().isOk())
        .andReturn();
    return ApiSession.from(email, result);
  }
}