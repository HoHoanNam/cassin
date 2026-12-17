package com.cassin.auth.google;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * [THÊM] cassin.google.* trong application.yml.
 *
 * @param clientId OAuth Client ID (Google Cloud Console → APIs &amp; Services → Credentials), dạng
 *                 "1234-abc.apps.googleusercontent.com". Trống = tắt đăng nhập Google (nút bị ẩn).
 *                 Không phải bí mật: frontend cũng cần nó để hiện nút.
 */
@ConfigurationProperties(prefix = "cassin.google")
public record GoogleProperties(String clientId) {

  public boolean enabled() {
    return clientId != null && !clientId.isBlank();
  }
}
