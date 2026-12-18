package com.cassin.chat.socket;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.MessageDeliveryException;

import com.cassin.auth.AuthUser;
import com.cassin.user.Role;

/** [THÊM] Danh sách trắng các kênh được subscribe. */
class StompAuthInterceptorTest {
  private final AuthUser learner = new AuthUser(1L, "a@x", Role.USER);
  private final AuthUser admin = new AuthUser(2L, "b@x", Role.ADMIN);

  @Test
  void learner_canOnlyHearOwnQueueAndPresence() {
    for (String ok : new String[] { "/user/queue/chat", "/user/queue/errors", "/topic/chat/presence" }) {
      assertThatCode(() -> StompAuthInterceptor.checkSubscription(ok, learner)).doesNotThrowAnyException();
    }
    for (String denied : new String[] { "/topic/admin/chat", "/user/2/queue/chat", "/queue/chat", "/topic/x", "" }) {
      assertThatThrownBy(() -> StompAuthInterceptor.checkSubscription(denied, learner))
          .isInstanceOf(MessageDeliveryException.class);
    }
    assertThatThrownBy(() -> StompAuthInterceptor.checkSubscription(null, learner))
        .isInstanceOf(MessageDeliveryException.class);
  }

  @Test
  void admin_canHearAdminTopic() {
    assertThatCode(() -> StompAuthInterceptor.checkSubscription("/topic/admin/chat", admin))
        .doesNotThrowAnyException();
  }
}
