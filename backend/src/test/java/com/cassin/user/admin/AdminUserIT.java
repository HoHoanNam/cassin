package com.cassin.user.admin;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.cassin.support.ApiClient;
import com.cassin.support.ApiSession;
import com.cassin.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;

/**
 * [THÊM] Quản lý người dùng chạy thật: PostgreSQL + Flyway V22 + filter JWT + AccountStateCache.
 * Trọng tâm: thao tác của admin có hiệu lực NGAY với token đang cầm, không đợi access token hết hạn.
 */
@IntegrationTest
class AdminUserIT {
  private static final String ADMIN_EMAIL = "admin@it.local";
  private static final String ADMIN_PASSWORD = "admin-it-12345";

  @Autowired
  MockMvc mvc;

  ApiClient api;
  ApiSession admin;
  long adminId;

  @BeforeEach
  void setUp() throws Exception {
    api = new ApiClient(mvc);
    admin = api.login(ADMIN_EMAIL, ADMIN_PASSWORD);
    adminId = idOf(admin);
  }

  @Test
  @DisplayName("Danh sách: tìm theo email, lọc vai trò / trạng thái, phân trang; học viên gọi → 403")
  void listAndFilter() throws Exception {
    ApiSession lan = api.newLearner();
    send(admin, get("/api/admin/users").param("q", lan.email().substring(0, 15)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].email").value(lan.email()))
        .andExpect(jsonPath("$.content[0].status").value("ACTIVE"))
        .andExpect(jsonPath("$.content[0].hasPassword").value(true))
        .andExpect(jsonPath("$.content[0].googleLinked").value(false))
        .andExpect(jsonPath("$.content[0].activeSessions").value(1))
        .andExpect(jsonPath("$.content[0].lastLoginAt").isNotEmpty());
    send(admin, get("/api/admin/users").param("role", "ADMIN"))
        .andExpect(jsonPath("$.content[*].role", everyItem(is("ADMIN"))));
    send(admin, get("/api/admin/users").param("size", "2").param("sort", "email,asc"))
        .andExpect(jsonPath("$.content", hasSize(2)))
        .andExpect(jsonPath("$.size").value(2));
    // Ký tự đặc biệt của LIKE không làm khớp tất cả
    send(admin, get("/api/admin/users").param("q", "%")).andExpect(jsonPath("$.totalElements").value(0));
    send(admin, get("/api/admin/users/overview"))
        .andExpect(jsonPath("$.total", greaterThanOrEqualTo(2)))
        .andExpect(jsonPath("$.admins", greaterThanOrEqualTo(1)));

    send(lan, get("/api/admin/users")).andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("Khóa: token đang cầm bị từ chối NGAY, refresh và đăng nhập báo lý do; mở khóa là đăng nhập lại được")
  void lockAndUnlock() throws Exception {
    ApiSession lan = api.newLearner();
    long lanId = idOf(lan);

    send(admin, patch("/api/admin/users/" + lanId + "/lock"), "{\"reason\": \"Spam trong chat\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("LOCKED"))
        .andExpect(jsonPath("$.lock.reason").value("Spam trong chat"))
        .andExpect(jsonPath("$.lock.lockedBy").value(ADMIN_EMAIL))
        .andExpect(jsonPath("$.sessions", hasSize(0)))
        .andExpect(jsonPath("$.actions[0].action").value("LOCK"));

    send(lan, get("/api/me")).andExpect(status().isUnauthorized()); // access token còn hạn nhưng bị chặn
    mvc.perform(post("/api/auth/refresh").cookie(lan.refreshCookie())).andExpect(status().isUnauthorized());
    login(lan.email()).andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"))
        .andExpect(jsonPath("$.message", containsString("Spam trong chat")));
    send(admin, get("/api/admin/users").param("status", "LOCKED").param("q", lan.email()))
        .andExpect(jsonPath("$.totalElements").value(1));

    send(admin, patch("/api/admin/users/" + lanId + "/unlock"))
        .andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.lock").doesNotExist())
        .andExpect(jsonPath("$.actions[0].action").value("UNLOCK"));
    login(lan.email()).andExpect(status().isOk());
  }

  @Test
  @DisplayName("Đăng xuất mọi thiết bị: refresh VÀ access token đang cầm hết hiệu lực ngay, tài khoản không bị khóa")
  void logoutAll() throws Exception {
    ApiSession lan = api.newLearner();
    ApiSession iphone = api.login(lan.email(), ApiClient.PASSWORD, "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)");
    send(iphone, get("/api/me")).andExpect(status().isOk()); // thiết bị vừa đăng nhập dùng được ngay (cache tự nạp lại)
    long lanId = idOf(lan);
    send(admin, get("/api/admin/users/" + lanId)).andExpect(jsonPath("$.sessions", hasSize(2)));

    send(admin, post("/api/admin/users/" + lanId + "/logout-all"))
        .andExpect(jsonPath("$.sessions", hasSize(0)))
        .andExpect(jsonPath("$.actions[0].action").value("LOGOUT_ALL"))
        .andExpect(jsonPath("$.actions[0].detail").value("2 thiết bị"));
    mvc.perform(post("/api/auth/refresh").cookie(lan.refreshCookie())).andExpect(status().isUnauthorized());
    // [THÊM] Access token đang cầm (còn hạn 15 phút) cũng bị từ chối NGAY, không dùng tiếp được nữa
    send(lan, get("/api/me")).andExpect(status().isUnauthorized());
    send(iphone, get("/api/me")).andExpect(status().isUnauthorized());
    login(lan.email()).andExpect(status().isOk());
  }

  @Test
  @DisplayName("Đổi vai trò có hiệu lực ngay với token đang cầm (không đợi 15 phút)")
  void changeRole() throws Exception {
    ApiSession lan = api.newLearner();
    long lanId = idOf(lan);
    send(lan, get("/api/admin/users")).andExpect(status().isForbidden());

    send(admin, patch("/api/admin/users/" + lanId + "/role"), "{\"role\": \"ADMIN\"}")
        .andExpect(jsonPath("$.role").value("ADMIN"))
        .andExpect(jsonPath("$.actions[0].detail").value("USER → ADMIN"));
    // [SỬA] Đổi vai trò thu hồi mọi phiên → token cũ bị từ chối ngay; đăng nhập lại là có quyền mới
    send(lan, get("/api/admin/users")).andExpect(status().isUnauthorized());
    lan = api.login(lan.email(), ApiClient.PASSWORD);
    send(lan, get("/api/admin/users")).andExpect(status().isOk());

    // Admin khác không khóa / xóa được: phải hạ quyền trước
    send(admin, patch("/api/admin/users/" + lanId + "/lock"), "{\"reason\": \"x\"}")
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TARGET_IS_ADMIN"));
    send(admin, delete("/api/admin/users/" + lanId).param("confirmEmail", lan.email()))
        .andExpect(status().isConflict());

    send(admin, patch("/api/admin/users/" + lanId + "/role"), "{\"role\": \"USER\"}")
        .andExpect(jsonPath("$.role").value("USER"));
    send(lan, get("/api/admin/users")).andExpect(status().isUnauthorized());
    lan = api.login(lan.email(), ApiClient.PASSWORD);
    send(lan, get("/api/admin/users")).andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("Không tự thao tác lên chính mình; trang chi tiết đánh dấu self")
  void cannotModifySelf() throws Exception {
    send(admin, get("/api/admin/users/" + adminId)).andExpect(jsonPath("$.self").value(true));
    send(admin, patch("/api/admin/users/" + adminId + "/lock"), "{\"reason\": \"x\"}")
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CANNOT_MODIFY_SELF"));
    send(admin, patch("/api/admin/users/" + adminId + "/role"), "{\"role\": \"USER\"}")
        .andExpect(status().isConflict());
    send(admin, post("/api/admin/users/" + adminId + "/logout-all")).andExpect(status().isConflict());
    send(admin, delete("/api/admin/users/" + adminId).param("confirmEmail", ADMIN_EMAIL))
        .andExpect(status().isConflict());
    send(admin, patch("/api/admin/users/" + adminId + "/lock"), "{\"reason\": \"  \"}")
        .andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName("Xóa: phải gõ đúng email; xóa xong mọi dữ liệu theo, nhật ký vẫn còn")
  void deleteUser() throws Exception {
    ApiSession lan = api.newLearner();
    long lanId = idOf(lan);
    // Có dữ liệu học tập: một bộ từ cá nhân
    send(lan, post("/api/decks"), "{\"deckName\": \"Bộ của Lan\"}");
    send(admin, get("/api/admin/users/" + lanId)).andExpect(jsonPath("$.stats.decks").value(1));

    send(admin, delete("/api/admin/users/" + lanId).param("confirmEmail", "sai@it.local"))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CONFIRM_EMAIL_MISMATCH"));
    send(admin, delete("/api/admin/users/" + lanId).param("confirmEmail", " " + lan.email().toUpperCase() + " "))
        .andExpect(status().isNoContent());

    send(admin, get("/api/admin/users/" + lanId)).andExpect(status().isNotFound());
    send(lan, get("/api/me")).andExpect(status().isUnauthorized());
    login(lan.email()).andExpect(status().isUnauthorized());
    send(admin, get("/api/admin/users").param("q", lan.email())).andExpect(jsonPath("$.totalElements").value(0));
  }

  @Test
  @DisplayName("Chi tiết: hồ sơ, cách đăng nhập, thống kê, thiết bị")
  void detail() throws Exception {
    ApiSession lan = api.newLearner();
    long lanId = idOf(lan);
    send(admin, get("/api/admin/users/" + lanId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value(lan.email()))
        .andExpect(jsonPath("$.emailVerified").value(true))
        .andExpect(jsonPath("$.hasPassword").value(true))
        .andExpect(jsonPath("$.self").value(false))
        .andExpect(jsonPath("$.stats.decks").value(0))
        .andExpect(jsonPath("$.stats.lastStudyDay").doesNotExist())
        .andExpect(jsonPath("$.sessions", hasSize(1)))
        .andExpect(jsonPath("$.actions", hasSize(0)));
    send(admin, get("/api/admin/users/99999999")).andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    send(admin, get("/api/admin/users").param("q", lan.email()).param("status", "UNVERIFIED"))
        .andExpect(jsonPath("$.totalElements").value(0));
    send(admin, get("/api/admin/users").param("q", lan.email()).param("provider", "GOOGLE"))
        .andExpect(jsonPath("$.totalElements").value(0));
    send(admin, get("/api/admin/users").param("q", lan.email()).param("provider", "PASSWORD"))
        .andExpect(jsonPath("$.content[*].email", contains(lan.email())));
  }

  // ─────────────── helpers ───────────────

  private long idOf(ApiSession session) throws Exception {
    String body = send(session, get("/api/me")).andReturn().getResponse().getContentAsString();
    return ((Number) JsonPath.read(body, "$.id")).longValue();
  }

  private ResultActions login(String email) throws Exception {
    return mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON)
        .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, ApiClient.PASSWORD)));
  }

  private ResultActions send(ApiSession who, MockHttpServletRequestBuilder request) throws Exception {
    return send(who, request, null);
  }

  private ResultActions send(ApiSession who, MockHttpServletRequestBuilder request, String json) throws Exception {
    request.header(AUTHORIZATION, who.bearer());
    if (json != null) {
      request.contentType(APPLICATION_JSON).content(json);
    }
    return mvc.perform(request);
  }
}
