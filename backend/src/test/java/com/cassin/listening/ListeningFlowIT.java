package com.cassin.listening;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.cassin.support.ApiClient;
import com.cassin.support.ApiSession;
import com.cassin.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;

/**
 * [THÊM] Luyện nghe chạy thật: PostgreSQL + Flyway V21 + Hibernate validate + filter chain + upload multipart.
 * IT không có CLOUDINARY_URL → audio ghi ra target/it-listening-audio (LocalAudioStorage), phát qua /media/listening/**.
 */
@IntegrationTest
class ListeningFlowIT {
  private static final String ADMIN_EMAIL = "admin@it.local";
  private static final String ADMIN_PASSWORD = "admin-it-12345";

  private static final String CLIP_JSON = """
      {
        "slug": "{SLUG}", "kind": "CLIP", "level": "A2", "title": "Dentist {SLUG}",
        "script": [
          {"speaker": "Receptionist", "text": "Your appointment is on Friday at four."},
          {"speaker": "Patient", "text": "Thanks. My name is Brown, B-R-O-W-N."}
        ],
        "questions": [
          {"type": "MCQ", "prompt": "When is the appointment?", "evidence": "on Friday at four",
           "explanation": "Thứ Sáu lúc 4 giờ", "options": [
             {"content": "Thursday", "correct": false}, {"content": "Friday", "correct": true},
             {"content": "Monday", "correct": false}]}
        ],
        "publish": {PUBLISH}
      }""";

  private static final String TOPIC_JSON = """
      {
        "slug": "{SLUG}", "kind": "TOPIC", "level": "A2", "title": "Health centre {SLUG}", "topic": "Health",
        "script": [{"speaker": "Nurse", "text": "Please come on Monday. Bring 2 photos. Your doctor is Dr Lee, L-E-E. Wear a T-shirt. Do not eat."}],
        "questions": [
          {"type": "MCQ", "prompt": "Which day?", "evidence": "come on Monday", "explanation": "x", "options": [
             {"content": "Monday", "correct": true}, {"content": "Sunday", "correct": false}, {"content": "Friday", "correct": false}]},
          {"type": "BLANK", "prompt": "Bring ____ photos.", "evidence": "Bring 2 photos.", "explanation": "x",
           "answerKind": "NUMBER", "acceptedAnswers": ["2"]},
          {"type": "BLANK", "prompt": "Doctor: Dr ____", "evidence": "L-E-E", "explanation": "x",
           "answerKind": "WORDS", "maxWords": 1, "acceptedAnswers": ["Lee"]},
          {"type": "BLANK", "prompt": "Wear a ____.", "evidence": "Wear a T-shirt.", "explanation": "x",
           "answerKind": "WORDS", "maxWords": 1, "acceptedAnswers": ["T-shirt", "tshirt"]},
          {"type": "MCQ", "prompt": "Before the visit?", "evidence": "Do not eat.", "explanation": "x", "options": [
             {"content": "Eat", "correct": false}, {"content": "Drink", "correct": false}, {"content": "Don't eat", "correct": true}]}
        ],
        "publish": true
      }""";

  @Autowired
  MockMvc mvc;

  ApiClient api;
  ApiSession admin;

  @BeforeEach
  void setUp() throws Exception {
    api = new ApiClient(mvc);
    admin = api.login(ADMIN_EMAIL, ADMIN_PASSWORD);
  }

  @Test
  @DisplayName("Trọn vòng: tạo bài nháp + audio → publish → nghe (không lộ đáp án) → nộp → điểm cao nhất → khóa xóa → lưu trữ")
  void fullFlow() throws Exception {
    String slug = slug("c");
    MvcResult created = create(clip(slug, false), "clip-2s.mp3")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("DRAFT"))
        .andExpect(jsonPath("$.durationSeconds").value(2.1))
        .andExpect(jsonPath("$.audioUrl", startsWith("/media/listening/" + slug + "-")))
        .andExpect(jsonPath("$.script", hasSize(2)))
        .andReturn();
    long id = id(created, "$.id");
    String audioUrl = JsonPath.read(created.getResponse().getContentAsString(), "$.audioUrl");

    // File audio phát được, không cần đăng nhập (thẻ <audio> không gửi token)
    mvc.perform(get(audioUrl)).andExpect(status().isOk());

