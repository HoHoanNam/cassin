package com.cassin.practice;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import java.util.function.Function;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cassin.common.BusinessException;
import com.cassin.practice.dto.FillBlankQuestion;
import com.cassin.practice.dto.PracticeAnswer;
import com.cassin.practice.dto.PracticeAvailability;
import com.cassin.practice.dto.PracticeResult;
import com.cassin.practice.dto.SentenceBuildQuestion;
import com.cassin.user.UserRepository;
import com.cassin.vocab.CardProgressRepository;
import com.cassin.vocab.ExampleMarkup;
import com.cassin.vocab.PracticeSource;
import com.cassin.vocab.Sense;
import com.cassin.vocab.WordService;

import lombok.RequiredArgsConstructor;

/**
 * Hai chế độ luyện dựa trên CÂU VÍ DỤ của từng nghĩa:
 *
 *   Fill in blank   : "Her English has ____ a lot."  → gõ "improved"
 *                     Cần câu có đánh dấu [từ đích] (xem ExampleMarkup).
 *   Sentence builder: ["a", "lot.", "Her", "has", "English", "improved"] → xếp lại thành câu
 *                     Cần câu dài 5–15 từ (ngắn quá thì dễ, dài quá thì nản).
 *
 * Nguyên tắc:
 *   - Câu hỏi KHÔNG chứa đáp án. Chấm Ở SERVER: đọc lại câu gốc từ DB, client không tự báo "tôi đúng" được.
 *   - Mỗi lần trả lời ghi 1 dòng review_events.
 *   - Sai → nghĩa đó đến hạn ôn ngày mai (CardProgress.dueSoon). Đúng → KHÔNG đổi hộp Leitner.
 */
@Service
@RequiredArgsConstructor
public class PracticeService {
  static final int MIN_TOKENS = 5;
  static final int MAX_TOKENS = 15;
  static final int MAX_QUESTIONS = 200; // [SỬA] 30 → 200: cho phép ôn gộp nhiều bộ

  private final WordService wordService;
  private final CardProgressRepository progressRepository;
  private final ReviewEventRepository eventRepository;
  private final UserRepository userRepository;
  private final Clock clock;
  private final ApplicationEventPublisher publisher; // [THÊM] huy hiệu

  /** GET /api/practice/fill-blank?deckIds=&notebook=&all=&count= */
  @Transactional(readOnly = true)
  public List<FillBlankQuestion> fillBlank(PracticeSource source, int count, Long userId) { // [SỬA] deckId → source
    checkCount(count); // [THÊM] chặn sớm, khỏi truy vấn
    List<FillBlankQuestion> candidates = new ArrayList<>();
    for (Sense sense : wordService.practiceSenses(source, userId)) {
      List<String> examples = sense.getExamples();
      for (int i = 0; i < examples.size(); i++) {
        Optional<ExampleMarkup> markup = ExampleMarkup.parse(examples.get(i));
        if (markup.isPresent()) {
          ExampleMarkup m = markup.get();
          candidates.add(new FillBlankQuestion(sense.getId(), i, m.blanked(), sense.getPartOfSpeech(),
              sense.getDefinition(), m.target().substring(0, 1).toLowerCase(Locale.ROOT), m.target().length()));
        }
      }
    }
    return pickOnePerSense(candidates, count, q -> q.senseId());
  }

  /** GET /api/practice/sentence-build?deckIds=&notebook=&all=&count= */
  @Transactional(readOnly = true)
  public List<SentenceBuildQuestion> sentenceBuild(PracticeSource source, int count, Long userId) { // [SỬA]
    checkCount(count); // [THÊM]
    Random random = ThreadLocalRandom.current();
    List<SentenceBuildQuestion> candidates = new ArrayList<>();
    for (Sense sense : wordService.practiceSenses(source, userId)) {
      List<String> examples = sense.getExamples();
      for (int i = 0; i < examples.size(); i++) {
        List<String> tokens = tokens(ExampleMarkup.plainOf(examples.get(i)));
        if (buildable(tokens)) {
          // [SỬA] Chưa xáo ở đây: "Tất cả" có ~4.000 câu ứng viên mà chỉ giữ tối đa 200 → xáo sau khi chọn
          candidates.add(new SentenceBuildQuestion(sense.getId(), i, sense.getWord().getTerm(),
              sense.getDefinition(), tokens));
        }
      }
    }
    return pickOnePerSense(candidates, count, q -> q.senseId()).stream()
        .map(q -> new SentenceBuildQuestion(q.senseId(), q.exampleIndex(), q.term(), q.definition(),
            shuffled(q.tokens(), random)))
        .toList();
  }

