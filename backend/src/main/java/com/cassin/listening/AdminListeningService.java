package com.cassin.listening;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.cassin.common.BusinessException;
import com.cassin.grammar.CefrLevel;
import com.cassin.listening.audio.AudioStorage;
import com.cassin.listening.audio.AudioStorage.StoredAudio;
import com.cassin.listening.audio.Mp3Info;
import com.cassin.listening.dto.AdminListeningResponse;
import com.cassin.listening.dto.AdminListeningSummary;
import com.cassin.listening.dto.ListeningQuestionRequest;
import com.cassin.listening.dto.ListeningRequest;
import com.cassin.user.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Soạn bài nghe (ADMIN).
 *
 * Tạo bài = kiểm tra nội dung → đọc MP3 (độ dài thật) → tải audio lên → lưu DB. Thứ tự này để:
 *   - nội dung sai thì khỏi tốn một lần upload
 *   - KHÔNG giữ transaction (và kết nối DB) trong lúc upload mất cả giây (giống AvatarService)
 *   - lưu DB lỗi (vd. trùng mã bài do 2 request cùng lúc) thì xóa file vừa tải, không để file mồ côi
 *
 * Luật:
 *   - bài đã có người nộp → không xóa (409 LISTENING_LOCKED), chỉ lưu trữ
 *   - trùng mã bài (slug)  → 409 LISTENING_SLUG_EXISTS
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminListeningService {
  private final ListeningExerciseRepository exerciseRepository;
  private final ListeningAttemptRepository attemptRepository;
  private final UserRepository userRepository;
  private final AudioStorage storage;
  private final ListeningMapper mapper;
  private final TransactionTemplate tx;
  private final Clock clock;

  public List<AdminListeningSummary> list(ListeningStatus status, CefrLevel level, ListeningKind kind) {
    return tx.execute(s -> {
      Map<Long, Long> attempts = attemptCounts();
      return exerciseRepository.findForAdmin(status, level, kind).stream()
          .map(e -> mapper.toAdminSummary(e, attempts.getOrDefault(e.getId(), 0L)))
          .toList();
    });
  }

  public AdminListeningResponse get(Long id) {
    return tx.execute(s -> {
      ListeningExercise e = find(id);
      return mapper.toAdmin(e, countOf(id));
    });
  }

  public AdminListeningResponse create(ListeningRequest request, MultipartFile audio, Long adminId) {
    Instant now = Instant.now(clock);
    ListeningExercise exercise = guard(() -> build(request, now));
    if (exercise.getSlug() != null && exerciseRepository.existsBySlug(exercise.getSlug())) {
      throw slugExists(exercise.getSlug());
    }
    byte[] bytes = read(audio);
    Mp3Info info = guard(() -> Mp3Info.parse(bytes));
    guard(() -> {
      exercise.checkAudio(info.seconds(), bytes.length);
      return exercise;
    });

    StoredAudio stored = storage.upload(exercise.getSlug() != null ? exercise.getSlug() : exercise.getTitle(), bytes);
    try {
      return tx.execute(s -> {
        exercise.attachAudio(stored.url(), stored.key(), info.seconds(), bytes.length);
        if (adminId != null) {
          exercise.assignCreator(userRepository.getReferenceById(adminId));
        }
        if (request.publish()) {
          exercise.publish(now);
        }
        return mapper.toAdmin(exerciseRepository.saveAndFlush(exercise), 0);
      });
    } catch (RuntimeException ex) {
      storage.delete(stored.key());
      if (ex instanceof org.springframework.dao.DataIntegrityViolationException && exercise.getSlug() != null) {
        throw slugExists(exercise.getSlug());
      }
      throw ex;
    }
  }

  public AdminListeningResponse publish(Long id) {
    return tx.execute(s -> {
      ListeningExercise e = find(id);
      e.publish(Instant.now(clock));
      return mapper.toAdmin(e, countOf(id));
    });
  }

  public AdminListeningResponse archive(Long id) {
    return tx.execute(s -> {
      ListeningExercise e = find(id);
      try {
        e.archive(Instant.now(clock));
      } catch (IllegalStateException ex) {
        throw new BusinessException(HttpStatus.CONFLICT, "LISTENING_DRAFT", ex.getMessage());
      }
      return mapper.toAdmin(e, countOf(id));
    });
  }

  public void delete(Long id) {
    String key = tx.execute(s -> {
      ListeningExercise e = find(id);
      if (attemptRepository.existsByExerciseId(id)) {
        throw new BusinessException(HttpStatus.CONFLICT, "LISTENING_LOCKED",
            "Bài đã có người làm, không xóa được. Hãy lưu trữ để ẩn bài.");
      }
      exerciseRepository.delete(e);
      return e.getAudioKey();
    });
    // Xóa file SAU khi DB đã commit: DB lỗi thì file vẫn còn, bài vẫn phát được
    storage.delete(key);
  }

  // ─────────────── helpers ───────────────

  private ListeningExercise build(ListeningRequest r, Instant now) {
    List<ScriptLine> script = r.script().stream().map(l -> new ScriptLine(l.speaker(), l.text())).toList();
    ListeningExercise e = ListeningExercise.draft(r.slug(), r.kind(), r.level(), r.title(), r.topic(), script, null, now);
    for (ListeningQuestionRequest q : r.questions()) {
      switch (q.type()) {
        case MCQ -> e.addMcq(q.prompt(), q.evidence(), q.explanation(), q.options() == null ? null
            : q.options().stream().map(o -> new ListeningOption(o.content(), o.correct())).toList());
        case BLANK -> e.addBlank(q.prompt(), q.evidence(), q.explanation(), q.answerKind(), q.maxWords(),
            q.acceptedAnswers());
      }
    }
    e.requireComplete();
    return e;
  }

  private static byte[] read(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "EMPTY_FILE", "Vui lòng chọn file audio MP3");
    }
    try {
      return file.getBytes();
    } catch (IOException ex) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_AUDIO", "Không đọc được file audio");
    }
  }

  private ListeningExercise find(Long id) {
    return exerciseRepository.findById(id)
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "LISTENING_NOT_FOUND", "Không tìm thấy bài nghe"));
  }

  private long countOf(Long id) {
    return attemptCounts().getOrDefault(id, 0L);
  }

  private Map<Long, Long> attemptCounts() {
    return attemptRepository.countByExercise().stream()
        .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
  }

  private static BusinessException slugExists(String slug) {
    return new BusinessException(HttpStatus.CONFLICT, "LISTENING_SLUG_EXISTS", "Mã bài \"" + slug + "\" đã tồn tại");
  }

  private static <T> T guard(java.util.function.Supplier<T> action) {
    try {
      return action.get();
    } catch (IllegalArgumentException ex) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_LISTENING", ex.getMessage());
    }
  }
}
