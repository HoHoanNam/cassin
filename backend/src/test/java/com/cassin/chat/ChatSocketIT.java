package com.cassin.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import com.cassin.support.ApiClient;
import com.cassin.support.ApiSession;
import com.cassin.support.LocalPostgresConfig;
import com.cassin.support.PostgresContainerConfig;
import com.cassin.support.TestAuthConfig;
import com.cassin.support.TestClockConfig;
import com.cassin.user.UserRepository;

/**
 * [THÊM] Chat tư vấn qua WebSocket THẬT: máy chủ chạy trên cổng ngẫu nhiên, test nối vào bằng STOMP client
 * như trình duyệt (khác các *IT khác dùng MockMvc, không có cổng mạng).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("it")
@Import({ PostgresContainerConfig.class, LocalPostgresConfig.class, TestClockConfig.class, TestAuthConfig.class })
class ChatSocketIT {
  private static final long WAIT_SECONDS = 5;

  @LocalServerPort int port;
  @Autowired MockMvc mvc;
  @Autowired UserRepository users;
  @Autowired TransactionTemplate tx;

  private ApiClient api;
  private WebSocketStompClient stomp;
  private final List<StompSession> opened = new ArrayList<>();

  @BeforeEach
  void setUp() {
    api = new ApiClient(mvc);
    stomp = new WebSocketStompClient(new StandardWebSocketClient());
    stomp.setMessageConverter(new JacksonJsonMessageConverter());
  }

  @AfterEach
  void tearDown() {
    opened.forEach(s -> {
      if (s.isConnected()) {
        s.disconnect();
      }
    });
    stomp.stop();
  }

  // ----------------------------------------------------------------- helpers

  private StompSession connect(ApiSession who) throws Exception {
    StompHeaders headers = new StompHeaders();
    if (who != null) {
      headers.add(HttpHeaders.AUTHORIZATION, who.bearer());
    }
    StompSession session = stomp.connectAsync("ws://localhost:" + port + "/ws", (org.springframework.web.socket.WebSocketHttpHeaders) null, headers,
        new StompSessionHandlerAdapter() {}).get(WAIT_SECONDS, TimeUnit.SECONDS);
    opened.add(session);
    return session;
  }

  @SuppressWarnings("unchecked")
  private static BlockingQueue<Map<String, Object>> listen(StompSession session, String destination) throws Exception {
    BlockingQueue<Map<String, Object>> queue = new LinkedBlockingQueue<>();
    session.subscribe(destination, new StompFrameHandler() {
      @Override
      public Type getPayloadType(StompHeaders headers) {
        return Map.class;
      }

      @Override
      public void handleFrame(StompHeaders headers, Object payload) {
        queue.add((Map<String, Object>) payload);
      }
    });
    Thread.sleep(150); // để SUBSCRIBE tới máy chủ trước khi test gửi tin
    return queue;
  }

  /** Lấy sự kiện kế tiếp có type cho trước (bỏ qua các sự kiện khác, ví dụ READ tự sinh). */
  private static Map<String, Object> next(BlockingQueue<Map<String, Object>> queue, String type) throws Exception {
    long deadline = System.currentTimeMillis() + WAIT_SECONDS * 1000;
    while (System.currentTimeMillis() < deadline) {
      Map<String, Object> event = queue.poll(200, TimeUnit.MILLISECONDS);
      if (event != null && type.equals(event.get("type"))) {
        return event;
      }
    }
    throw new AssertionError("Không nhận được sự kiện " + type);
  }

  private static void assertNothing(BlockingQueue<Map<String, Object>> queue, String type) throws Exception {
    Thread.sleep(400);
    assertThat(queue).noneMatch(e -> type.equals(e.get("type")));
  }

  private ApiSession newAdmin() throws Exception {
    String email = ApiClient.uniqueEmail("chat-admin");
    api.register(email, ApiClient.PASSWORD);
    tx.executeWithoutResult(s -> users.findByEmail(email).orElseThrow().promoteToAdmin());
    return api.login(email, ApiClient.PASSWORD); // token mới mang role ADMIN
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> messageOf(Map<String, Object> event) {
    return (Map<String, Object>) event.get("message");
  }

  private static long asLong(Object value) {
    return ((Number) value).longValue();
  }

  // ----------------------------------------------------------------- tests

  @Test
  @DisplayName("Không có / sai access token → không mở được kết nối STOMP")
  void connect_requiresValidToken() {
    assertThatThrownBy(() -> connect(null)).isNotNull();
    assertThatThrownBy(() -> connect(new ApiSession("x", "token-gia", null))).isNotNull();
  }

  @Test
  @DisplayName("Học viên nhắn → admin nhận realtime; admin trả lời → học viên nhận; hai bên thấy 'Đã xem'")
  void fullConversation() throws Exception {
    ApiSession learner = api.newLearner();
    ApiSession admin = newAdmin();
    StompSession learnerWs = connect(learner);
    StompSession adminWs = connect(admin);
    BlockingQueue<Map<String, Object>> learnerInbox = listen(learnerWs, "/user/queue/chat");
    BlockingQueue<Map<String, Object>> adminInbox = listen(adminWs, "/topic/admin/chat");

    // 1. học viên gửi
    learnerWs.send("/app/chat.send", Map.of("body", "  Cho mình hỏi gói Pro  ", "clientId", "c-1"));
    Map<String, Object> atAdmin = messageOf(next(adminInbox, "MESSAGE"));
    assertThat(atAdmin.get("body")).isEqualTo("Cho mình hỏi gói Pro");
    assertThat(atAdmin.get("fromAdmin")).isEqualTo(false);
    Map<String, Object> echo = messageOf(next(learnerInbox, "MESSAGE"));
    assertThat(echo.get("clientId")).isEqualTo("c-1"); // để client thay bong bóng "đang gửi"
    long conversationId = asLong(atAdmin.get("conversationId"));
    long firstId = asLong(atAdmin.get("id"));

    // hộp thư admin: 1 tin chưa đọc
    mvc.perform(get("/api/admin/chat/conversations").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].conversationId").value(conversationId))
        .andExpect(jsonPath("$.content[0].unread").value(1))
        .andExpect(jsonPath("$.content[0].lastMessagePreview").value("Cho mình hỏi gói Pro"));
    mvc.perform(get("/api/admin/chat/unread").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
        .andExpect(jsonPath("$.unread").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

    // 2. học viên đang soạn → admin thấy TYPING
    learnerWs.send("/app/chat.typing", Map.of());
    assertThat(next(adminInbox, "TYPING").get("conversationId")).isEqualTo((int) conversationId);

    // 3. admin đọc → học viên nhận READ (Đã xem)
    adminWs.send("/app/chat.read", Map.of("conversationId", conversationId, "lastMessageId", firstId));
    Map<String, Object> seen = next(learnerInbox, "READ");
    assertThat(seen.get("fromAdmin")).isEqualTo(true);
    assertThat(asLong(seen.get("lastReadId"))).isEqualTo(firstId);

    // 4. admin trả lời → học viên nhận, tên hiển thị là "Cassin hỗ trợ"
    adminWs.send("/app/chat.send", Map.of("conversationId", conversationId, "body", "Chào bạn!", "clientId", "a-1"));
    Map<String, Object> reply = messageOf(next(learnerInbox, "MESSAGE"));
    assertThat(reply.get("fromAdmin")).isEqualTo(true);
    assertThat(reply.get("senderName")).isEqualTo("Cassin hỗ trợ");

    // lịch sử REST của học viên: 2 tin, cũ → mới, 1 tin chưa đọc
    mvc.perform(get("/api/chat/messages").header(HttpHeaders.AUTHORIZATION, learner.bearer()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.messages.length()").value(2))
        .andExpect(jsonPath("$.messages[0].body").value("Cho mình hỏi gói Pro"))
        .andExpect(jsonPath("$.messages[1].body").value("Chào bạn!"))
        .andExpect(jsonPath("$.unread").value(1))
        // admin gửi tin thì cũng coi như đã đọc tới tin của chính mình
        .andExpect(jsonPath("$.otherLastReadId").value(asLong(reply.get("id"))));
  }

  @Test
  @DisplayName("Học viên KHÔNG nghe được kênh admin và không gửi được vào cuộc trò chuyện của người khác")
  void learnerIsolation() throws Exception {
    ApiSession alice = api.newLearner();
    ApiSession bob = api.newLearner();
    StompSession aliceWs = connect(alice);
    StompSession bobWs = connect(bob);
    BlockingQueue<Map<String, Object>> aliceInbox = listen(aliceWs, "/user/queue/chat");
    BlockingQueue<Map<String, Object>> bobInbox = listen(bobWs, "/user/queue/chat");

    aliceWs.send("/app/chat.send", Map.of("body", "tin của Alice"));
    long aliceConversation = asLong(messageOf(next(aliceInbox, "MESSAGE")).get("conversationId"));

    // Bob cố gửi kèm conversationId của Alice → bị bỏ qua, tin vào cuộc của chính Bob
    bobWs.send("/app/chat.send", Map.of("conversationId", aliceConversation, "body", "tin của Bob"));
    Map<String, Object> bobMessage = messageOf(next(bobInbox, "MESSAGE"));
    assertThat(asLong(bobMessage.get("conversationId"))).isNotEqualTo(aliceConversation);
    assertNothing(aliceInbox, "MESSAGE");

    // Bob subscribe kênh admin → máy chủ trả ERROR và đóng kết nối
    listen(bobWs, "/topic/admin/chat");
    Thread.sleep(500);
    assertThat(bobWs.isConnected()).isFalse();
  }

  @Test
  @DisplayName("Tin trống bị từ chối, lỗi chỉ gửi về đúng người gửi")
  void emptyMessage_rejected() throws Exception {
    StompSession ws = connect(api.newLearner());
    BlockingQueue<Map<String, Object>> errors = listen(ws, "/user/queue/errors");
    BlockingQueue<Map<String, Object>> inbox = listen(ws, "/user/queue/chat");
    ws.send("/app/chat.send", Map.of("body", "   "));
    Map<String, Object> error = errors.poll(WAIT_SECONDS, TimeUnit.SECONDS);
    assertThat(error).containsEntry("code", "CHAT_EMPTY");
    assertNothing(inbox, "MESSAGE");
  }

  @Test
  @DisplayName("Admin mở / đóng kết nối → học viên nhận PRESENCE online / offline")
  void adminPresence() throws Exception {
    StompSession learnerWs = connect(api.newLearner());
    BlockingQueue<Map<String, Object>> presence = listen(learnerWs, "/topic/chat/presence");

    StompSession adminWs = connect(newAdmin());
    assertThat(next(presence, "PRESENCE").get("adminOnline")).isEqualTo(true);

    adminWs.disconnect();
    assertThat(next(presence, "PRESENCE").get("adminOnline")).isEqualTo(false);
  }

  @Test
  @DisplayName("Đánh dấu đã đọc bằng id bịa (không thuộc cuộc trò chuyện) bị bỏ qua")
  void markRead_ignoresForeignIds() throws Exception {
    ApiSession learner = api.newLearner();
    StompSession ws = connect(learner);
    BlockingQueue<Map<String, Object>> inbox = listen(ws, "/user/queue/chat");
    ws.send("/app/chat.send", Map.of("body", "xin chào"));
    next(inbox, "MESSAGE");
    ws.send("/app/chat.read", Map.of("lastMessageId", Long.MAX_VALUE));
    assertNothing(inbox, "READ");
  }
}
