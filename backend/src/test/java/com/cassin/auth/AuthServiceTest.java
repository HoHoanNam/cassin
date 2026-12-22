package com.cassin.auth;

import static com.cassin.auth.RefreshTokenServiceTest.assertError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import com.cassin.auth.dto.AuthTokens;
import com.cassin.auth.dto.LoginRequest;
import com.cassin.auth.dto.RegisterRequest;
import com.cassin.auth.dto.VerifyEmailRequest;
import com.cassin.auth.google.GoogleIdentity;
import com.cassin.auth.google.GoogleTokenVerifier;
import com.cassin.auth.verification.EmailVerificationService;
import com.cassin.common.BusinessException;
import com.cassin.user.User;
import com.cassin.user.UserRepository;

/** AuthService: đăng nhập mở phiên, refresh, đăng xuất. Mọi phụ thuộc là MOCK. */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
  @Mock UserRepository userRepository;
  @Mock PasswordEncoder passwordEncoder;
  @Mock JwtService jwtService;
  @Mock JwtProperties jwtProperties;
  @Mock RefreshTokenService refreshTokenService;
  @Mock EmailVerificationService emailVerification;   // [THÊM]
  @Mock GoogleTokenVerifier googleTokenVerifier;       // [THÊM]

  // Constructor injection theo KIỂU: không phụ thuộc thứ tự field trong AuthService.
  @InjectMocks AuthService authService;

  private final User user = AuthFixtures.user();

  @Test
  void login_ok_accessTokenInBody_refreshTokenReturnedSeparately() {
    when(userRepository.findByEmail("nam@gmail.com")).thenReturn(Optional.of(user));
    when(passwordEncoder.matches("12345678", user.getPasswordHash())).thenReturn(true);
    when(jwtService.generate(eq(user), any())).thenReturn("access-jwt");
    when(jwtProperties.accessTokenTtl()).thenReturn(Duration.ofMinutes(15));
    when(refreshTokenService.startSession(user, "Chrome-UA")).thenReturn("refresh-raw");

    AuthTokens tokens = authService.login(new LoginRequest(" Nam@Gmail.com ", "12345678"), "Chrome-UA");

    assertThat(tokens.body().accessToken()).isEqualTo("access-jwt");
    assertThat(tokens.body().tokenType()).isEqualTo("Bearer");
    assertThat(tokens.body().expiresIn()).isEqualTo(900);         // 15 phút
    assertThat(tokens.body().user().email()).isEqualTo("nam@gmail.com");
    assertThat(tokens.refreshToken()).isEqualTo("refresh-raw");   // controller đặt vào cookie, KHÔNG nằm trong body
  }

  @Test
  void login_wrongPassword_doesNotOpenSession() {
    when(userRepository.findByEmail("nam@gmail.com")).thenReturn(Optional.of(user));
    when(passwordEncoder.matches("sai-mat-khau", user.getPasswordHash())).thenReturn(false);

    assertError(() -> authService.login(new LoginRequest("nam@gmail.com", "sai-mat-khau"), "Chrome-UA"),
        HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
    verify(refreshTokenService, never()).startSession(any(), any());
  }

  @Test
  void login_unknownEmail_sameErrorAsWrongPassword() {
    when(userRepository.findByEmail("ai@gmail.com")).thenReturn(Optional.empty());

    assertError(() -> authService.login(new LoginRequest("ai@gmail.com", "12345678"), "Chrome-UA"),
        HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
    verify(refreshTokenService, never()).startSession(any(), any());
  }

  @Test
  void refresh_rotatesToken_andIssuesAccessTokenFromCurrentUserState() {
    user.promoteToAdmin();   // role trong DB đã đổi kể từ lần đăng nhập trước
    when(refreshTokenService.rotate("old-raw")).thenReturn(new RefreshTokenService.Rotation(user, "new-raw"));
    when(jwtService.generate(eq(user), any())).thenReturn("access-jwt-2");
    when(jwtProperties.accessTokenTtl()).thenReturn(Duration.ofMinutes(15));

    AuthTokens tokens = authService.refresh("old-raw");

    assertThat(tokens.body().accessToken()).isEqualTo("access-jwt-2");
    assertThat(tokens.body().user().role()).isEqualTo(com.cassin.user.Role.ADMIN);
    assertThat(tokens.refreshToken()).isEqualTo("new-raw");
  }

  @Test
  void refresh_errorFromRotate_propagates() {
    var reused = new com.cassin.common.BusinessException(HttpStatus.UNAUTHORIZED, "REFRESH_REUSED", "x");
    when(refreshTokenService.rotate("old-raw")).thenThrow(reused);

    assertError(() -> authService.refresh("old-raw"), HttpStatus.UNAUTHORIZED, "REFRESH_REUSED");
    verify(jwtService, never()).generate(any(), any());
  }

  @Test
  void refresh_mustNotOpenItsOwnTransaction() throws NoSuchMethodException {
    // Nếu refresh có @Transactional, rotate() chạy chung transaction; exception REFRESH_REUSED đi ngang qua
    // sẽ đánh dấu rollback → lệnh "thu hồi cả họ" bị hủy. Xem Javadoc RefreshTokenService.rotate.
    assertThat(AuthService.class.getMethod("refresh", String.class).isAnnotationPresent(Transactional.class)).isFalse();
    assertThat(AuthService.class.isAnnotationPresent(Transactional.class)).isFalse();
  }

  @Test
  void logout_endsSessionOfPresentedToken() {
    authService.logout("raw");

    verify(refreshTokenService).endSession("raw");
  }

  // ======================= [THÊM] Đăng ký + mã OTP =======================

  @Test
  void register_newEmail_createsUnverifiedUser_sendsCode_noSession() {
    when(userRepository.findByEmail("moi@gmail.com")).thenReturn(Optional.empty());
    when(passwordEncoder.encode("12345678")).thenReturn("hash");
    when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

    authService.register(new RegisterRequest(" Moi@Gmail.com ", "12345678", "Mới"));

    org.mockito.ArgumentCaptor<User> saved = org.mockito.ArgumentCaptor.forClass(User.class);
    verify(userRepository).save(saved.capture());
    assertThat(saved.getValue().isEmailVerified()).isFalse();
    verify(emailVerification).issue(saved.getValue());
    verify(refreshTokenService, never()).startSession(any(), any());
  }

  @Test
  void register_verifiedEmail_conflict() {
    when(userRepository.findByEmail("nam@gmail.com")).thenReturn(Optional.of(user)); // user mặc định đã xác minh
    when(passwordEncoder.encode(anyString())).thenReturn("hash");

    assertError(() -> authService.register(new RegisterRequest("nam@gmail.com", "12345678", "Nam")),
        HttpStatus.CONFLICT, "EMAIL_TAKEN");
    verify(emailVerification, never()).issue(any());
  }

  @Test
  void register_againWhileUnverified_replacesPasswordAndResendsCode() {
    User pending = User.pendingRegistration("cho@gmail.com", "old-hash", "Cũ");
    when(userRepository.findByEmail("cho@gmail.com")).thenReturn(Optional.of(pending));
    when(passwordEncoder.encode("matkhau-moi")).thenReturn("new-hash");

    authService.register(new RegisterRequest("cho@gmail.com", "matkhau-moi", "Mới"));

    assertThat(pending.getPasswordHash()).isEqualTo("new-hash");
    assertThat(pending.getDisplayName()).isEqualTo("Mới");
    verify(userRepository, never()).save(any());
    verify(emailVerification).issue(pending);
  }

  @Test
  void login_correctPasswordButUnverified_403_noSession() {
    User pending = User.pendingRegistration("cho@gmail.com", "hash", "Chờ");
    when(userRepository.findByEmail("cho@gmail.com")).thenReturn(Optional.of(pending));
    when(passwordEncoder.matches("12345678", "hash")).thenReturn(true);

    assertError(() -> authService.login(new LoginRequest("cho@gmail.com", "12345678"), "UA"),
        HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED");
    verify(refreshTokenService, never()).startSession(any(), any());
  }

  @Test
  void login_googleOnlyAccount_noPassword_sameErrorAsWrongPassword() {
    User googleOnly = User.fromGoogle("gg@gmail.com", "GG", "sub-1");
    when(userRepository.findByEmail("gg@gmail.com")).thenReturn(Optional.of(googleOnly));

    assertError(() -> authService.login(new LoginRequest("gg@gmail.com", "12345678"), "UA"),
        HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
    verify(passwordEncoder, never()).matches(any(), any());
  }

  @Test
  void verifyEmail_correctCode_marksVerified_andStartsSession() {
    User pending = User.pendingRegistration("cho@gmail.com", "hash", "Chờ");
    when(userRepository.findByEmail("cho@gmail.com")).thenReturn(Optional.of(pending));
    when(jwtService.generate(eq(pending), any())).thenReturn("access-jwt");
    when(jwtProperties.accessTokenTtl()).thenReturn(Duration.ofMinutes(15));
    when(refreshTokenService.startSession(pending, "UA")).thenReturn("refresh-raw");

    AuthTokens tokens = authService.verifyEmail(new VerifyEmailRequest("Cho@gmail.com", "123456"), "UA");

    verify(emailVerification).check(pending, "123456");
    assertThat(pending.isEmailVerified()).isTrue();
    assertThat(tokens.refreshToken()).isEqualTo("refresh-raw");
  }

  @Test
  void verifyEmail_wrongCode_staysUnverified_noSession() {
    User pending = User.pendingRegistration("cho@gmail.com", "hash", "Chờ");
    when(userRepository.findByEmail("cho@gmail.com")).thenReturn(Optional.of(pending));
    doThrow(new BusinessException(HttpStatus.BAD_REQUEST, "CODE_INVALID", "sai"))
        .when(emailVerification).check(pending, "000000");

    assertThatThrownBy(() -> authService.verifyEmail(new VerifyEmailRequest("cho@gmail.com", "000000"), "UA"))
        .isInstanceOf(BusinessException.class);
    assertThat(pending.isEmailVerified()).isFalse();
    verify(refreshTokenService, never()).startSession(any(), any());
  }

  @Test
  void verifyEmail_alreadyVerifiedAccount_sameErrorAsWrongCode() {
    when(userRepository.findByEmail("nam@gmail.com")).thenReturn(Optional.of(user));

    assertError(() -> authService.verifyEmail(new VerifyEmailRequest("nam@gmail.com", "123456"), "UA"),
        HttpStatus.BAD_REQUEST, "CODE_INVALID");
    verify(emailVerification, never()).check(any(), any());
  }

  @Test
  void resendCode_onlyForUnverifiedAccounts() {
    User pending = User.pendingRegistration("cho@gmail.com", "hash", "Chờ");
    when(userRepository.findByEmail("cho@gmail.com")).thenReturn(Optional.of(pending));
    when(userRepository.findByEmail("nam@gmail.com")).thenReturn(Optional.of(user));
    when(userRepository.findByEmail("ai@gmail.com")).thenReturn(Optional.empty());

    authService.resendCode("cho@gmail.com");
    authService.resendCode("nam@gmail.com");
    authService.resendCode("ai@gmail.com");

    verify(emailVerification).resend(pending);
    verify(emailVerification, never()).resend(user);
  }

  // ======================= [THÊM] Đăng nhập Google =======================

  private void stubTokens() {
    when(jwtService.generate(any(), any())).thenReturn("access-jwt");
    when(jwtProperties.accessTokenTtl()).thenReturn(Duration.ofMinutes(15));
    when(refreshTokenService.startSession(any(), any())).thenReturn("refresh-raw");
  }

  @Test
  void google_existingVerifiedAccount_sameEmail_linksAndKeepsPassword() {
    when(googleTokenVerifier.verify("tok")).thenReturn(new GoogleIdentity("sub-9", "Nam@gmail.com", true, "Nam G"));
    when(userRepository.findByGoogleSub("sub-9")).thenReturn(Optional.empty());
    when(userRepository.findByEmail("nam@gmail.com")).thenReturn(Optional.of(user));
    stubTokens();
    String passwordBefore = user.getPasswordHash();

    AuthTokens tokens = authService.loginWithGoogle("tok", "UA");

    assertThat(tokens.body().user().email()).isEqualTo("nam@gmail.com");  // đúng tài khoản cũ
    assertThat(user.getGoogleSub()).isEqualTo("sub-9");
    assertThat(user.getPasswordHash()).isEqualTo(passwordBefore);          // vẫn đăng nhập bằng mật khẩu được
    verify(userRepository, never()).save(any());                           // không tạo tài khoản mới
  }

  @Test
  void google_existingUnverifiedAccount_clearsStrangersPassword_andVerifies() {
    User squatter = User.pendingRegistration("nan-nhan@gmail.com", "hash-cua-ke-xau", "Kẻ xấu");
    when(googleTokenVerifier.verify("tok")).thenReturn(new GoogleIdentity("sub-1", "nan-nhan@gmail.com", true, "Chủ thật"));
    when(userRepository.findByGoogleSub("sub-1")).thenReturn(Optional.empty());
    when(userRepository.findByEmail("nan-nhan@gmail.com")).thenReturn(Optional.of(squatter));
    stubTokens();

    authService.loginWithGoogle("tok", "UA");

    assertThat(squatter.hasPassword()).isFalse();
    assertThat(squatter.isEmailVerified()).isTrue();
    verify(emailVerification).discard(squatter);
  }

  @Test
  void google_newEmail_createsVerifiedAccountWithoutPassword() {
    when(googleTokenVerifier.verify("tok")).thenReturn(new GoogleIdentity("sub-2", "moi@gmail.com", true, "Người Mới"));
    when(userRepository.findByGoogleSub("sub-2")).thenReturn(Optional.empty());
    when(userRepository.findByEmail("moi@gmail.com")).thenReturn(Optional.empty());
    when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    stubTokens();

    authService.loginWithGoogle("tok", "UA");

    org.mockito.ArgumentCaptor<User> saved = org.mockito.ArgumentCaptor.forClass(User.class);
    verify(userRepository).save(saved.capture());
    assertThat(saved.getValue().isEmailVerified()).isTrue();
    assertThat(saved.getValue().hasPassword()).isFalse();
    assertThat(saved.getValue().getDisplayName()).isEqualTo("Người Mới");
  }

  @Test
  void google_emailNotVerifiedByGoogle_rejected() {
    when(googleTokenVerifier.verify("tok")).thenReturn(new GoogleIdentity("sub-3", "x@gmail.com", false, "X"));

    assertError(() -> authService.loginWithGoogle("tok", "UA"), HttpStatus.UNAUTHORIZED, "GOOGLE_EMAIL_UNVERIFIED");
    verify(refreshTokenService, never()).startSession(any(), any());
  }
}
