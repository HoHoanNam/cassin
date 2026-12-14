package com.cassin.user;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.cassin.auth.AuthUser;
import com.cassin.auth.RefreshCookie;
import com.cassin.user.avatar.AvatarService;
import com.cassin.user.dto.ChangePasswordRequest;
import com.cassin.user.dto.UpdateProfileRequest;
import com.cassin.user.dto.UserResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * API của người đang đăng nhập. Cần token (luật anyRequest().authenticated()
 * trong SecurityConfig).
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserController {
  // [SỬA] Bỏ UserRepository: controller chỉ nói chuyện với service (xem UserService.getMe).
  private final UserService userService;
  // [THÊM] Đặt cookie refresh token mới sau khi đổi mật khẩu
  private final RefreshCookie refreshCookie;
  // [THÊM] Ảnh đại diện (Cloudinary)
  private final AvatarService avatarService;

  /**
   * GET /api/me: thông tin của chính mình.
   * Gọi được API này với token = cả luồng JWT đã chạy đúng từ đầu tới cuối.
   *
   * @AuthenticationPrincipal: Spring lấy principal mà JwtAuthenticationFilter đã
   *                           ghi vào
   *                           SecurityContext (chính là AuthUser) và truyền vào
   *                           tham số. Controller không cần tự đọc token.
   */
  @GetMapping("/me")
  public UserResponse me(@AuthenticationPrincipal AuthUser authUser) {
    // Đọc lại từ DB thay vì trả thẳng dữ liệu trong token:
    // tên hiển thị có thể đã đổi sau khi token được cấp, và tài khoản có thể đã bị
    // xóa.
    return userService.getMe(authUser.id());
  }

  @PutMapping("/me")
  public UserResponse updateProfile(
      @AuthenticationPrincipal AuthUser user,
      @Valid @RequestBody UpdateProfileRequest request) {
    return userService.updateProfile(user.id(), request);
  }

  /**
   * [SỬA] Đổi mật khẩu xong thì mọi phiên đăng nhập khác bị thu hồi (xem UserService.changePassword).
   * Thiết bị đang đổi nhận refresh token MỚI qua cookie nên không bị đăng xuất.
   * Cookie có Path=/api/auth: response của /api/me/password vẫn đặt được cookie cho path đó.
   */
  @PutMapping("/me/password")
  public ResponseEntity<Void> changePassword(
      @AuthenticationPrincipal AuthUser user,
      @Valid @RequestBody ChangePasswordRequest request,
      // [THÊM] phiên mới mở cho thiết bị đang đổi mật khẩu cũng ghi lại thiết bị
      @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
    String refreshToken = userService.changePassword(user.id(), request, userAgent);
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, refreshCookie.set(refreshToken))
        .build();
  }

  /**
   * [THÊM] POST /api/me/avatar (multipart, field "file"): đổi ảnh đại diện → UserResponse có avatarUrl mới.
   * 400 INVALID_IMAGE | 413 FILE_TOO_LARGE (quá 1MB) | 502 AVATAR_UPLOAD_FAILED | 503 AVATAR_DISABLED.
   * Dùng POST chứ không PUT: Tomcat chỉ đọc multipart chắc chắn với POST.
   */
  @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public UserResponse uploadAvatar(
      @AuthenticationPrincipal AuthUser user,
      @RequestParam("file") MultipartFile file) {
    return avatarService.upload(user.id(), file);
  }

  /** [THÊM] DELETE /api/me/avatar: bỏ ảnh đại diện, giao diện quay về chữ cái đầu của tên. */
  @DeleteMapping("/me/avatar")
  public UserResponse deleteAvatar(@AuthenticationPrincipal AuthUser user) {
    return avatarService.delete(user.id());
  }
}
