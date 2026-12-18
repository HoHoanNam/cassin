package com.cassin.listening;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.cassin.auth.AuthUser;
import com.cassin.grammar.CefrLevel;
import com.cassin.listening.dto.ListeningResult;
import com.cassin.listening.dto.ListeningSubmitRequest;
import com.cassin.listening.dto.ListeningSummary;
import com.cassin.listening.dto.ListeningView;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** [THÊM] Luyện nghe, phía học viên. */
@RestController
@RequestMapping("/api/listening")
@RequiredArgsConstructor
public class ListeningController {
  private final ListeningService listeningService;

  /** GET /api/listening?level=B1&kind=CLIP (bỏ trống = tất cả) */
  @GetMapping
  public List<ListeningSummary> list(@RequestParam(required = false) CefrLevel level,
      @RequestParam(required = false) ListeningKind kind, @AuthenticationPrincipal AuthUser user) {
    return listeningService.list(level, kind, user.id());
  }

  @GetMapping("/{id}")
  public ListeningView get(@PathVariable Long id) {
    return listeningService.get(id);
  }

  @PostMapping("/{id}/submit")
  public ListeningResult submit(@PathVariable Long id, @Valid @RequestBody ListeningSubmitRequest request,
      @AuthenticationPrincipal AuthUser user) {
    return listeningService.submit(id, request, user.id());
  }

  @GetMapping("/attempts/{attemptId}")
  public ListeningResult result(@PathVariable Long attemptId, @AuthenticationPrincipal AuthUser user) {
    return listeningService.result(attemptId, user.id());
  }
}