  /**
   * [THÊM] GET /api/practice/availability?deckIds=&notebook=&all=
   * Số câu TỐI ĐA mỗi chế độ cho nguồn đã chọn = số NGHĨA có ít nhất 1 câu dùng được
   * (mỗi nghĩa chỉ ra 1 câu / lượt, xem pickOnePerSense). FE dùng để vẽ thanh trượt, nút MAX và cảnh báo.
   * Đếm bằng đúng 2 điều kiện mà fillBlank / sentenceBuild dùng → con số luôn khớp số câu thật.
   */
  @Transactional(readOnly = true)
  public PracticeAvailability availability(PracticeSource source, Long userId) {
    // [SỬA] Một vòng, mỗi câu ví dụ chỉ parse MỘT lần (plainOf bên trong lại gọi parse lần nữa)
    int fillBlank = 0;
    int sentenceBuild = 0;
    for (Sense sense : wordService.practiceSenses(source, userId)) {
      boolean canFill = false;
      boolean canBuild = false;
      for (String example : sense.getExamples()) {
        Optional<ExampleMarkup> markup = ExampleMarkup.parse(example);
        canFill |= markup.isPresent();
        canBuild |= buildable(tokens(markup.map(ExampleMarkup::plain).orElse(example)));
      }
      fillBlank += canFill ? 1 : 0;
      sentenceBuild += canBuild ? 1 : 0;
    }
    return new PracticeAvailability(fillBlank, sentenceBuild, MAX_QUESTIONS);
  }

  /** POST /api/practice/answers */
  @Transactional
  public PracticeResult check(PracticeAnswer a, Long userId) {
    Sense sense = wordService.findReadableSense(a.senseId(), userId);
    List<String> examples = sense.getExamples();
    if (a.exampleIndex() >= examples.size()) {
      throw notPracticable();
    }
    String raw = examples.get(a.exampleIndex());

    PracticeResult result = switch (a.mode()) {
      case FILL_BLANK -> {
        ExampleMarkup markup = ExampleMarkup.parse(raw).orElseThrow(PracticeService::notPracticable);
        boolean correct = normalize(a.answer()).equals(normalize(markup.target()));
        // Gõ đúng TỪ GỐC nhưng câu cần dạng đã chia ("improve" cho chỗ cần "improved").
        String hint = !correct && normalize(a.answer()).equals(normalize(sense.getWord().getTerm()))
            ? "Đúng từ rồi, nhưng cần chia đúng dạng trong câu"
            : null;
        yield new PracticeResult(correct, markup.target(), hint);
      }
      case SENTENCE_BUILD -> {
        String plain = ExampleMarkup.plainOf(raw);
        yield new PracticeResult(normalize(a.answer()).equals(normalize(plain)), plain, null);
      }
      case FLASHCARD -> throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_MODE",
          "Thẻ lật chấm ở POST /api/senses/{id}/review");
    };

