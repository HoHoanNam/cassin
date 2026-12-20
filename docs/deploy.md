# Deploy thử miễn phí (Render + Neon + EmailJS)

Mục tiêu: một bản chạy thật trên Internet để test, **0 đồng, chưa cần domain**: `https://<tên-service>.onrender.com`.

```
Người dùng ──HTTPS──▶ <tên-service>.onrender.com     (Render free, 1 container Docker)
                        ├─ Angular (file tĩnh, SpaWebConfig)   ┐ chung một địa chỉ → cookie refresh
                        ├─ /api   Spring Boot                  │  (SameSite=Strict), /api, /ws
                        └─ /ws    chat WebSocket               ┘  chạy y như lúc dev
                              │
        ┌─────────────────────┼───────────────────┬────────────────────┐
   Neon (Postgres)       Cloudinary           EmailJS → Gmail       Google Sign-In
   1 GB free             audio, avatar        mã OTP, 200/tháng     tài khoản thật
```

| Thành phần | Dịch vụ | Giới hạn free đáng chú ý |
|---|---|---|
| App | Render, Docker | 512 MB RAM. Không có request 15 phút thì **ngủ**, lần mở sau chờ ~1 phút. 750 giờ/tháng (đủ 1 service chạy cả tháng). Ổ đĩa mất sạch mỗi lần khởi động lại → file phải lên Cloudinary |
| Database | Neon | 1 GB. Tạm dừng sau 5 phút không dùng, tự chạy lại khi có truy vấn. **Không** dùng Postgres free của Render (tự xóa sau 30 ngày) |
| Hàng đợi huy hiệu | không dùng | `RABBIT_ENABLED=false`: huy hiệu xét bằng @Async trong app |
| Email OTP | EmailJS | 200 email/tháng, gửi qua HTTPS (Render free chặn cổng SMTP) |

## 1. Chuẩn bị tài khoản

### Neon
1. https://neon.com → Sign up (GitHub) → tạo project `cassin`, region **AWS Asia Pacific (Singapore)**.
2. **Connect** → **tắt Connection pooling** → copy chuỗi `postgresql://USER:PASS@HOST/neondb?sslmode=require`.
3. Tách thành 3 biến:

| Biến | Giá trị |
|---|---|
| `DB_URL` | `jdbc:postgresql://HOST/neondb?sslmode=require` |
| `DB_USERNAME` | `USER` (thường là `neondb_owner`) |
| `DB_PASSWORD` | `PASS` |

Không cần tạo bảng: lần chạy đầu Flyway tạo đủ V1 → V21.

### EmailJS (gửi mã xác minh bằng Gmail của bạn)
1. https://www.emailjs.com → **Email Services → Add New Service → Gmail** → kết nối Gmail → ghi **Service ID**.
2. **Email Templates → Create New Template** (mẫu One-Time Password):
   - Subject: `Mã xác minh Cassin: {{code}}`
   - To Email: `{{to_email}}` (bắt buộc đúng tên biến)
   - Nội dung dùng `{{to_name}}` và `{{code}}`
   - Ghi **Template ID**.
3. **Account → General**: ghi **Public Key**, **Private Key**. **Account → Security**: bật **Allow EmailJS API for non-browser applications**.

Backend chọn cách gửi mã theo thứ tự: có `EMAILJS_PRIVATE_KEY` → EmailJS; không có mà có `BREVO_API_KEY` → Brevo; không có gì → chỉ in mã ra log (Render → Logs, tìm `Mã xác minh`).

### Render
https://render.com → Sign up with GitHub → cho phép đọc repo `cassin`.

## 2. Tạo service

1. Render → **New → Blueprint** → chọn repo `cassin`, nhánh `main` → Render đọc `render.yaml`.
2. Render hỏi giá trị các biến bí mật (`sync: false`), điền:

