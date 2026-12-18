package com.cassin.chat;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cassin.auth.AuthUser;
import com.cassin.chat.dto.ChatThreadResponse;

import lombok.RequiredArgsConstructor;

/**
 * [THÊM] REST phía học viên: chỉ để TẢI lịch sử (lúc mở khung chat, kéo lên xem tin cũ).
 * Gửi tin, đang soạn, đã đọc đi qua WebSocket (ChatSocketController).
 */
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {
  private final ChatService chat;

  /** GET /api/chat/messages?before=123&limit=30 */
  @GetMapping("/messages")
  public ChatThreadResponse myThread(@RequestParam(required = false) Long before,
      @RequestParam(defaultValue = "" + ChatService.DEFAULT_PAGE) int limit,
      @AuthenticationPrincipal AuthUser user) {
    return chat.myThread(user.id(), before, limit);
  }
}
