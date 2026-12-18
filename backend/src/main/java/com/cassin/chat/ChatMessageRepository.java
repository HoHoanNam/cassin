package com.cassin.chat;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** [THÊM] */
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

  /** Một trang lịch sử: các tin có id nhỏ hơn {@code beforeId}, MỚI nhất trước (service đảo lại khi trả). */
  List<ChatMessage> findByConversationIdAndIdLessThanOrderByIdDesc(Long conversationId, Long beforeId, Limit limit);

  boolean existsByIdAndConversationId(Long id, Long conversationId);

  /** Số tin phía bên kia gửi mà phía này chưa đọc. */
  @Query("""
      select count(m) from ChatMessage m
      where m.conversation.id = :conversationId and m.fromAdmin = :fromAdmin and m.id > :afterId
      """)
  long countFrom(@Param("conversationId") Long conversationId, @Param("fromAdmin") boolean fromAdmin,
      @Param("afterId") long afterId);

  /** Tổng tin học viên gửi mà admin chưa đọc, mọi cuộc trò chuyện: badge ở menu admin. */
  @Query("""
      select count(m) from ChatMessage m join m.conversation c
      where m.fromAdmin = false and m.id > c.adminLastReadId
      """)
  long countUnreadForAdmins();

  /** Tin cuối của mỗi cuộc trò chuyện trong danh sách (xem trước ở hộp thư). */
  @Query("""
      select m from ChatMessage m
      where m.id in (select max(m2.id) from ChatMessage m2
                     where m2.conversation.id in :conversationIds group by m2.conversation.id)
      """)
  List<ChatMessage> findLastMessages(@Param("conversationIds") Collection<Long> conversationIds);
}
