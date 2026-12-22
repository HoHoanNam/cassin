package com.cassin.auth;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cassin.auth.dto.AuthTokens;
import com.cassin.auth.dto.LoginRequest;
import com.cassin.auth.dto.LoginResponse;
import com.cassin.auth.dto.RegisterRequest;
import com.cassin.auth.dto.VerifyEmailRequest;
import com.cassin.auth.google.GoogleIdentity;
import com.cassin.auth.google.GoogleTokenVerifier;
import com.cassin.auth.verification.EmailVerificationService;
import com.cassin.common.BusinessException;
import com.cassin.common.PasswordRules;
import com.cassin.user.User;
import com.cassin.user.UserRepository;
import com.cassin.user.dto.UserResponse;

import lombok.RequiredArgsConstructor;

@Service
// Lombok sinh constructor cho các field final → Spring tự inject (Constructor Injection).
@RequiredArgsConstructor
public class AuthService {
  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  // [THÊM] Hai dependency cho đăng nhập
  private final JwtService jwtService;
  private final JwtProperties jwtProperties;
  // [THÊM] Refresh token: phiên dài hạn, thu hồi được
  private final RefreshTokenService refreshTokenService;
  // [THÊM] Mã OTP xác minh email lúc đăng ký + đăng nhập bằng Google
  private final EmailVerificationService emailVerification;
  private final GoogleTokenVerifier googleTokenVerifier;

  /**
   * [SỬA] Đăng ký KHÔNG cấp token nữa: tạo tài khoản ở trạng thái chưa xác minh và gửi mã 6 số tới email.
   * Người dùng nhập đúng mã (verifyEmail) mới được đăng nhập.
   */
  @Transactional
  public UserResponse register(RegisterRequest request) {
    // Chuẩn hóa TRƯỚC khi kiểm tra trùng: "An@Gmail.com" và "an@gmail.com" là một người.
    // Dùng chung hàm với entity User để hai nơi không bao giờ chuẩn hóa khác nhau.
    String email = User.normalizeEmail(request.email());

    // [THÊM] @Size(max = 72) đếm KÝ TỰ, BCrypt giới hạn 72 BYTE: mật khẩu tiếng Việt có dấu
    // có thể qua được @Size nhưng làm encode() ném lỗi → 500. Xem giải thích trong PasswordRules.
    PasswordRules.requireBcryptLength(request.password());

    // Không bao giờ lưu mật khẩu gốc. encode() tạo chuỗi băm, mỗi lần một khác (có muối ngẫu nhiên).
    String passwordHash = passwordEncoder.encode(request.password());

    User user = userRepository.findByEmail(email)
        .map(existing -> {
          // Email đã xác minh = có chủ thật → 409. Lỗi do người dùng → BusinessException.
          if (existing.isEmailVerified()) {
            throw new BusinessException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Email này đã được đăng ký");
          }
          // [THÊM] Chưa xác minh (lần trước chưa nhập mã): cho đăng ký lại, gửi mã mới.
          existing.replacePendingRegistration(passwordHash, request.displayName());
          return existing;
        })
        .orElseGet(() -> userRepository.save(User.pendingRegistration(email, passwordHash, request.displayName())));

    emailVerification.issue(user);
    return UserResponse.from(user);
  }

