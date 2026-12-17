package com.cassin.auth.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cassin.common.BusinessException;
import com.cassin.support.MutableClock;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Jwks;

/** [THÊM] Kiểm chữ ký, audience, issuer, hạn dùng của ID token Google bằng cặp khóa RSA tự sinh. */
class JwksGoogleTokenVerifierTest {

  private static final String CLIENT_ID = "123.apps.googleusercontent.com";
  private final KeyPair googleKey = Jwts.SIG.RS256.keyPair().build();
  private final KeyPair otherKey = Jwts.SIG.RS256.keyPair().build();
  private final MutableClock clock = new MutableClock(ZoneOffset.UTC);
  private final AtomicInteger fetches = new AtomicInteger();
  private JwksGoogleTokenVerifier verifier;

  private String jwks(KeyPair pair, String kid) {
    String jwk = Jwks.json(Jwks.builder().key(pair.getPublic()).id(kid).build());
    return "{\"keys\":[" + jwk + "]}";
  }

  @BeforeEach
  void setUp() {
    Supplier<String> source = () -> {
      fetches.incrementAndGet();
      return jwks(googleKey, "k1");
    };
    verifier = new JwksGoogleTokenVerifier(new GoogleProperties(CLIENT_ID), clock, source);
  }

  private io.jsonwebtoken.JwtBuilder token() {
    Instant now = clock.instant();
    return Jwts.builder()
        .header().keyId("k1").and()
        .issuer("https://accounts.google.com")
        .audience().add(CLIENT_ID).and()
        .subject("sub-42")
        .claim("email", "nam@gmail.com")
        .claim("email_verified", true)
        .claim("name", "Nam")
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(Duration.ofHours(1))))
        .signWith(googleKey.getPrivate());
  }

  private void assertRejected(String jwt) {
    assertThatThrownBy(() -> verifier.verify(jwt))
        .isInstanceOf(BusinessException.class).extracting("code").isEqualTo("GOOGLE_TOKEN_INVALID");
  }

  @Test
  void validToken_returnsIdentity() {
    GoogleIdentity id = verifier.verify(token().compact());
    assertThat(id).isEqualTo(new GoogleIdentity("sub-42", "nam@gmail.com", true, "Nam"));
  }

  @Test
  void issuerWithoutScheme_alsoAccepted() {
    assertThat(verifier.verify(token().issuer("accounts.google.com").compact()).subject()).isEqualTo("sub-42");
  }

  @Test
  void wrongAudience_rejected() {
    assertRejected(token().audience().single("app-khac.apps.googleusercontent.com").compact());
  }

  @Test
  void wrongIssuer_rejected() {
    assertRejected(token().issuer("https://evil.example").compact());
  }

  @Test
  void signedByOtherKey_rejected() {
    assertRejected(token().signWith(otherKey.getPrivate()).compact());
  }

  @Test
  void expired_rejected() {
    String jwt = token().compact();
    clock.advance(Duration.ofHours(1).plusMinutes(2));   // quá hạn + quá 60 s dung sai
    assertRejected(jwt);
  }

  @Test
  void garbage_rejected() {
    assertRejected("khong-phai-jwt");
    assertRejected("");
  }

  @Test
  void unknownKid_refetchAtMostOncePerMinute() {
    verifier.verify(token().compact());
    assertThat(fetches).hasValue(1);
    String unknown = token().header().keyId("k9").and().compact();
    assertRejected(unknown);
    assertRejected(unknown);
    assertThat(fetches).hasValue(1);                     // trong 1 phút: không tải lại liên tục
    clock.advance(Duration.ofMinutes(2));
    assertRejected(unknown);
    assertThat(fetches).hasValue(2);
  }

  @Test
  void keysCachedForAnHour() {
    verifier.verify(token().compact());
    verifier.verify(token().compact());
    assertThat(fetches).hasValue(1);
    clock.advance(Duration.ofMinutes(61));
    verifier.verify(token().compact());
    assertThat(fetches).hasValue(2);
  }

  @Test
  void disabledWithoutClientId() {
    JwksGoogleTokenVerifier off = new JwksGoogleTokenVerifier(new GoogleProperties(""), clock, () -> "{}");
    assertThatThrownBy(() -> off.verify(token().compact()))
        .isInstanceOf(BusinessException.class).extracting("code").isEqualTo("GOOGLE_DISABLED");
  }
}
