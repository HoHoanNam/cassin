package com.cassin.chat.dto;

/**
 * [THÊM] Khung STOMP gửi tới /app/chat.send.
 *
 * @param conversationId bắt buộc với admin (trả lời ai); học viên bỏ trống (luôn là cuộc của mình)
 * @param clientId       mã tạm của client, server trả lại trong tin để khớp bong bóng "đang gửi"
 */
public record SendMessageRequest(Long conversationId, String body, String clientId) {}
