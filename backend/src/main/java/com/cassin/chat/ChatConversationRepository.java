package com.cassin.chat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cassin.chat.dto.ConversationRow;

/** [THÊM] */
public interface ChatConversationRepository extends JpaRepository<ChatConversation, Long> {

  Optional<ChatConversation> findByUserId(Long userId);

  /**
   * Tạo cuộc trò chuyện nếu chưa có. Dùng INSERT ... ON CONFLICT thay cho "tìm, không thấy thì save":
   * 2 tab cùng gửi tin đầu tiên một lúc thì cả 2 cùng "không thấy" → save thứ 2 vi phạm UNIQUE(user_id)
   * và làm hỏng cả transaction. ON CONFLICT DO NOTHING để PostgreSQL tự xử lý va chạm đó.
   */
  @Modifying
  @Query(value = "insert into chat_conversations (user_id, created_at) values (:userId, :now) "
      + "on conflict (user_id) do nothing", nativeQuery = true)
  int insertIfAbsent(@Param("userId") Long userId, @Param("now") Instant now);

  @Query("select c.user.id from ChatConversation c where c.id = :id")
  Optional<Long> findUserIdById(@Param("id") Long id);

  /**
   * Hộp thư admin: cuộc trò chuyện đã có tin, mới nhất trước, kèm số tin học viên gửi mà admin chưa đọc.
   * Một câu SQL (subquery đếm theo index conversation_id, id), không N+1.
   */
  @Query("""
      select new com.cassin.chat.dto.ConversationRow(
          c.id, u.id, u.displayName, u.email, u.avatarUrl, c.lastMessageAt, c.userLastReadId,
          (select count(m) from ChatMessage m
             where m.conversation = c and m.fromAdmin = false and m.id > c.adminLastReadId))
      from ChatConversation c join c.user u
      where c.lastMessageAt is not null
      order by c.lastMessageAt desc, c.id desc
      """)
  List<ConversationRow> findInbox(Pageable pageable);

  @Query("select count(c) from ChatConversation c where c.lastMessageAt is not null")
  long countActive();
}
