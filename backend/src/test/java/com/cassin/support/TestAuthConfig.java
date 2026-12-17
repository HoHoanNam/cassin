package com.cassin.support;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;

import com.cassin.auth.google.GoogleIdentity;
import com.cassin.auth.google.GoogleTokenVerifier;
import com.cassin.auth.verification.VerificationCodeSender;
import com.cassin.common.BusinessException;

/**
 * [THÊM] Thay hai thứ phải đi ra Internet bằng bản giả trong IT:
 *
 *   - Gửi mã OTP: không gửi email, chỉ GHI NHỚ mã cuối cùng của mỗi email → test đọc lại bằng lastCode().
 *   - Kiểm tra ID token Google: chấp nhận token giả dạng "google:<sub>:<email>" (thêm ":unverified" để giả
 *     email chưa được Google xác minh). Token thật được JwksGoogleTokenVerifierTest kiểm riêng.
 *
 * Map tĩnh: ApiClient (không phải bean) cũng đọc được mã. Email trong IT luôn ngẫu nhiên nên không giẫm nhau.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestAuthConfig {

  private static final Map<String, String> LAST_CODES = new ConcurrentHashMap<>();

  public static String lastCode(String email) {
    return LAST_CODES.get(email.strip().toLowerCase());
  }

  @Bean
  @Primary
  VerificationCodeSender capturingCodeSender() {
    return (email, displayName, code) -> LAST_CODES.put(email, code);
  }

  @Bean
  @Primary
  GoogleTokenVerifier fakeGoogleTokenVerifier() {
    return token -> {
      String[] parts = token == null ? new String[0] : token.split(":");
      if (parts.length < 3 || !parts[0].equals("google")) {
        throw new BusinessException(HttpStatus.UNAUTHORIZED, "GOOGLE_TOKEN_INVALID", "Token giả không hợp lệ");
      }
      boolean verified = !(parts.length > 3 && parts[3].equals("unverified"));
      return new GoogleIdentity(parts[1], parts[2], verified, "Google " + parts[1]);
    };
  }
}
