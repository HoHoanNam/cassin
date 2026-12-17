package com.cassin.auth.google;

/**
 * [THÊM] Kiểm tra ID token mà nút "Đăng nhập với Google" trả về cho frontend.
 * Tách thành interface để integration test thay bằng bản giả, không cần gọi Google.
 */
public interface GoogleTokenVerifier {

  /** Token hợp lệ (đúng chữ ký Google, đúng Client ID, chưa hết hạn) → thông tin người dùng; sai → BusinessException 401. */
  GoogleIdentity verify(String idToken);
}
