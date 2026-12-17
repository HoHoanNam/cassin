package com.cassin.auth.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.cassin.common.BusinessException;
import com.cassin.support.MutableClock;
import com.cassin.user.User;

/** [THÊM] Mã OTP: hết hạn, giới hạn lần sai, giới hạn gửi lại. Repository giả bằng Map. */
class EmailVerificationServiceTest {

  private final Map<Long, EmailVerificationCode> store = new HashMap<>();
  private final List<String> sent = new ArrayList<>();
  private final MutableClock clock = new MutableClock(ZoneOffset.UTC);
  private EmailVerificationService service;
  private User user;

  @BeforeEach
  void setUp() {
    EmailVerificationCodeRepository repo = Mockito.mock(EmailVerificationCodeRepository.class);
    Mockito.when(repo.findById(Mockito.anyLong())).thenAnswer(inv -> Optional.ofNullable(store.get(inv.<Long>getArgument(0))));
    Mockito.when(repo.save(Mockito.any())).thenAnswer(inv -> {
      EmailVerificationCode c = inv.getArgument(0);
      store.put(c.getUserId(), c);
      return c;
    });
    Mockito.doAnswer(inv -> store.remove(inv.<EmailVerificationCode>getArgument(0).getUserId())).when(repo).delete(Mockito.any());
    service = new EmailVerificationService(repo, new BCryptPasswordEncoder(4), (email, name, code) -> sent.add(code), clock);
    user = User.pendingRegistration("cho@gmail.com", "hash", "Chờ");
    ReflectionTestUtils.setField(user, "id", 7L);
  }

  private String lastCode() {
    return sent.get(sent.size() - 1);
  }

  private String wrong() {
    return lastCode().equals("000000") ? "111111" : "000000";
  }

  @Test
  void code_isSixDigits_andStoredOnlyAsHash() {
    service.issue(user);
    assertThat(lastCode()).matches("\\d{6}");
    assertThat(store.get(7L).getCodeHash()).doesNotContain(lastCode());
  }

  @Test
  void correctCode_accepted_onceOnly() {
    service.issue(user);
    String code = lastCode();
    service.check(user, code);
    assertThat(store).isEmpty();
    assertThatThrownBy(() -> service.check(user, code)).isInstanceOf(BusinessException.class);
  }

  @Test
  void expiresAfterTenMinutes() {
    service.issue(user);
    clock.advance(Duration.ofMinutes(10));
    assertThatThrownBy(() -> service.check(user, lastCode()))
        .isInstanceOf(BusinessException.class).extracting("code").isEqualTo("CODE_EXPIRED");
  }

  @Test
  void stillValidJustBeforeTenMinutes() {
    service.issue(user);
    clock.advance(Duration.ofMinutes(9).plusSeconds(59));
    service.check(user, lastCode());
    assertThat(store).isEmpty();
  }

  @Test
  void fiveWrongAttempts_lockTheCode_evenCorrectOneAfterwards() {
    service.issue(user);
    String code = lastCode();
    for (int i = 0; i < 4; i++) {
      assertThatThrownBy(() -> service.check(user, wrong())).extracting("code").isEqualTo("CODE_INVALID");
    }
    assertThatThrownBy(() -> service.check(user, wrong())).extracting("code").isEqualTo("CODE_LOCKED");
    assertThatThrownBy(() -> service.check(user, code)).extracting("code").isEqualTo("CODE_LOCKED");
  }

  @Test
  void resend_newCodeReplacesOld_afterCooldown() {
    service.issue(user);
    String first = lastCode();
    clock.advance(Duration.ofSeconds(30));
    service.resend(user);                       // chưa đủ 60 giây → bỏ qua
    assertThat(sent).hasSize(1);
    clock.advance(Duration.ofSeconds(31));
    service.resend(user);
    assertThat(sent).hasSize(2);
    String second = lastCode();
    if (!second.equals(first)) {
      assertThatThrownBy(() -> service.check(user, first)).isInstanceOf(BusinessException.class);
    }
    service.check(user, second);
  }

  @Test
  void resend_atMostFivePerHour() {
    service.issue(user);
    for (int i = 0; i < 10; i++) {
      clock.advance(Duration.ofSeconds(61));
      service.resend(user);
    }
    assertThat(sent).hasSize(5);
    clock.advance(Duration.ofHours(1));
    service.resend(user);
    assertThat(sent).hasSize(6);
  }

  @Test
  void resend_resetsAttempts() {
    service.issue(user);
    for (int i = 0; i < 5; i++) {
      try { service.check(user, wrong()); } catch (BusinessException ignored) { }
    }
    clock.advance(Duration.ofSeconds(61));
    service.resend(user);
    service.check(user, lastCode());
    assertThat(store).isEmpty();
  }

  @Test
  void startsAtNow() {
    assertThat(clock.instant()).isBefore(Instant.now().plusSeconds(5));
  }
}
