package com.cassin.user;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.cassin.auth.RefreshToken;
import com.cassin.quiz.QuizAttempt;
import com.cassin.report.ContentReport;
import com.cassin.vocab.CardProgress;
import com.cassin.vocab.Deck;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {
  // Database tự tăng ID
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true)
  private String email;

  // [SỬA] Được để trống: tài khoản tạo bằng Google không có mật khẩu (V19).
  @Column(name = "password_hash")
  private String passwordHash;

  // [THÊM] true khi chủ email đã chứng minh hộp thư là của mình (mã OTP, hoặc Google xác nhận).
  // Mặc định true: admin và tài khoản tạo trong code đã tin cậy. Đăng ký qua form dùng pendingRegistration().
  @Column(name = "email_verified", nullable = false)
  private boolean emailVerified = true;

  // [THÊM] Mã định danh tài khoản Google (claim "sub"). null = chưa liên kết Google.
  @Column(name = "google_sub", unique = true)
  private String googleSub;

  // [SỬA] Thêm length = 100 cho khớp VARCHAR(100) trong V1 (mặc định của JPA là
  // 255).
  @Column(name = "display_name", nullable = false, length = 100)
  private String displayName;

  @Column(name = "avatar_url", length = 500)
  private String avatarUrl;

  @Column(length = 500)
  private String bio;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private Role role = Role.USER;

  // Inverse side (Phía được ánh xạ): mappedBy = tên field ở phía @ManyToOne
  // (Deck.owner).
  // Chỉ để ĐỌC, khóa ngoại nằm ở bảng decks.
  // [SỬA] Bỏ cascade = ALL và orphanRemoval:
  // - Xóa user thì DB tự xóa bộ cá nhân nhờ ON DELETE CASCADE (V2), không cần
  // Hibernate làm.
  // - Comment cũ về orphanRemoval bị nhầm: orphanRemoval = "bỏ 1 deck khỏi list
  // decks thì XÓA
  // chính deck đó khỏi DB", không phải xóa thẻ bên trong. Rất dễ vô tình xóa mất
  // dữ liệu.
  // [SỬA] Khởi tạo list rỗng, tránh NullPointerException.
  // Muốn lấy bộ của user thì nên dùng DeckRepository (có phân trang).
  @OneToMany(mappedBy = "owner")
  private List<Deck> decks = new ArrayList<>();

  // Inverse side: mỗi user có N CardProgress của N card
  @OneToMany(mappedBy = "user")
  private List<CardProgress> progresses = new ArrayList<>();

  // [SỬA] @OneToOne → @OneToMany: một người làm NHIỀU lượt quiz, không phải đúng
  // một lượt.
  // Chỉ để đọc, không cascade. Lấy lịch sử làm bài thì dùng QuizAttemptRepository
  // (có phân trang).
  @OneToMany(mappedBy = "user")
  private List<QuizAttempt> quizAttempts = new ArrayList<>();

  @OneToMany(mappedBy = "reporter")
  private List<ContentReport> contentReports = new ArrayList<>();

  @OneToMany(mappedBy = "user")
  private List<RefreshToken> refreshTokens = new ArrayList<>();

  // [THÊM] Khóa tài khoản (V22). lockedAt khác null = đang bị khóa: không đăng nhập, không làm mới phiên được.
  @Column(name = "locked_at")
  private Instant lockedAt;

  @Column(name = "locked_reason", length = 300)
  private String lockedReason;

  // Admin đã khóa. LAZY: danh sách không cần, chỉ trang chi tiết đọc tới.
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "locked_by")
  private User lockedBy;

  // [THÊM] Lần mở phiên đăng nhập gần nhất (RefreshTokenService.startSession).
  @Column(name = "last_login_at")
  private Instant lastLoginAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt = Instant.now();

  public User(String email, String passwordHash, String displayName) {
    // [SỬA] Chuẩn hóa email: " An@Gmail.com " và "an@gmail.com" là một người.
    // Không chuẩn hóa thì cùng một email đăng ký được 2 lần, vì UNIQUE trong DB
    // phân biệt hoa thường.
    // Locale.ROOT: tránh lỗi đổi chữ theo ngôn ngữ máy (ví dụ máy cài tiếng Thổ Nhĩ
    // Kỳ, "I" → "ı").
    this.email = normalizeEmail(email);
    this.passwordHash = requireText(passwordHash, "Mật khẩu");
    this.displayName = requireText(displayName, "Tên hiển thị");
  }

  /** [THÊM] Đăng ký qua form: có mật khẩu, CHƯA xác minh email (phải nhập mã OTP mới đăng nhập được). */
  public static User pendingRegistration(String email, String passwordHash, String displayName) {
    User user = new User(email, passwordHash, displayName);
    user.emailVerified = false;
    return user;
  }

  /** [THÊM] Tạo bằng Google: không mật khẩu, email đã được Google xác nhận. */
  public static User fromGoogle(String email, String displayName, String googleSub) {
    User user = new User();
    user.email = normalizeEmail(email);
    user.displayName = requireText(displayName, "Tên hiển thị");
    user.googleSub = requireText(googleSub, "Google ID");
    user.emailVerified = true;
    return user;
  }

  /** [THÊM] Có mật khẩu để đăng nhập bằng email không (tài khoản chỉ dùng Google thì không). */
  public boolean hasPassword() {
    return passwordHash != null;
  }

  public void markEmailVerified() {
    this.emailVerified = true;
    this.updatedAt = Instant.now();
  }

  /**
   * [THÊM] Người đăng ký lại một email CHƯA xác minh (vd lần trước chưa nhập mã): thay mật khẩu và tên
   * bằng lần đăng ký mới. Chỉ người đọc được hộp thư mới nhập được mã, nên ai đăng ký sau cũng không chiếm được.
   */
  public void replacePendingRegistration(String passwordHash, String displayName) {
    if (emailVerified) {
      throw new IllegalStateException("Tài khoản đã xác minh, không thay thông tin đăng ký được");
    }
    this.passwordHash = requireText(passwordHash, "Mật khẩu");
    this.displayName = requireText(displayName, "Tên hiển thị");
    this.updatedAt = Instant.now();
  }

  /**
   * [THÊM] Gắn tài khoản Google vào người dùng này (Google đã xác nhận cùng email).
   *
   * Email CHƯA xác minh → mật khẩu đang có do một người chưa chứng minh được hộp thư đặt ra
   * (có thể là kẻ đăng ký trước bằng email của người khác): xóa mật khẩu đó, chủ thật dùng Google.
   * Email ĐÃ xác minh → giữ nguyên mật khẩu, người dùng đăng nhập được bằng cả hai cách.
   */
  public void linkGoogle(String googleSub) {
    this.googleSub = requireText(googleSub, "Google ID");
    if (!emailVerified) {
      this.passwordHash = null;
      this.emailVerified = true;
    }
    this.updatedAt = Instant.now();
  }

  @PreUpdate
  void onUpdate() {
    this.updatedAt = Instant.now();
  }

  private static String requireText(String value, String fieldName) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(fieldName + " không được để trống");
    }
    return value.strip();
  }

  public static String normalizeEmail(String email) {
    return requireText(email, "Email").toLowerCase(Locale.ROOT);
  }

  public void promoteToAdmin() {
    this.role = Role.ADMIN;
  }

  // ===== [THÊM] Quản lý người dùng (admin) =====

  /** Trạng thái để hiển thị / lọc: khóa được ưu tiên hơn "chưa xác minh". */
  public UserStatus status() {
    if (lockedAt != null) {
      return UserStatus.LOCKED;
    }
    return emailVerified ? UserStatus.ACTIVE : UserStatus.UNVERIFIED;
  }

  public boolean isLocked() {
    return lockedAt != null;
  }

  /** Khóa tài khoản. Khóa lại người đang bị khóa = cập nhật lý do. */
  public void lock(String reason, User admin, Instant now) {
    this.lockedReason = requireText(reason, "Lý do khóa");
    this.lockedAt = now;
    this.lockedBy = admin;
    this.updatedAt = now;
  }

  public void unlock(Instant now) {
    this.lockedAt = null;
    this.lockedReason = null;
    this.lockedBy = null;
    this.updatedAt = now;
  }

  public void changeRole(Role role) {
    if (role == null) {
      throw new IllegalArgumentException("Vai trò không được để trống");
    }
    this.role = role;
    this.updatedAt = Instant.now();
  }

  public void recordLogin(Instant now) {
    this.lastLoginAt = now;
  }

  public void updateProfile(String displayName, String bio) {
    this.displayName = requireText(displayName, "Tên hiển thị");
    this.bio = (bio == null || bio.isBlank()) ? null : bio.strip();
    this.updatedAt = Instant.now(); // gán tay, cùng lý do với Deck.update
  }

  /** [THÊM] null = xóa ảnh đại diện (giao diện quay về chữ cái đầu của tên). */
  public void changeAvatar(String avatarUrl) {
    this.avatarUrl = (avatarUrl == null || avatarUrl.isBlank()) ? null : avatarUrl.strip();
    this.updatedAt = Instant.now();
  }

  public void changePassword(String newPasswordHash) {
    this.passwordHash = requireText(newPasswordHash, "Mật khẩu");
    this.updatedAt = Instant.now();
  }
}
