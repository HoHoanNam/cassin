package com.cassin.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.cassin.common.BusinessException;

/** [THÊM] Luật thuần của chat, không cần Spring / DB. */
class ChatRulesTest {

  @Test
  void markRead_onlyMovesForward_perSide() {
    ChatConversation c = ChatConversation.start(null, Instant.EPOCH);
    assertThat(c.markRead(true, 10)).isTrue();
    assertThat(c.markRead(true, 7)).isFalse();   // tab cũ gửi id nhỏ hơn: bỏ qua
    assertThat(c.markRead(true, 10)).isFalse();  // trùng: không báo "Đã xem" lần nữa
    assertThat(c.lastReadIdOf(true)).isEqualTo(10);
    assertThat(c.lastReadIdOf(false)).isZero();  // phía học viên độc lập
  }

  @Test
  void presence_onlineWhileAnyAdminSessionOpen() {
    AdminPresence presence = new AdminPresence();
    assertThat(presence.connected(1L, "a")).isTrue();      // offline → online: báo
    assertThat(presence.connected(1L, "b")).isFalse();     // tab thứ 2: không báo lại
    assertThat(presence.connected(2L, "c")).isFalse();     // admin khác: vẫn online
    assertThat(presence.disconnected(1L, "a")).isFalse();
    assertThat(presence.disconnected(1L, "b")).isFalse();  // admin 2 còn
    assertThat(presence.disconnected(2L, "c")).isTrue();   // người cuối rời: báo offline
    assertThat(presence.disconnected(2L, "c")).isFalse();  // sự kiện ngắt bắn 2 lần: bỏ qua
    assertThat(presence.isAdminOnline()).isFalse();
  }

  @Test
  void body_trimmed_emptyAndTooLongRejected() {
    assertThat(ChatService.cleanBody("  xin chào \n")).isEqualTo("xin chào");
    assertThatThrownBy(() -> ChatService.cleanBody(" \n\t ")).extracting("code").isEqualTo("CHAT_EMPTY");
    assertThatThrownBy(() -> ChatService.cleanBody(null)).isInstanceOf(BusinessException.class);
    assertThat(ChatService.cleanBody("a".repeat(ChatMessage.MAX_LENGTH))).hasSize(ChatMessage.MAX_LENGTH);
    assertThatThrownBy(() -> ChatService.cleanBody("a".repeat(ChatMessage.MAX_LENGTH + 1)))
        .extracting("code").isEqualTo("CHAT_TOO_LONG");
  }
}
