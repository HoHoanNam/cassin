package com.cassin.chat.socket;

import java.security.Principal;

import com.cassin.auth.AuthUser;

/**
 * [THÊM] Danh tính gắn vào MỘT kết nối WebSocket sau khi CONNECT hợp lệ.
 * getName() = id người dùng: Spring dùng nó để định tuyến /user/{name}/queue/... tới đúng người.
 */
public record StompPrincipal(AuthUser user) implements Principal {
  @Override
  public String getName() {
    return String.valueOf(user.id());
  }
}
