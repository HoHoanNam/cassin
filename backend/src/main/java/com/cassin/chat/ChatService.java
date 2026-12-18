package com.cassin.chat;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cassin.auth.AuthUser;
import com.cassin.chat.dto.ChatMessageResponse;
import com.cassin.chat.dto.ChatThreadResponse;
import com.cassin.chat.dto.ConversationRow;
import com.cassin.chat.dto.InboxItemResponse;
import com.cassin.common.BusinessException;
import com.cassin.common.dto.PageResponse;
import com.cassin.user.Role;
import com.cassin.user.User;
import com.cassin.user.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * [THÊM] Nghiệp vụ chat tư vấn. KHÔNG gửi gì qua WebSocket: chỉ đọc/ghi DB rồi trả kết quả.
 * Việc đẩy sự kiện cho các bên là của ChatNotifier, gọi SAU khi transaction ở đây đã commit,
 * nên client nhận sự kiện xong gọi REST tải lại vẫn thấy dữ liệu mới.
 *
 *   STOMP /app/chat.send ─▶ ChatSocketController ─▶ ChatService.sendAs...() ─▶ commit
 *                                     └──────────▶ ChatNotifier.message(...) ─▶ học viên + mọi admin
 */
@Service
@RequiredArgsConstructor
public class ChatService {
  public static final int DEFAULT_PAGE = 30;
  public static final int MAX_PAGE = 100;
  private static final int PREVIEW_LENGTH = 120;

  private final ChatConversationRepository conversations;
  private final ChatMessageRepository messages;
  private final UserRepository users;
  private final AdminPresence presence;
  private final Clock clock;

  /** Kết quả gửi tin: tin đã lưu + học viên chủ cuộc trò chuyện (để biết đẩy cho ai). */
  public record Sent(ChatMessageResponse message, Long ownerUserId) {}

  /** Kết quả đánh dấu đã đọc, chỉ có khi thật sự tiến lên. */
  public record Read(Long conversationId, Long ownerUserId, long lastReadId) {}

  // ------------------------------------------------------------------ học viên

  @Transactional(readOnly = true)
  public ChatThreadResponse myThread(Long userId, Long beforeId, int limit) {
    return conversations.findByUserId(userId)
        .map(c -> thread(c, false, beforeId, limit))
        .orElseGet(() -> new ChatThreadResponse(null, List.of(), false, 0, 0, 0, presence.isAdminOnline()));
  }

  @Transactional
  public Sent sendAsUser(AuthUser author, String body, String clientId) {
    String text = cleanBody(body);
    conversations.insertIfAbsent(author.id(), clock.instant());
    ChatConversation conversation = conversations.findByUserId(author.id()).orElseThrow();
    return save(conversation, author, false, text, clientId);
  }

  @Transactional
  public Optional<Read> markReadAsUser(Long userId, Long lastMessageId) {
    return conversations.findByUserId(userId).flatMap(c -> markRead(c, false, lastMessageId));
  }

  @Transactional(readOnly = true)
  public Optional<Long> conversationIdOf(Long userId) {
    return conversations.findByUserId(userId).map(ChatConversation::getId);
  }

  // ------------------------------------------------------------------ admin

