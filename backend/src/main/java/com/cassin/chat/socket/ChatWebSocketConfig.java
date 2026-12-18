package com.cassin.chat.socket;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

import lombok.RequiredArgsConstructor;

/**
 * [THÊM] Bật STOMP qua WebSocket cho chat.
 *
 *   ws://host/ws  (1 kết nối / tab)
 *     │
 *     ├─ SEND /app/chat.send|typing|read ─▶ StompAuthInterceptor ─▶ @MessageMapping (ChatSocketController)
 *     │
 *     └─ SUBSCRIBE /user/queue/chat, /topic/... ◀── simple broker (trong RAM) ◀── ChatNotifier
 *
 * "Simple broker" giữ danh sách subscribe ngay trong máy chủ Spring: đủ cho 1 máy chủ. Khi chạy nhiều
 * máy chủ, đổi enableSimpleBroker → enableStompBrokerRelay (RabbitMQ đã có sẵn trong dự án) để tin nhắn
 * từ máy A tới được người đang nối vào máy B.
 */
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class ChatWebSocketConfig implements WebSocketMessageBrokerConfigurer {
  private static final long HEARTBEAT_MS = 10_000;

  private final StompAuthInterceptor authInterceptor;

  /** Trang web được mở WebSocket tới máy chủ (chặn trang lạ dùng phiên của người dùng). */
  @Value("${cassin.chat.allowed-origins:http://localhost:4200}")
  private String[] allowedOrigins;

  @Override
  public void registerStompEndpoints(StompEndpointRegistry registry) {
    registry.addEndpoint("/ws").setAllowedOriginPatterns(allowedOrigins);
  }

  @Override
  public void configureMessageBroker(MessageBrokerRegistry registry) {
    ThreadPoolTaskScheduler heartbeat = new ThreadPoolTaskScheduler();
    heartbeat.setPoolSize(1);
    heartbeat.setThreadNamePrefix("ws-heartbeat-");
    heartbeat.initialize();
    registry.setApplicationDestinationPrefixes("/app");
    registry.setUserDestinationPrefix("/user");
    // Heartbeat 10 giây: phát hiện kết nối chết (mất mạng, đóng nắp laptop) để báo admin offline đúng lúc.
    registry.enableSimpleBroker("/topic", "/queue")
        .setHeartbeatValue(new long[] { HEARTBEAT_MS, HEARTBEAT_MS })
        .setTaskScheduler(heartbeat);
  }

  @Override
  public void configureClientInboundChannel(ChannelRegistration registration) {
    registration.interceptors(authInterceptor);
  }

  @Override
  public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
    // Tin tối đa 2000 ký tự (~8KB UTF-8) + header: 16KB là đủ, chặn khung khổng lồ làm tốn RAM.
    registration.setMessageSizeLimit(16 * 1024);
  }
}
