package com.cassin.badge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.cassin.badge.messaging.BadgeQueueListener;
import com.cassin.badge.messaging.BadgeRabbitConfig;
import com.cassin.support.ApiClient;
import com.cassin.support.ApiSession;
import com.cassin.support.BadgeClient;
import com.cassin.support.IntegrationTest;
import com.cassin.support.RabbitContainerConfig;
import com.cassin.support.VocabClient;
import com.jayway.jsonpath.JsonPath;

/**
 * [THÊM] Huy hiệu đi qua RabbitMQ THẬT (Docker): nộp bài → sự kiện vào cassin.events → badge.queue
 * → BadgeQueueListener → cấp huy hiệu. Các IT khác vẫn chạy đường @Async (application-it.yml tắt RabbitMQ).
 *
 * Khác bản đồng bộ: listener chạy ở thread khác, nên nộp xong phải CHỜ (poll tối đa 10 giây) rồi mới kiểm.
 * Bật RabbitMQ + import container → context riêng, khởi động thêm một lần.
 */
@IntegrationTest
@Import(RabbitContainerConfig.class)
@TestPropertySource(properties = BadgeRabbitConfig.ENABLED + "=true")
class RabbitBadgeIT {
  private static final String ADMIN_EMAIL = "admin@it.local";
  private static final String ADMIN_PASSWORD = "admin-it-12345";
  private static final Duration TIMEOUT = Duration.ofSeconds(10);

  @Autowired
  MockMvc mvc;

  @Autowired
  AmqpAdmin amqpAdmin;

  @Autowired(required = false)
  BadgeQueueListener queueListener;

  @Autowired(required = false)
  BadgeEventListener asyncListener;

  ApiClient api;
  BadgeClient badges;
  ApiSession admin;

  @BeforeEach
  void setUp() throws Exception {
    api = new ApiClient(mvc);
    badges = new BadgeClient(mvc);
    admin = api.login(ADMIN_EMAIL, ADMIN_PASSWORD);
  }

  @Test
  @DisplayName("Bật RabbitMQ: dùng BadgeQueueListener, tắt đường @Async, queue + DLQ đã được tạo")
  void wiring() {
    assertThat(queueListener).isNotNull();
    assertThat(asyncListener).isNull(); // không xét huy hiệu 2 lần
    assertThat(amqpAdmin.getQueueInfo(BadgeRabbitConfig.BADGE_QUEUE)).isNotNull();
    assertThat(amqpAdmin.getQueueInfo(BadgeRabbitConfig.BADGE_DLQ)).isNotNull();
  }

  @Test
  @DisplayName("Nộp bài ngữ pháp đúng hết → qua RabbitMQ → Điểm tuyệt đối cấp I, queue trống sau khi xử lý")
  void perfectQuizThroughRabbit() throws Exception {
    ApiSession nam = api.newLearner();

    takePerfectQuiz(nam, createTopic());

    assertThat(waitForLevel(nam, "PERFECTIONIST", 1)).isEqualTo(1);
    assertThat(amqpAdmin.getQueueInfo(BadgeRabbitConfig.BADGE_QUEUE).getMessageCount()).isZero();
    assertThat(amqpAdmin.getQueueInfo(BadgeRabbitConfig.BADGE_DLQ).getMessageCount()).isZero();
  }

  /** Hỏi lại mỗi 100ms tới khi đạt cấp mong muốn hoặc hết TIMEOUT; trả cấp cuối cùng đọc được. */
  private int waitForLevel(ApiSession user, String code, int expected) throws Exception {
    long deadline = System.nanoTime() + TIMEOUT.toNanos();
    int level = badges.level(user, code);
    while (level < expected && System.nanoTime() < deadline) {
      Thread.sleep(100);
      level = badges.level(user, code);
    }
    return level;
  }

  /** Chủ đề mới có đúng 1 câu hỏi, đáp án đúng ở vị trí 1 (giống QuizBadgeIT). */
  private long createTopic() throws Exception {
    MvcResult topic = mvc.perform(post("/api/admin/topics").header(AUTHORIZATION, admin.bearer())
            .contentType(APPLICATION_JSON)
            .content("""
                {"title": "Rabbit IT %s", "level": "B1", "explanation": "Chủ đề cho test RabbitMQ"}
                """.formatted(UUID.randomUUID())))
        .andExpect(status().isCreated())
        .andReturn();
    long topicId = VocabClient.longAt(topic, "$.id");
    mvc.perform(post("/api/admin/topics/{topicId}/questions", topicId).header(AUTHORIZATION, admin.bearer())
            .contentType(APPLICATION_JSON)
            .content("""
                {"content": "She ___ here since 2020.", "explanation": "since → hiện tại hoàn thành",
                 "options": [
                   {"content": "lives", "correct": false}, {"content": "has lived", "correct": true},
                   {"content": "lived", "correct": false}, {"content": "is living", "correct": false}]}
                """))
        .andExpect(status().isCreated());
    return topicId;
  }

  private void takePerfectQuiz(ApiSession user, long topicId) throws Exception {
    MvcResult started = mvc.perform(post("/api/grammar/topics/{topicId}/quiz-attempts", topicId)
            .header(AUTHORIZATION, user.bearer()))
        .andExpect(status().isCreated())
        .andReturn();
    String body = started.getResponse().getContentAsString();
    long attemptId = ((Number) JsonPath.read(body, "$.attemptId")).longValue();
    long questionId = ((Number) JsonPath.read(body, "$.questions[0].questionId")).longValue();
    long optionId = ((Number) JsonPath.read(body, "$.questions[0].options[1].id")).longValue();

    mvc.perform(post("/api/quiz-attempts/{attemptId}/submit", attemptId)
            .header(AUTHORIZATION, user.bearer())
            .contentType(APPLICATION_JSON)
            .content("""
                {"answers": [{"questionId": %d, "optionId": %d}]}
                """.formatted(questionId, optionId)))
        .andExpect(status().isOk());
  }
}