| Biến | Giá trị |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | từ Neon |
| `ADMIN_EMAIL` | email đăng nhập trang quản trị |
| `ADMIN_PASSWORD` | **mật khẩu mạnh mới** (không dùng mật khẩu dev) |
| `GOOGLE_CLIENT_ID`, `CLOUDINARY_URL` | như trong `backend/.env` |
| `EMAILJS_SERVICE_ID`, `EMAILJS_TEMPLATE_ID`, `EMAILJS_PUBLIC_KEY`, `EMAILJS_PRIVATE_KEY` | từ EmailJS |

Các biến cố định đã có sẵn trong `render.yaml`: `REFRESH_COOKIE_SECURE=true`, `RABBIT_ENABLED=false`, `JWT_SECRET` (Render tự sinh), giới hạn thread / kết nối DB cho vừa 512 MB.

3. **Apply**. Lần build đầu mất khoảng 8–15 phút (tải thư viện npm + Maven). Xong, Render cho địa chỉ `https://<tên>.onrender.com`.
4. Nếu tên khác `cassin`: sửa biến `CHAT_ALLOWED_ORIGINS` thành đúng địa chỉ đó (không có `/` ở cuối), nếu không chat sẽ không kết nối được.

Kiểm tra: mở `https://<tên>.onrender.com/api/auth/config` → thấy `{"googleClientId":"...apps.googleusercontent.com"}`.

## 3. Google Sign-In cho tài khoản thật

Google Cloud Console → **Google Auth Platform**:
1. **Clients** → Client đang dùng → **Authorized JavaScript origins** → thêm `https://<tên>.onrender.com`.
2. **Audience** → **Publish app** (Testing → In production). App chỉ xin `openid`, `email`, `profile` nên không phải chờ Google duyệt; mọi tài khoản Google đều đăng nhập được.

## 4. Nạp dữ liệu

Từ máy bạn (thư mục repo, có `dataset/` kèm audio):

```powershell
node scripts/load-dataset.mjs --api https://<tên>.onrender.com --email <ADMIN_EMAIL> --password <ADMIN_PASSWORD>
```

Nạp ngữ pháp, đọc hiểu, bộ từ và 132 bài nghe (audio lên Cloudinary). Chạy lại nhiều lần an toàn. Nếu service đang ngủ, lệnh đầu tiên có thể chờ ~1 phút.

## 5. Đăng ký bằng email + mật khẩu khi test

| Trường hợp | Kết quả |
|---|---|
| Email giả | Không nhận được mã → không đăng nhập được; sau 24 giờ tài khoản tự xóa |
| Gmail thật | Mã 6 số gửi qua EmailJS (kiểm tra cả Spam / Quảng cáo) |
| Nhiều tài khoản test | `ten+test1@gmail.com`, `ten+test2@gmail.com`: cùng hộp thư, Cassin coi là tài khoản khác nhau |
| Gmail đó đăng nhập bằng Google | Gộp vào cùng tài khoản, dữ liệu giữ nguyên |

## 6. Ghi chú vận hành

- **Ngủ sau 15 phút**: người đầu tiên mở trang sau đó chờ ~1 phút. Muốn luôn thức: dùng dịch vụ ping miễn phí (ví dụ UptimeRobot) gọi `/api/auth/config` mỗi 10 phút; 750 giờ/tháng vẫn đủ.
- **Logs**: Render → service → Logs (lỗi gửi mail, lỗi DB…).
- **Deploy bản mới**: push lên `main` → Render tự build lại (`autoDeploy: true`).
- **Bộ nhớ**: đo với giới hạn 512 MB, app dùng khoảng 450 MB. Nếu Render báo *Out of memory*, giảm `SERVER_TOMCAT_THREADS_MAX` hoặc nâng gói.
- **Sau này có domain**: Render → Settings → Custom Domains; thêm domain vào `CHAT_ALLOWED_ORIGINS` và Google *Authorized JavaScript origins*.
