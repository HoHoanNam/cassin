package com.cassin.chat.dto;

import java.util.List;

/**
 * [THÊM] Một trang lịch sử chat, tin CŨ nhất trước (đúng thứ tự hiển thị từ trên xuống).
 *
 * @param conversationId     null khi học viên chưa nhắn tin nào
 * @param messages           tối đa {@code limit} tin, cũ → mới
 * @param hasMore            còn tin cũ hơn: gọi tiếp với before = id tin đầu tiên
 * @param unread             số tin phía bên kia gửi mà người xem chưa đọc
 * @param myLastReadId       người xem đã đọc tới tin id nào
 * @param otherLastReadId    phía bên kia đã đọc tới tin id nào ("Đã xem")
 * @param adminOnline        có admin nào đang mở Cassin không (chỉ có nghĩa với học viên)
 */
public record ChatThreadResponse(
    Long conversationId,
    List<ChatMessageResponse> messages,
    boolean hasMore,
    long unread,
    long myLastReadId,
    long otherLastReadId,
    boolean adminOnline) {}
