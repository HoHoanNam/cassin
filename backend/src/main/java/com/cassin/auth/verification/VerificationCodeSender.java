package com.cassin.auth.verification;

/**
 * [THÊM] Gửi mã xác minh tới hộp thư người dùng.
 *
 * Hai bản cài đặt, chọn theo cấu hình (giống Cloudinary: không cấu hình thì vẫn chạy được):
 *   - BrevoVerificationCodeSender : có BREVO_API_KEY → gửi email thật qua API của Brevo
 *   - LoggingVerificationCodeSender : chưa cấu hình → in mã ra log backend (máy dev, test)
 *
 * Gửi lỗi thì chỉ ghi log, không ném lỗi: tài khoản đã tạo xong, người dùng bấm "Gửi lại mã" là được.
 */
public interface VerificationCodeSender {

  void send(String email, String displayName, String code);
}
