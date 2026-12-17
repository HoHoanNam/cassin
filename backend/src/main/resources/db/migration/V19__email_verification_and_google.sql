-- [THÊM] Xác minh email bằng mã OTP lúc đăng ký + đăng nhập bằng Google.
--
-- users.email_verified : true khi chủ email đã chứng minh hộp thư là của mình (nhập đúng mã OTP,
--                        hoặc Google xác nhận email). Tài khoản chưa xác minh không đăng nhập được.
-- users.google_sub     : mã định danh tài khoản Google (claim "sub"), không đổi kể cả khi người dùng đổi email Google.
-- users.password_hash  : bỏ NOT NULL. Tài khoản tạo bằng Google không có mật khẩu.

-- Tài khoản có sẵn được coi là đã xác minh (DEFAULT TRUE điền cho mọi dòng cũ), rồi đổi mặc định sang FALSE:
-- tài khoản đăng ký từ nay phải nhập mã.
ALTER TABLE users
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN google_sub     VARCHAR(255);

ALTER TABLE users ALTER COLUMN email_verified SET DEFAULT FALSE;
ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;

-- Một tài khoản Google chỉ gắn với một người dùng Cassin (NULL không tính trùng nhau).
CREATE UNIQUE INDEX uq_users_google_sub ON users (google_sub);

-- Job dọn tài khoản chưa xác minh quá 24 giờ chỉ quét đúng các dòng này.
CREATE INDEX idx_users_unverified_created ON users (created_at) WHERE email_verified = FALSE;

-- Mã OTP đang chờ nhập. Mỗi người dùng tối đa MỘT mã (gửi lại thì ghi đè), nên user_id làm khóa chính.
--   code_hash          : bản băm BCrypt của mã 6 số, KHÔNG lưu mã gốc
--   expires_at         : hết hạn sau 10 phút
--   attempts           : số lần nhập sai của mã này (tối đa 5)
--   sent_at            : lần gửi gần nhất (chặn bấm "Gửi lại" liên tục)
--   window_started_at  : đầu khung giờ đếm số lần gửi
--   sends_in_window    : số lần gửi trong khung giờ đó (chặn spam hộp thư người khác)
CREATE TABLE email_verification_codes (
    user_id           BIGINT       PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    code_hash         VARCHAR(100) NOT NULL,
    expires_at        TIMESTAMPTZ  NOT NULL,
    attempts          INT          NOT NULL DEFAULT 0,
    sent_at           TIMESTAMPTZ  NOT NULL,
    window_started_at TIMESTAMPTZ  NOT NULL,
    sends_in_window   INT          NOT NULL DEFAULT 1
);
