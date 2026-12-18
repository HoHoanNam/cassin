package com.cassin.chat;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * [THÊM] Biết "có admin nào đang mở Cassin không" bằng cách đếm các kết nối WebSocket của admin.
 *
 *   admin A mở 2 tab  → {A: [s1, s2]}           online
 *   A đóng 1 tab      → {A: [s2]}               vẫn online
 *   A đóng tab cuối   → {}                       offline → báo cho học viên
 *
 * Lưu trong RAM của MỘT máy chủ. Chạy nhiều máy chủ thì phải chuyển sang nơi dùng chung (Redis...),
 * cùng lúc với việc đổi simple broker sang RabbitMQ (xem docs/support-chat.md).
 */
@Component
public class AdminPresence {
  private final Map<Long, Set<String>> sessionsByAdmin = new ConcurrentHashMap<>();

  /** @return true nếu đây là kết nối đầu tiên khiến đội admin chuyển từ offline sang online. */
  public synchronized boolean connected(Long adminId, String sessionId) {
    boolean wasOnline = isAdminOnline();
    sessionsByAdmin.computeIfAbsent(adminId, id -> ConcurrentHashMap.newKeySet()).add(sessionId);
    return !wasOnline;
  }

  /** @return true nếu đây là kết nối cuối cùng: đội admin chuyển sang offline. */
  public synchronized boolean disconnected(Long adminId, String sessionId) {
    Set<String> sessions = sessionsByAdmin.get(adminId);
    if (sessions == null || !sessions.remove(sessionId)) {
      return false; // đã xử lý rồi (Spring có thể bắn sự kiện ngắt kết nối 2 lần)
    }
    if (sessions.isEmpty()) {
      sessionsByAdmin.remove(adminId);
    }
    return !isAdminOnline();
  }

  public boolean isAdminOnline() {
    return !sessionsByAdmin.isEmpty();
  }
}