  @Transactional(readOnly = true)
  public PageResponse<InboxItemResponse> inbox(int page, int size) {
    PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE));
    List<ConversationRow> rows = conversations.findInbox(pageable);
    Map<Long, ChatMessage> last = rows.isEmpty() ? Map.of()
        : messages.findLastMessages(rows.stream().map(ConversationRow::conversationId).toList()).stream()
            .collect(Collectors.toMap(m -> m.getConversation().getId(), Function.identity()));
    List<InboxItemResponse> items = rows.stream().map(row -> {
      ChatMessage lastMessage = last.get(row.conversationId());
      return new InboxItemResponse(row.conversationId(), row.userId(), row.displayName(), row.email(),
          row.avatarUrl(), row.lastMessageAt(), lastMessage == null ? "" : preview(lastMessage.getBody()),
          lastMessage != null && lastMessage.isFromAdmin(), row.unread(), row.userLastReadId());
    }).toList();
    return PageResponse.from(new PageImpl<>(items, pageable, conversations.countActive()));
  }

  @Transactional(readOnly = true)
  public ChatThreadResponse adminThread(Long conversationId, Long beforeId, int limit) {
    return thread(find(conversationId), true, beforeId, limit);
  }

  @Transactional(readOnly = true)
  public long unreadForAdmins() {
    return messages.countUnreadForAdmins();
  }

  @Transactional
  public Sent sendAsAdmin(AuthUser author, Long conversationId, String body, String clientId) {
    requireAdmin(author);
    if (conversationId == null) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "CHAT_CONVERSATION_REQUIRED", "Chưa chọn cuộc trò chuyện");
    }
    String text = cleanBody(body);
    return save(find(conversationId), author, true, text, clientId);
  }

  @Transactional
  public Optional<Read> markReadAsAdmin(AuthUser admin, Long conversationId, Long lastMessageId) {
    requireAdmin(admin);
    return markRead(find(conversationId), true, lastMessageId);
  }

  @Transactional(readOnly = true)
  public Long ownerOf(Long conversationId) {
    return conversations.findUserIdById(conversationId).orElseThrow(ChatService::notFound);
  }

  // ------------------------------------------------------------------ chung

  private Sent save(ChatConversation conversation, AuthUser author, boolean fromAdmin, String text,
      String clientId) {
    User sender = users.getReferenceById(author.id());
    ChatMessage message = messages.save(ChatMessage.of(conversation, sender, fromAdmin, text, clock.instant()));
    conversation.onMessage(message);
    // getReferenceById không truy vấn DB; tên người gửi lấy riêng (1 câu theo khóa chính) để trả cho client.
    String senderName = fromAdmin ? ChatMessageResponse.SUPPORT_NAME
        : users.findById(author.id()).map(User::getDisplayName).orElse("");
    ChatMessageResponse response = new ChatMessageResponse(message.getId(), conversation.getId(), fromAdmin,
        senderName, text, message.getCreatedAt(), trimClientId(clientId));
    return new Sent(response, conversation.getUser().getId());
  }

  private ChatThreadResponse thread(ChatConversation conversation, boolean viewerIsAdmin, Long beforeId, int limit) {
    int size = Math.clamp(limit, 1, MAX_PAGE);
    long before = beforeId == null || beforeId <= 0 ? Long.MAX_VALUE : beforeId;
    // Lấy dư 1 tin để biết còn trang trước không mà không cần thêm câu COUNT.
    List<ChatMessage> newestFirst = messages.findByConversationIdAndIdLessThanOrderByIdDesc(
        conversation.getId(), before, Limit.of(size + 1));
    boolean hasMore = newestFirst.size() > size;
    List<ChatMessageResponse> page = new ArrayList<>(newestFirst.subList(0, Math.min(size, newestFirst.size()))
        .stream().map(m -> responseOf(m)).toList());
    Collections.reverse(page);
    long unread = messages.countFrom(conversation.getId(), !viewerIsAdmin, conversation.lastReadIdOf(viewerIsAdmin));
    return new ChatThreadResponse(conversation.getId(), page, hasMore, unread,
        conversation.lastReadIdOf(viewerIsAdmin), conversation.lastReadIdOf(!viewerIsAdmin),
        presence.isAdminOnline());
  }

  private ChatMessageResponse responseOf(ChatMessage message) {
    // Phía học viên luôn thấy "Cassin hỗ trợ" thay vì tên admin cụ thể.
    if (message.isFromAdmin()) {
      return new ChatMessageResponse(message.getId(), message.getConversation().getId(), true,
          ChatMessageResponse.SUPPORT_NAME, message.getBody(), message.getCreatedAt(), null);
    }
    return ChatMessageResponse.of(message, null);
  }

  private Optional<Read> markRead(ChatConversation conversation, boolean byAdmin, Long lastMessageId) {
    // Chỉ nhận id của một tin THẬT trong cuộc này: client gửi số bịa (rất lớn) sẽ làm mọi tin sau này
    // bị coi như đã đọc.
    if (lastMessageId == null || !messages.existsByIdAndConversationId(lastMessageId, conversation.getId())) {
      return Optional.empty();
    }
    if (!conversation.markRead(byAdmin, lastMessageId)) {
      return Optional.empty();
    }
    return Optional.of(new Read(conversation.getId(), conversation.getUser().getId(), lastMessageId));
  }

  private ChatConversation find(Long conversationId) {
    return conversations.findById(conversationId).orElseThrow(ChatService::notFound);
  }

  private static BusinessException notFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "CHAT_NOT_FOUND", "Không tìm thấy cuộc trò chuyện");
  }

  private static void requireAdmin(AuthUser user) {
    if (user.role() != Role.ADMIN) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác này");
    }
  }

  static String cleanBody(String body) {
    String text = body == null ? "" : body.strip();
    if (text.isEmpty()) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "CHAT_EMPTY", "Tin nhắn đang trống");
    }
    if (text.length() > ChatMessage.MAX_LENGTH) {
      throw new BusinessException(HttpStatus.BAD_REQUEST, "CHAT_TOO_LONG",
          "Tin nhắn dài quá " + ChatMessage.MAX_LENGTH + " ký tự");
    }
    return text;
  }

  private static String preview(String body) {
    String oneLine = body.replaceAll("\\s+", " ");
    return oneLine.length() <= PREVIEW_LENGTH ? oneLine : oneLine.substring(0, PREVIEW_LENGTH - 1) + "…";
  }

  private static String trimClientId(String clientId) {
    return clientId == null || clientId.length() > 64 ? null : clientId;
  }
}