    ApiSession nam = api.newLearner();
    send(nam, get("/api/listening/" + id), null).andExpect(status().isNotFound()); // nháp: học viên không thấy

    send(admin, patch("/api/admin/listening/" + id + "/publish"), null)
        .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
    send(nam, get("/api/listening").param("level", "A2").param("kind", "CLIP"), null)
        .andExpect(jsonPath("$[?(@.id == " + id + ")].bestScore", contains(nullValue())))
        .andExpect(jsonPath("$[?(@.id == " + id + ")].questionCount", contains(1)));

    // Đề KHÔNG lộ đáp án, kịch bản, giải thích
    MvcResult view = send(nam, get("/api/listening/" + id), null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.audioUrl").value(audioUrl))
        .andExpect(jsonPath("$.questions[0].options", contains("Thursday", "Friday", "Monday")))
        .andExpect(content().string(not(containsString("correct"))))
        .andExpect(content().string(not(containsString("evidence"))))
        .andExpect(content().string(not(containsString("Receptionist"))))
        .andReturn();
    long questionId = id(view, "$.questions[0].id");

    // Sai trước, đúng sau → danh sách giữ điểm cao nhất, đếm 2 lần nộp
    submit(nam, id, "{\"answers\":[{\"questionId\":%d,\"choice\":0}]}".formatted(questionId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.score").value(0))
        .andExpect(jsonPath("$.questions[0].correctOption").value(1))
        .andExpect(jsonPath("$.questions[0].evidence").value("on Friday at four"))
        .andExpect(jsonPath("$.transcript[1].speaker").value("Patient"));
    MvcResult second = submit(nam, id, "{\"answers\":[{\"questionId\":%d,\"choice\":1}]}".formatted(questionId))
        .andExpect(jsonPath("$.score").value(1)).andExpect(jsonPath("$.bestScore").value(1)).andReturn();
    send(nam, get("/api/listening/attempts/" + id(second, "$.attemptId")), null)
        .andExpect(status().isOk()).andExpect(jsonPath("$.questions[0].yourChoice").value(1));
    send(api.newLearner(), get("/api/listening/attempts/" + id(second, "$.attemptId")), null)
        .andExpect(status().isNotFound()); // lượt của người khác
    send(nam, get("/api/listening").param("level", "A2"), null)
        .andExpect(jsonPath("$[?(@.id == " + id + ")].bestScore", contains(1)))
        .andExpect(jsonPath("$[?(@.id == " + id + ")].attempts", contains(2)));

    // Câu lạ / lựa chọn không có → 400
    submit(nam, id, "{\"answers\":[{\"questionId\":999999,\"choice\":0}]}").andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_ANSWER"));
    submit(nam, id, "{\"answers\":[{\"questionId\":%d,\"choice\":5}]}".formatted(questionId))
        .andExpect(status().isBadRequest());

    // Đã có người làm → không xóa; lưu trữ → biến khỏi danh sách
    send(admin, delete("/api/admin/listening/" + id), null)
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LISTENING_LOCKED"));
    send(admin, get("/api/admin/listening").param("level", "A2"), null)
        .andExpect(jsonPath("$[?(@.id == " + id + ")].attempts", contains(2)));
    send(admin, patch("/api/admin/listening/" + id + "/archive"), null).andExpect(jsonPath("$.status").value("ARCHIVED"));
    send(nam, get("/api/listening/" + id), null).andExpect(status().isNotFound());
  }

  @Test
  @DisplayName("Bài theo chủ đề: 5 câu MCQ + BLANK, chấm theo luật IELTS; bài tiếp theo")
  void topicSet() throws Exception {
    String first = slug("t");
    long id = id(create(TOPIC_JSON.replace("{SLUG}", first), "topic-65s.mp3")
        .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PUBLISHED")).andReturn(), "$.id");
    ApiSession nam = api.newLearner();
    MvcResult view = send(nam, get("/api/listening/" + id), null)
        .andExpect(jsonPath("$.questions", hasSize(5)))
        .andExpect(jsonPath("$.questions[1].instruction").value("A NUMBER"))
        .andReturn();
    long[] q = new long[5];
    for (int i = 0; i < 5; i++) {
      q[i] = id(view, "$.questions[" + i + "].id");
    }
    submit(nam, id, """
        {"answers": [
          {"questionId": %d, "choice": 0}, {"questionId": %d, "text": "2"},
          {"questionId": %d, "text": "Dr Lee"}, {"questionId": %d, "text": " t-shirt. "}]}
        """.formatted(q[0], q[1], q[2], q[3]))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.score").value(3))
        .andExpect(jsonPath("$.total").value(5))
        .andExpect(jsonPath("$.questions[2].rejectedReason").value("OVER_WORD_LIMIT"))
        .andExpect(jsonPath("$.questions[4].yourChoice").value(nullValue()));
  }

  @Test
  @DisplayName("Kiểm tra đầu vào: audio quá dài, không phải MP3, bằng chứng không có trong kịch bản, trùng mã bài, không phải admin")
  void validation() throws Exception {
    create(clip(slug("c"), true), "long-40s.mp3")
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_LISTENING"))
        .andExpect(jsonPath("$.message", containsString("30 giây")));
    // Bài theo chủ đề với audio 2 giây → sai độ dài
    create(TOPIC_JSON.replace("{SLUG}", slug("t")), "clip-2s.mp3")
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("60–120")));
    mvc.perform(multipart("/api/admin/listening")
        .file(new MockMultipartFile("data", "", APPLICATION_JSON.toString(), clip(slug("c"), true).getBytes()))
        .file(new MockMultipartFile("audio", "a.mp3", "audio/mpeg", "not really audio".getBytes()))
        .header(AUTHORIZATION, admin.bearer()))
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("File audio phải là MP3"));
    create(clip(slug("c"), true).replace("\"evidence\": \"on Friday at four\"", "\"evidence\": \"on Sunday\""),
        "clip-2s.mp3")
        .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("NGUYÊN VĂN")));

    String slug = slug("c");
    create(clip(slug, true), "clip-2s.mp3").andExpect(status().isCreated());
    create(clip(slug, true), "clip-2s.mp3")
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("LISTENING_SLUG_EXISTS"));

    ApiSession nam = api.newLearner();
    mvc.perform(multipart("/api/admin/listening")
        .file(new MockMultipartFile("data", "", APPLICATION_JSON.toString(), clip(slug("c"), true).getBytes()))
        .file(new MockMultipartFile("audio", "a.mp3", "audio/mpeg", Mp3InfoTest.fixture("clip-2s.mp3")))
        .header(AUTHORIZATION, nam.bearer()))
        .andExpect(status().isForbidden());
  }

  @Test
  @DisplayName("Xóa bài chưa ai làm: xóa luôn file audio")
  void deleteUnused() throws Exception {
    MvcResult created = create(clip(slug("c"), false), "clip-2s.mp3").andReturn();
    String audioUrl = JsonPath.read(created.getResponse().getContentAsString(), "$.audioUrl");
    send(admin, delete("/api/admin/listening/" + id(created, "$.id")), null).andExpect(status().isNoContent());
    mvc.perform(get(audioUrl)).andExpect(status().isNotFound());
  }

  // ─────────────── helpers ───────────────

  private static String slug(String kind) {
    return "it-" + kind + "-" + UUID.randomUUID().toString().substring(0, 8);
  }

  private static String clip(String slug, boolean publish) {
    return CLIP_JSON.replace("{SLUG}", slug).replace("{PUBLISH}", String.valueOf(publish));
  }

  private ResultActions create(String json, String fixture) throws Exception {
    return mvc.perform(multipart("/api/admin/listening")
        .file(new MockMultipartFile("data", "", APPLICATION_JSON.toString(), json.getBytes()))
        .file(new MockMultipartFile("audio", fixture, "audio/mpeg", Mp3InfoTest.fixture(fixture)))
        .header(AUTHORIZATION, admin.bearer()));
  }

  private ResultActions submit(ApiSession who, long id, String json) throws Exception {
    return send(who, post("/api/listening/" + id + "/submit"), json);
  }

  private ResultActions send(ApiSession who, MockHttpServletRequestBuilder request, String json) throws Exception {
    request.header(AUTHORIZATION, who.bearer());
    if (json != null) {
      request.contentType(APPLICATION_JSON).content(json);
    }
    return mvc.perform(request);
  }

  private static long id(MvcResult result, String path) throws Exception {
    return ((Number) JsonPath.read(result.getResponse().getContentAsString(), path)).longValue();
  }
}
