package com.cassin.listening;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.cassin.auth.AuthUser;
import com.cassin.grammar.CefrLevel;
import com.cassin.listening.dto.AdminListeningResponse;
import com.cassin.listening.dto.AdminListeningSummary;
import com.cassin.listening.dto.ListeningRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** [THÊM] Soạn bài nghe. /api/admin/** đã giới hạn ROLE_ADMIN ở SecurityConfig. */
@RestController
@RequestMapping("/api/admin/listening")
@RequiredArgsConstructor
public class AdminListeningController {
  private final AdminListeningService adminListeningService;

  @GetMapping
  public List<AdminListeningSummary> list(@RequestParam(required = false) ListeningStatus status,
      @RequestParam(required = false) CefrLevel level, @RequestParam(required = false) ListeningKind kind) {
    return adminListeningService.list(status, level, kind);
  }

  @GetMapping("/{id}")
  public AdminListeningResponse get(@PathVariable Long id) {
    return adminListeningService.get(id);
  }

  /**
   * multipart/form-data, 2 phần:
   *   data  : JSON ListeningRequest (Content-Type application/json)
   *   audio : file MP3 (≤ 256 KB bài nghe nhanh, ≤ 1 MB bài theo chủ đề)
   */
  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public AdminListeningResponse create(@Valid @RequestPart("data") ListeningRequest data,
      @RequestPart("audio") MultipartFile audio, @AuthenticationPrincipal AuthUser admin) {
    return adminListeningService.create(data, audio, admin.id());
  }

  @PatchMapping("/{id}/publish")
  public AdminListeningResponse publish(@PathVariable Long id) {
    return adminListeningService.publish(id);
  }

  @PatchMapping("/{id}/archive")
  public AdminListeningResponse archive(@PathVariable Long id) {
    return adminListeningService.archive(id);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable Long id) {
    adminListeningService.delete(id);
  }
}