    eventRepository.save(ReviewEvent.of(userRepository.getReferenceById(userId), sense, a.mode(),
        result.correct(), a.durationMs(), clock.instant())); // [SỬA] giờ theo Clock
    publisher.publishEvent(new ReviewAnsweredEvent(userId, a.mode(), result.correct())); // [THÊM] huy hiệu
    if (!result.correct()) {
      // Chỉ áp dụng cho nghĩa user ĐÃ học (có tiến độ). Nghĩa chưa học thì để hàng đợi "thẻ mới" lo.
      progressRepository.findByUserIdAndSenseId(userId, sense.getId())
          .ifPresent(p -> p.dueSoon(LocalDate.now(clock)));
    }
    return result;
  }

  // ===================== helpers (static, package-private để test thẳng) =====================

  /** Tách câu thành mảnh theo khoảng trắng; dấu câu dính theo chữ ("lot."). */
  /** [THÊM] Biên dịch regex MỘT lần: String.split("\\s+") biên dịch lại mỗi lần gọi (không có đường tắt). */
  private static final Pattern WHITESPACE = Pattern.compile("\\s+");

  static List<String> tokens(String sentence) {
    String trimmed = sentence == null ? "" : sentence.strip();
    return trimmed.isEmpty() ? List.of() : List.of(WHITESPACE.split(trimmed));
  }

  /**
   * Xáo trộn, và đảm bảo KHÁC thứ tự gốc (nếu có thể): xáo ra đúng câu gốc thì câu hỏi vô nghĩa.
   * Nhận Random làm tham số (giống Clock) để test truyền new Random(seed) cố định.
   */
  static List<String> shuffled(List<String> tokens, Random random) {
    List<String> copy = new ArrayList<>(tokens);
    if (new HashSet<>(tokens).size() < 2) {
      return copy; // mọi mảnh giống nhau: không có cách xáo nào khác
    }
    do {
      Collections.shuffle(copy, random);
    } while (copy.equals(tokens));
    return copy;
  }

  /**
   * So sánh "lỏng": bỏ khoảng trắng thừa, không phân biệt hoa thường, bỏ dấu câu ở cuối,
   * đổi dấu nháy cong ’ thành '. "Can't" và "can’t" là một; "a lot." và "A lot" là một.
   */
  static String normalize(String value) {
    if (value == null) {
      return "";
    }
    return value.replace('’', '\'')
        .strip()
        .replaceAll("\\s+", " ")
        .replaceAll("[.,!?;:]+$", "")
        .toLowerCase(Locale.ROOT);
  }

  /** [THÊM] Câu dài vừa phải mới đem đi xếp (ngắn quá thì dễ, dài quá thì nản). */
  static boolean buildable(List<String> tokens) {
    return tokens.size() >= MIN_TOKENS && tokens.size() <= MAX_TOKENS;
  }

  /** [THÊM] count ngoài 1..MAX_QUESTIONS là lỗi của client (trước đây bị kẹp im lặng). */
  static void checkCount(int count) {
    if (count < 1 || count > MAX_QUESTIONS) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_COUNT",
          "Số câu phải từ 1 đến " + MAX_QUESTIONS);
    }
  }

  /**
   * Xáo danh sách, mỗi nghĩa lấy tối đa 1 câu (tránh 3 câu liền nhau cùng một từ), lấy count câu.
   * [SỬA] Không đủ câu → 400 PRACTICE_COUNT_EXCEEDS thay vì trả thiếu: FE đã biết trước số câu có sẵn
   * (availability), nên tới được đây nghĩa là client gửi sai hoặc dữ liệu vừa đổi → báo rõ để chọn lại.
   */
  static <T> List<T> pickOnePerSense(List<T> candidates, int count, Function<T, Long> senseOf) {
    List<T> pool = new ArrayList<>(candidates);
    Collections.shuffle(pool, ThreadLocalRandom.current());
    Set<Long> usedSenses = new HashSet<>();
    List<T> onePerSense = new ArrayList<>();
    for (T question : pool) {
      if (usedSenses.add(senseOf.apply(question))) {
        onePerSense.add(question);
      }
    }
    if (count > onePerSense.size()) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "PRACTICE_COUNT_EXCEEDS", onePerSense.isEmpty()
          ? "Phạm vi đã chọn chưa có câu nào để luyện"
          : "Phạm vi đã chọn chỉ có " + onePerSense.size() + " câu");
    }
    return List.copyOf(onePerSense.subList(0, count));
  }

  private static BusinessException notPracticable() {
    return new BusinessException(HttpStatus.BAD_REQUEST, "NOT_PRACTICABLE", "Câu ví dụ này không dùng để luyện được");
  }
}
