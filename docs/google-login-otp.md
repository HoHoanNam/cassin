# Đăng nhập Google + mã xác minh email (OTP)

## Luồng

```
Đăng ký email + mật khẩu
  └─▶ tài khoản "chờ xác minh" ─▶ email mã 6 số (10 phút, sai tối đa 5 lần)
        └─▶ /verify-email nhập mã ─▶ kích hoạt + đăng nhập luôn
        (chưa nhập mã mà đăng nhập ─▶ 403 EMAIL_NOT_VERIFIED ─▶ FE gửi lại mã, chuyển sang /verify-email)
        (quá 24 giờ chưa xác minh ─▶ job mỗi giờ xóa tài khoản)

Tiếp tục với Google
  └─▶ ID token ─▶ POST /api/auth/google ─▶ backend kiểm chữ ký bằng khóa công khai của Google
        ├─ đã liên kết google_sub      ─▶ đăng nhập tài khoản đó
        ├─ trùng email tài khoản cũ    ─▶ LIÊN KẾT: giữ nguyên user_id, dữ liệu, mật khẩu cũ vẫn dùng được
        │   (nếu tài khoản cũ CHƯA xác minh: xóa mật khẩu do người khác đặt trước, đánh dấu đã xác minh)
        └─ email mới                   ─▶ tạo tài khoản không mật khẩu
```

Tài khoản có từ trước migration V19 được đánh dấu **đã xác minh**, không phải nhập mã.

## Cấu hình (`backend/.env`, không commit)

| Biến | Bắt buộc | Ý nghĩa |
| --- | --- | --- |
| `GOOGLE_CLIENT_ID` | để bật Google | Client ID loại *Web application*. Để trống: nút Google tự ẩn. |
| `BREVO_API_KEY` | để gửi email thật | API key Brevo (gửi qua HTTPS, không cần mở cổng SMTP). Để trống: mã chỉ in ra log backend (`WARN ... Mã xác minh`). |
| `MAIL_SENDER_EMAIL` | khi có Brevo | Địa chỉ người gửi đã xác minh trong Brevo. |
| `MAIL_SENDER_NAME` | không | Mặc định `Cassin`. |

### Tạo Google Client ID

1. https://console.cloud.google.com → tạo project → **APIs & Services → OAuth consent screen**: chọn *External*, điền tên app, email hỗ trợ. Scope chỉ cần `email`, `profile`, `openid`.
2. **Credentials → Create credentials → OAuth client ID → Web application**.
3. **Authorized JavaScript origins**: `http://localhost:4200` và domain demo (ví dụ `https://cassin.example.com`). Không cần *redirect URI* (dùng popup).
4. Copy Client ID (`...apps.googleusercontent.com`) vào `GOOGLE_CLIENT_ID`. Client secret **không** dùng tới.
5. Khi consent screen còn ở chế độ *Testing*, chỉ các email trong danh sách *Test users* đăng nhập được: thêm email của bạn, hoặc bấm *Publish app*.

### Tạo Brevo API key

1. https://www.brevo.com → đăng ký (gói free 300 email/ngày).
2. **Senders, Domains & Dedicated IPs → Senders**: thêm và xác minh địa chỉ gửi → điền vào `MAIL_SENDER_EMAIL`.
3. **SMTP & API → API Keys → Generate** → điền vào `BREVO_API_KEY`.

## Trước khi chạy trên database thật

Migration V19 thêm cột vào `users` và bảng `email_verification_codes`. Sao lưu trước:

```bash
pg_dump -Fc -d cassin -f cassin-before-v19.dump
```

## API

| Method | Đường dẫn | Kết quả |
| --- | --- | --- |
| POST | `/api/auth/register` | 201, gửi mã. 409 nếu email đã xác minh. Email đang chờ: thay mật khẩu/tên, gửi mã mới. |
| POST | `/api/auth/verify-email` `{email, code}` | 200 + phiên đăng nhập. 400 `CODE_INVALID` / `CODE_EXPIRED` / `CODE_LOCKED`. |
| POST | `/api/auth/resend-code` `{email}` | Luôn 204. Gửi lại tối đa 1 lần/60 giây, 5 lần/giờ. |
| POST | `/api/auth/login` | Như cũ; thêm 403 `EMAIL_NOT_VERIFIED` (chỉ khi đúng mật khẩu). |
| POST | `/api/auth/google` `{credential}` | 200 + phiên đăng nhập. 401 `GOOGLE_TOKEN_INVALID` / `GOOGLE_EMAIL_UNVERIFIED`, 503 `GOOGLE_DISABLED`. |
| GET | `/api/auth/config` | `{ googleClientId }` cho frontend. |

Chế độ mock (`npm run start:mock`): mã xác minh luôn là `123456`, không có nút Google.
