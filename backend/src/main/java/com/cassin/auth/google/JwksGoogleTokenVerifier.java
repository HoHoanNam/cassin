package com.cassin.auth.google;

import java.security.Key;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.cassin.common.BusinessException;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.LocatorAdapter;
import io.jsonwebtoken.ProtectedHeader;
import io.jsonwebtoken.security.Jwk;
import io.jsonwebtoken.security.JwkSet;
import io.jsonwebtoken.security.Jwks;
import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Kiểm tra ID token Google theo đúng hướng dẫn của Google:
 *
 *   1. Chữ ký: token ký bằng khóa RSA của Google. Khóa công khai lấy ở GOOGLE_CERTS (JWKS),
 *      chọn theo "kid" trong header token. Khóa được nhớ 1 giờ; gặp "kid" lạ (Google vừa đổi khóa) thì tải lại.
 *   2. iss = accounts.google.com (có hoặc không có https://)
 *   3. aud = Client ID của Cassin: token cấp cho website KHÁC không dùng được ở đây
 *   4. exp: chưa hết hạn (jjwt tự kiểm, cho lệch đồng hồ 60 giây)
 *
 * Dùng thư viện jjwt sẵn có (đang ký access token của Cassin), không thêm dependency.
 */
@Slf4j
@Component
class JwksGoogleTokenVerifier implements GoogleTokenVerifier {

  static final String GOOGLE_CERTS = "https://www.googleapis.com/oauth2/v3/certs";
  private static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");
  private static final Duration KEY_CACHE = Duration.ofHours(1);
  private static final Duration MIN_REFETCH = Duration.ofMinutes(1);

  private final GoogleProperties props;
  private final Clock clock;
  private final Supplier<String> jwksSource;

  private volatile Map<String, Key> keys = Map.of();
  private volatile Instant fetchedAt = Instant.EPOCH;

  @Autowired // [THÊM] có 2 constructor → chỉ rõ cái Spring dùng
  JwksGoogleTokenVerifier(GoogleProperties props, Clock clock) {
    this(props, clock, () -> RestClient.create().get().uri(GOOGLE_CERTS).retrieve().body(String.class));
  }

  /** Test truyền JWKS tự tạo, không gọi mạng. */
  JwksGoogleTokenVerifier(GoogleProperties props, Clock clock, Supplier<String> jwksSource) {
    this.props = props;
    this.clock = clock;
    this.jwksSource = jwksSource;
  }

  @Override
  public GoogleIdentity verify(String idToken) {
    if (!props.enabled()) {
      throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "GOOGLE_DISABLED",
          "Máy chủ chưa bật đăng nhập bằng Google");
    }
    if (idToken == null || idToken.isBlank()) {
      throw invalid();
    }
    try {
      Claims claims = Jwts.parser()
          .keyLocator(new LocatorAdapter<Key>() {
            @Override
            protected Key locate(ProtectedHeader header) {
              return keyFor(header.getKeyId());
            }
          })
          .requireAudience(props.clientId())
          .clockSkewSeconds(60)
          .clock(() -> Date.from(clock.instant()))
          .build()
          .parseSignedClaims(idToken)
          .getPayload();
      if (!ISSUERS.contains(claims.getIssuer())) {
        throw invalid();
      }
      String email = claims.get("email", String.class);
      if (claims.getSubject() == null || email == null) {
        throw invalid();
      }
      return new GoogleIdentity(claims.getSubject(), email,
          Boolean.TRUE.equals(claims.get("email_verified", Boolean.class)), claims.get("name", String.class));
    } catch (JwtException | IllegalArgumentException e) {
      log.debug("ID token Google không hợp lệ: {}", e.getMessage());
      throw invalid();
    }
  }

  private Key keyFor(String kid) {
    Instant now = clock.instant();
    Key key = keys.get(kid);
    boolean stale = now.isAfter(fetchedAt.plus(KEY_CACHE));
    boolean canRefetch = now.isAfter(fetchedAt.plus(MIN_REFETCH));
    if (stale || (key == null && canRefetch)) {
      refresh(now);
      key = keys.get(kid);
    }
    if (key == null) {
      throw new io.jsonwebtoken.security.InvalidKeyException("Không tìm thấy khóa Google cho kid " + kid);
    }
    return key;
  }

  private synchronized void refresh(Instant now) {
    JwkSet set = Jwks.setParser().build().parse(jwksSource.get());
    keys = set.getKeys().stream()
        .filter(jwk -> jwk.getId() != null)
        .collect(Collectors.toUnmodifiableMap(Jwk::getId, jwk -> (Key) jwk.toKey(), (a, b) -> a));
    fetchedAt = now;
  }

  private static BusinessException invalid() {
    return new BusinessException(HttpStatus.UNAUTHORIZED, "GOOGLE_TOKEN_INVALID",
        "Không xác thực được tài khoản Google. Vui lòng thử lại.");
  }
}
