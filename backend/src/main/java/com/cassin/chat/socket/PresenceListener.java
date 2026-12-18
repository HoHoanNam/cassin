package com.cassin.chat.socket;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import com.cassin.chat.AdminPresence;
import com.cassin.chat.ChatNotifier;
import com.cassin.user.Role;

import lombok.RequiredArgsConstructor;

/**
 * [THÊM] Spring bắn sự kiện mỗi khi một phiên WebSocket CONNECT xong hoặc ngắt (đóng tab, mất mạng,
 * hết heartbeat). Chỉ quan tâm phiên của admin: đội admin chuyển online ↔ offline thì báo mọi người.
 */
@Component
@RequiredArgsConstructor
public class PresenceListener {
  private final AdminPresence presence;
  private final ChatNotifier notifier;

  @EventListener
  public void onConnected(SessionConnectedEvent event) {
    if (event.getUser() instanceof StompPrincipal principal && principal.user().role() == Role.ADMIN
        && presence.connected(principal.user().id(), sessionId(event.getMessage()))) {
      notifier.presence(true);
    }
  }

  @EventListener
  public void onDisconnected(SessionDisconnectEvent event) {
    if (event.getUser() instanceof StompPrincipal principal && principal.user().role() == Role.ADMIN
        && presence.disconnected(principal.user().id(), event.getSessionId())) {
      notifier.presence(false);
    }
  }

  private static String sessionId(org.springframework.messaging.Message<?> message) {
    return StompHeaderAccessor.wrap(message).getSessionId();
  }
}