  /**
   * [THÊM] Nhập mã OTP. Đúng → đánh dấu đã xác minh và đăng nhập luôn (cấp token như login).
   *
   * noRollbackFor: lần nhập sai (EmailVerificationService.check ghi attempts rồi ném lỗi) phải được LƯU,
   * nếu transaction này rollback thì giới hạn 5 lần sai không còn tác dụng.
   */
  @Transactional(noRollbackFor = BusinessException.class)
  public AuthTokens verifyEmail(VerifyEmailRequest request, String userAgent) {
    User user = userRepository.findByEmail(User.normalizeEmail(request.email()))
        .filter(u -> !u.isEmailVerified())
        .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "CODE_INVALID",
            "Mã không đúng hoặc đã hết hạn."));
    emailVerification.check(user, request.code());
    user.markEmailVerified();
    return tokensFor(user, refreshTokenService.startSession(user, userAgent));
  }

  /**
   * [THÊM] Gửi lại mã. Luôn trả về như nhau (controller trả 204) dù email không tồn tại hay đã xác minh,
   * để không ai dùng nút này dò ra email nào đã đăng ký.
   */
  @Transactional
  public void resendCode(String email) {
    userRepository.findByEmail(User.normalizeEmail(email))
        .filter(u -> !u.isEmailVerified())
        .ifPresent(emailVerification::resend);
  }

  /**
   * [THÊM] Đăng nhập bằng Google.
   *
   *   1. Kiểm tra ID token (chữ ký Google, đúng Client ID, chưa hết hạn) → sub + email
   *   2. Đã liên kết (google_sub khớp)          → đăng nhập
   *   3. Có tài khoản cùng email                → liên kết Google vào tài khoản ĐÓ (giữ nguyên dữ liệu)
   *                                                (chưa xác minh → xóa mật khẩu lạ, xem User.linkGoogle)
   *   4. Chưa có                                → tạo tài khoản mới, không mật khẩu, đã xác minh
   */
  @Transactional
  public AuthTokens loginWithGoogle(String credential, String userAgent) {
    GoogleIdentity google = googleTokenVerifier.verify(credential);
    if (!google.emailVerified()) {
      throw new BusinessException(HttpStatus.UNAUTHORIZED, "GOOGLE_EMAIL_UNVERIFIED",
          "Email của tài khoản Google này chưa được Google xác minh.");
    }
    User user = userRepository.findByGoogleSub(google.subject())
        .orElseGet(() -> userRepository.findByEmail(User.normalizeEmail(google.email()))
            .map(existing -> {
              existing.linkGoogle(google.subject());
              emailVerification.discard(existing); // mã OTP đang chờ (nếu có) không còn cần nữa
              return existing;
            })
            .orElseGet(() -> userRepository.save(
                User.fromGoogle(google.email(), displayNameOf(google), google.subject()))));
    return tokensFor(user, refreshTokenService.startSession(user, userAgent));
  }

  private static String displayNameOf(GoogleIdentity google) {
    if (google.name() != null && !google.name().isBlank()) {
      return google.name().length() > 100 ? google.name().substring(0, 100) : google.name();
    }
    return google.email().substring(0, google.email().indexOf('@'));
  }

  /**
   * Đăng nhập: kiểm tra email + mật khẩu, đúng thì cấp token.
   *
   *   1. Tìm user theo email (đã chuẩn hóa giống lúc đăng ký)
   *   2. So mật khẩu vừa nhập với password_hash trong DB
   *   3. Đúng cả hai → access token (JWT, sống access-token-ttl, trả trong body)
   *                   + refresh token (14 ngày, controller đặt vào cookie HttpOnly)
   *
   * [SỬA] readOnly = true → bỏ: đăng nhập giờ GHI một dòng refresh_tokens (mở phiên mới).
   */
  @Transactional
  public AuthTokens login(LoginRequest request, String userAgent) { // [SỬA] thêm userAgent (thiết bị)
    String email = User.normalizeEmail(request.email());

    User user = userRepository.findByEmail(email)
        // passwordEncoder.matches(mậtKhẩuGốc, chuỗiBăm): BCrypt KHÔNG giải ngược được chuỗi băm.
        // Nó lấy "muối" nằm sẵn trong chuỗi băm, băm lại mật khẩu vừa nhập, rồi so hai kết quả.
        // [SỬA] Tài khoản chỉ dùng Google không có mật khẩu → coi như sai mật khẩu (cùng một lỗi).
        .filter(u -> u.hasPassword() && passwordEncoder.matches(request.password(), u.getPasswordHash()))
        // Sai email hay sai mật khẩu đều trả CÙNG MỘT lỗi.
        // Nếu báo riêng "email không tồn tại", kẻ xấu thử lần lượt sẽ dò ra email nào đã đăng ký.
        .orElseThrow(() -> new BusinessException(
            HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng"));

    // [THÊM] Đúng mật khẩu nhưng chưa nhập mã xác minh → 403, frontend chuyển sang màn nhập mã.
    // Chỉ báo SAU khi mật khẩu đúng, nên không ai dùng lỗi này dò ra email nào đang chờ xác minh.
    if (!user.isEmailVerified()) {
      throw new BusinessException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED",
          "Email chưa được xác minh. Nhập mã đã gửi tới email của bạn.");
    }

    return tokensFor(user, refreshTokenService.startSession(user, userAgent));
  }

  /**
   * [THÊM] Đổi refresh token (trong cookie) lấy cặp token mới. Token cũ bị thu hồi (xoay vòng).
   *
   * KHÔNG có @Transactional: rotate() tự mở transaction với noRollbackFor để lệnh "thu hồi cả họ"
   * vẫn được lưu dù sau đó ném 401. Nếu ở đây cũng mở transaction, rotate() chạy chung transaction này,
   * exception đi ngang qua sẽ đánh dấu rollback → lệnh thu hồi bị hủy. (Xem RefreshTokenService.rotate.)
   *
   * Role đọc lại từ DB (rotate join fetch user): bị hạ quyền thì access token mới phản ánh ngay.
   */
  public AuthTokens refresh(String refreshToken) {
    RefreshTokenService.Rotation rotation = refreshTokenService.rotate(refreshToken);
    return tokensFor(rotation.user(), rotation.refreshToken());
  }

  /** [THÊM] Đăng xuất: thu hồi cả họ của refresh token đang cầm. [SỬA] Access token của thiết bị này hết dùng ngay. */
  public void logout(String refreshToken) {
    refreshTokenService.endSession(refreshToken);
  }

  private AuthTokens tokensFor(User user, String refreshToken) {
    LoginResponse body = new LoginResponse(
        // [SỬA] Gắn access token với thiết bị (familyId của refresh token đi kèm): thiết bị bị đăng xuất
        // thì access token cũng bị từ chối ngay, không còn dùng tiếp tới hết 15 phút.
        jwtService.generate(user, refreshTokenService.familyOf(refreshToken)),
        "Bearer",
        jwtProperties.accessTokenTtl().toSeconds(),
        UserResponse.from(user));
    return new AuthTokens(body, refreshToken);
  }
}
