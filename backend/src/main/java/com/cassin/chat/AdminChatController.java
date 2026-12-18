package com.cassin.chat;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cassin.chat.dto.ChatThreadResponse;
import com.cassin.chat.dto.InboxItemResponse;
import com.cassin.common.dto.PageResponse;

import lombok.RequiredArgsConstructor;

/** [THÊM] REST hộp thư admin (/api/admin/** chỉ ADMIN, chặn ở SecurityConfig). */
@RestController
@RequestMapping("/api/admin/chat")
@RequiredArgsConstructor
public class AdminChatController {
  private final ChatService chat;

  @GetMapping("/conversations")
  public PageResponse<InboxItemResponse> inbox(@RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "30") int size) {
    return chat.inbox(page, size);
  }

  @GetMapping("/conversations/{conversationId}/messages")
  public ChatThreadResponse thread(@PathVariable Long conversationId,
      @RequestParam(required = false) Long before,
      @RequestParam(defaultValue = "" + ChatService.DEFAULT_PAGE) int limit) {
    return chat.adminThread(conversationId, before, limit);
  }

  /** Badge ở menu admin. */
  @GetMapping("/unread")
  public Map<String, Long> unread() {
    return Map.of("unread", chat.unreadForAdmins());
  }
}
