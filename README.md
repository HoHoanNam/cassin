<div align="center">

# Cassin

**Ghi từ vựng như ghi vở, nhớ lâu như thuộc bài.**

Web app học tiếng Anh: ôn từ vựng bằng flashcard theo hộp Leitner, nạp từ bằng tay, bằng file CSV hoặc quét thẳng từ một đoạn văn; luyện ngữ pháp, đọc hiểu kiểu IELTS và luyện tập theo lỗi sai. Có giao diện sáng / tối và chat tư vấn trực tiếp với đội Cassin.

![Java](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Angular](https://img.shields.io/badge/Angular-22-DD0031?logo=angular&logoColor=white)
![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-4-06B6D4?logo=tailwindcss&logoColor=white)
![RabbitMQ](https://img.shields.io/badge/RabbitMQ-4-FF6600?logo=rabbitmq&logoColor=white)
![WebSocket](https://img.shields.io/badge/WebSocket-STOMP-010101?logo=socketdotio&logoColor=white)

| Giao diện sáng: trang vở ô li | Giao diện tối: thành phố về đêm |
|---|---|
| ![Trang chủ Cassin, giao diện sáng](docs/images/01-landing.png) | ![Trang chủ Cassin, giao diện tối](docs/images/11-dark-landing.png) |

</div>

## Mục lục

- [Giới thiệu](#giới-thiệu)
- [Tính năng](#tính-năng)
- [Ảnh demo](#ảnh-demo)
- [Công nghệ](#công-nghệ)
- [Kiến trúc](#kiến-trúc)
- [Chạy dự án](#chạy-dự-án)
- [Chạy test](#chạy-test)
- [API](#api)
- [Tài liệu kỹ thuật](#tài-liệu-kỹ-thuật)
- [Hướng phát triển](#hướng-phát-triển)

## Giới thiệu

Học từ vựng hay hỏng ở hai chỗ: **nạp từ** thì mất công (tra từng từ, chép tay), còn **ôn** thì không đều (ôn hết mỗi ngày thì ngợp, không ôn thì quên).

Cassin giải quyết cả hai:

- **Nạp từ nhanh**: gõ tay một từ nhiều nghĩa, nhập hàng loạt từ file CSV, hoặc dán một đoạn tiếng Anh để hệ thống tự tìm những từ bạn chưa học.
- **Ôn đúng lúc sắp quên**: mỗi nghĩa của một từ là một thẻ, nằm trong một trong 5 hộp Leitner. Nhớ thì lên hộp, khoảng cách ôn giãn dần 1 → 2 → 4 → 7 → 15 ngày; quên thì về hộp 1.

Quanh việc ôn từ là các phần giúp học đều và lâu: luyện điền từ / xếp câu từ chính kho từ của bạn, sổ lỗi sai, ngữ pháp theo trình độ CEFR, bài đọc hiểu dạng IELTS, huy hiệu thành tích, và nút **Liên hệ** để hỏi thẳng đội Cassin.

## Tính năng

| Nhóm | Tính năng |
|---|---|
| **Tài khoản** | Đăng ký có **mã OTP 6 số qua email** (hết hạn 10 phút); **đăng nhập bằng Google** (liên kết theo email, giữ nguyên dữ liệu); access token JWT ngắn hạn + refresh token xoay vòng trong cookie HttpOnly; danh sách **thiết bị đang đăng nhập**, đăng xuất từng thiết bị; sửa hồ sơ, ảnh đại diện (Cloudinary), đổi mật khẩu |
| **Sổ từ & bộ từ** | Một từ nhiều nghĩa (loại từ, nghĩa, tối đa 5 câu ví dụ); bộ từ là nhãn chủ đề, một từ nằm được trong nhiều bộ; bộ có sẵn của hệ thống và bộ cá nhân; **Từ của ngày** có phát âm |
| **Nhập CSV** | Xem trước trước khi nhập, báo **mọi** lỗi kèm số dòng và cột, nhập theo kiểu tất cả hoặc không gì cả, bỏ qua từ đã có |
| **Quét đoạn văn** | Dán đoạn tiếng Anh → tìm từ chưa học, đưa về dạng gốc (*running, ran* → *run*), nhận cả thành ngữ / cụm động từ (*gave up* → *give up*), cắt sẵn câu ví dụ từ đoạn văn |
| **Thư viện** | Duyệt kho từ hệ thống, thêm vào bộ của mình bằng một chạm |
| **Ôn thẻ Leitner** | Hàng đợi thẻ đến hạn + thẻ mới, phím tắt, biểu đồ 5 hộp, chuỗi ngày học liên tiếp |
| **Luyện tập** | **Điền từ** và **Xếp câu** từ câu ví dụ trong kho từ của bạn; **Sổ lỗi sai** gom lại câu làm sai để luyện lại |
| **Ngữ pháp** | Chủ đề theo trình độ CEFR, lý thuyết, bài trắc nghiệm, lịch sử làm bài |
| **Đọc hiểu** | Bài đọc A1 → C2, câu hỏi dạng IELTS: trắc nghiệm, True / False / Not Given, điền từ; gợi ý từng câu, xem kết quả và giải thích |
| **Luyện nghe** | 120 bài nghe nhanh (≤ 30 giây, 1 câu) chia đều A1 → C2 + 12 bài theo chủ đề IELTS (1–2 phút, 5 câu); trình phát tua / lùi 5 giây / đổi tốc độ; nộp xong xem kịch bản có tô câu chứa đáp án ([chi tiết](docs/listening.md)) |
| **Huy hiệu** | 10 huy hiệu 3 cấp Đồng / Bạc / Vàng + 5 huy hiệu đặc biệt; xét qua hàng đợi RabbitMQ; popup mở khóa / lên cấp, trang Thành tích ([thiết kế](docs/badges/README.md)) |
| **Báo lỗi nội dung** | Học viên báo nghĩa / câu ví dụ sai; admin duyệt, sửa, phản hồi |
| **Chat tư vấn** | Nút **Liên hệ** nổi góc dưới phải; nhắn tin realtime với đội admin qua WebSocket: số tin chưa đọc, "đang soạn tin...", "Đã xem", admin trực tuyến ([thiết kế](docs/support-chat.md)) |
| **Giao diện sáng / tối** | Sáng: trang vở ô li có lề đỏ. Tối: thành phố về đêm với trăng, sao, đèn đường. Mặc định theo cài đặt của máy, bấm đổi thì nhớ lựa chọn; đổi bằng **hiệu ứng loang tròn** từ chỗ bấm; không nháy sáng khi tải trang |
| **Quản trị** | Thống kê tổng quan, quản lý bộ từ hệ thống, chủ đề ngữ pháp và câu hỏi, bài đọc (soạn, xuất bản, lưu trữ), duyệt báo lỗi, **Hộp thư** trả lời học viên |
| **Giao diện** | Responsive: sidebar trên máy tính, thanh điều hướng dưới đáy trên điện thoại; hỗ trợ bàn phím và trình đọc màn hình; tôn trọng *prefers-reduced-motion* |

## Ảnh demo

### 1. Đăng ký và trang Hôm nay

Đăng ký xong nhập mã 6 số gửi qua email (hoặc bấm **Đăng nhập bằng Google**) là vào trang **Hôm nay**: số thẻ cần ôn, phân bố thẻ trong 5 hộp, chuỗi ngày học, từ của ngày và các bộ từ.

| Đăng ký | Hôm nay |
|---|---|
| ![Đăng ký](docs/images/02-register.png) | ![Hôm nay](docs/images/03-today.png) |

### 2. Thêm từ mới vào bộ

Một từ có nhiều nghĩa, mỗi nghĩa là một thẻ ôn riêng. Từ đích trong câu ví dụ được đánh dấu bằng `[ ]` để dùng cho bài luyện **Điền từ**.

| Chi tiết bộ từ | Thêm từ nhiều nghĩa |
|---|---|
| ![Chi tiết bộ từ](docs/images/04-deck-detail.png) | ![Thêm từ](docs/images/05-add-word.png) |

### 3. Nhập từ bằng file CSV

Chọn file là hệ thống kiểm tra ngay (chưa ghi gì). File lỗi thì liệt kê **tất cả** lỗi một lần; file đúng thì báo trước sẽ thêm bao nhiêu từ, rồi mới nhập.

| File có lỗi | Xem trước file đúng |
|---|---|
| ![Lỗi CSV](docs/images/06-import-errors.png) | ![Xem trước CSV](docs/images/07-import-preview.png) |

### 4. Quét đoạn văn tìm từ mới

Dán một đoạn tiếng Anh, Cassin trả về những từ bạn chưa học. Thành ngữ và cụm động từ được nhận nguyên cụm, kèm câu gốc trong đoạn văn làm ví dụ.

![Quét đoạn văn](docs/images/08-scan.png)

### 5. Ôn thẻ Leitner

Mặt trước là từ và phiên âm, mặt sau là nghĩa, câu ví dụ và các nghĩa khác của cùng từ. `Space` lật thẻ, `1` Quên (về hộp 1), `2` Nhớ (lên hộp sau).

| Mặt trước | Mặt sau |
|---|---|
| ![Mặt trước thẻ](docs/images/09-review-front.png) | ![Mặt sau thẻ](docs/images/10-review-back.png) |

### 6. Giao diện tối

Bấm **Giao diện tối** ở sidebar: màn hình loang tròn từ chỗ bấm sang nền thành phố về đêm. Mọi màu đều là biến CSS (`--surface`, `--ink`, `--brand`...) khai báo hai bộ cho `[data-theme='dark']`, nên component không viết cứng mã màu nào.

| Hôm nay | Đọc hiểu |
|---|---|
| ![Trang Hôm nay, giao diện tối](docs/images/12-dark-today.png) | ![Danh sách bài đọc, giao diện tối](docs/images/15-reading.png) |

### 7. Chat tư vấn realtime

Học viên bấm **Liên hệ** ở góc dưới phải để nhắn với đội Cassin. Admin trả lời trong **Quản trị → Hộp thư**; tin đến tức thì qua WebSocket, kèm "đang soạn tin...", "Đã xem" và trạng thái trực tuyến.

| Học viên (đang thấy admin soạn tin) | Admin: Hộp thư |
|---|---|
| ![Khung chat của học viên](docs/images/13-support-chat.png) | ![Hộp thư của admin](docs/images/14-admin-inbox.png) |

## Công nghệ

| Phần | Công nghệ |
|---|---|
| **Backend** | Java 21, Spring Boot 4.1 (Web MVC, Data JPA, Validation, Security, AMQP, WebSocket), JJWT 0.13, Apache Commons CSV, Lombok |
| **Realtime** | WebSocket + STOMP (simple broker của Spring) cho chat tư vấn; client `@stomp/stompjs` ([chi tiết](docs/support-chat.md)) |
| **Message broker** | RabbitMQ 4 (Docker): hàng đợi sự kiện huy hiệu, retry + dead-letter ([chi tiết](backend/docs/rabbitmq.md)) |
| **Database** | PostgreSQL 16, Flyway (20 migration), Hibernate `ddl-auto: validate`, optimistic locking |
| **Dịch vụ ngoài** | Google Identity Services (đăng nhập Google), Brevo (email mã OTP), Cloudinary (ảnh đại diện). Cả ba đều tùy chọn: để trống cấu hình thì tính năng đó tự tắt |
| **Frontend** | Angular 22 (standalone component, signals, `rxResource`, OnPush), Tailwind CSS 4 + SCSS, TypeScript 6, View Transitions API (hiệu ứng đổi theme) |
| **Test** | JUnit 5, Mockito, AssertJ, Testcontainers (backend); Vitest (frontend) |

## Kiến trúc

### Tổng thể

```mermaid
flowchart TB
    subgraph FE["Frontend — Angular :4200"]
        direction LR
        P[Trang / component] --> ST["Store (signals)"]
        ST --> API["Http*Api<br/>(Mock*Api khi chạy mock)"]
        ST --> WS["ChatSocket<br/>(STOMP)"]
    end
    subgraph BE["Backend — Spring Boot :8080"]
        direction LR
        JF[JwtAuthenticationFilter] --> C[Controller] --> S[Service]
        SA[StompAuthInterceptor] --> SC[ChatSocketController] --> S
        S --> E["Entity<br/>(luật nghiệp vụ)"]
        S --> R[Repository]
        S -. đẩy tin realtime .-> BR["Simple broker<br/>(/user/queue · /topic)"]
    end
    API -- "REST /api/** + Bearer JWT" --> JF
    WS <-- "WebSocket /ws (2 chiều) · CONNECT + JWT" --> SA
    R --> DB[(PostgreSQL)]
    S -. sự kiện huy hiệu .-> MQ[[RabbitMQ]] --> BW[Badge worker] --> DB
    S --> EXT["Google · Brevo · Cloudinary"]
```

| Đường đi | Dùng cho | Xác thực |
|---|---|---|
| **REST** `/api/**` | Hầu hết thao tác: đọc / ghi dữ liệu, tải lịch sử chat | `Authorization: Bearer <access token>` (15 phút); hết hạn thì gọi `/api/auth/refresh` bằng cookie HttpOnly |
| **WebSocket** `/ws` (STOMP) | Chat: gửi tin, "đang soạn", đã đọc, trạng thái admin | Access token trong khung `CONNECT`; mỗi `SUBSCRIBE` kiểm theo danh sách trắng |
| **RabbitMQ** | Xét huy hiệu sau khi ôn thẻ / làm bài, không làm chậm request | Nội bộ backend |

### Nguyên tắc

- **Backend chia theo tính năng**: `auth`, `user`, `vocab`, `scan`, `grammar`, `quiz`, `practice`, `passage` (đọc hiểu), `report`, `badge`, `chat`, `admin`, `common`. Mỗi package tự có controller, service, repository, entity, DTO.
- **Luật nghiệp vụ nằm trong entity** (`Word.replaceSenses`, `CardProgress.review`, `ChatConversation.markRead`...), service chỉ điều phối và đổi lỗi sang mã HTTP. Test luật không cần Spring hay database.
- **Mọi lỗi trả cùng một dạng** `{ code, message, fieldErrors }` (cả REST lẫn WebSocket); FE đọc `code` để hiện lỗi đúng chỗ.
- **Frontend dùng signals**: mỗi vùng dữ liệu có một store (`AuthStore`, `ChatStore`, `AdminInboxStore`...), component chỉ đọc signal và gọi hàm.
- **Theme bằng biến CSS**: hai bộ màu cho `:root` và `[data-theme='dark']`; `index.html` đặt theme trước khi Angular chạy để không nháy sáng.
- **Chế độ mock**: cùng hợp đồng API, cùng luật và mã lỗi với backend, chạy được giao diện mà không cần backend (trừ chat, vì không có máy chủ WebSocket).

### Thư mục

```
cassin/
├── backend/
│   ├── docs/                         Tài liệu kỹ thuật từng luồng
│   ├── src/main/java/com/cassin/     auth · user · vocab · scan · grammar · quiz · practice · passage
│   │                                 report · badge · chat · admin · common
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── db/migration/             V1 → V20 (Flyway)
│   ├── src/test/java/com/cassin/     unit test + *IT (PostgreSQL thật, WebSocket thật)
│   └── .env.example                  Mẫu biến môi trường cho máy dev
├── frontend/
│   └── src/app/
│       ├── core/                     api · auth · chat · theme · mock · models · state
│       ├── shared/                   ui (icon, logo, empty-state...) · chat (thread, composer)
│       ├── layout/                   app-shell · sidebar · bottom-nav · chat-widget
│       └── features/                 today · review · decks · library · scan · practice · grammar
│                                     reading · badges · account · admin · auth · landing
├── docs/
│   ├── local-dev.md                  Khởi động / tắt dự án, xử lý sự cố
│   ├── google-login-otp.md           Đăng nhập Google + mã OTP: luồng, cấu hình
│   ├── support-chat.md               Chat tư vấn: WebSocket, STOMP, xác thực, deploy
│   ├── images/                       Ảnh trong README
│   └── badges/                       Design pattern huy hiệu + trang xem trước
└── docker-compose.yml                RabbitMQ
```

## Chạy dự án

Bản đầy đủ từng bước (khởi động, tắt, xử lý sự cố): [`docs/local-dev.md`](docs/local-dev.md).

### Cách nhanh: chỉ xem giao diện (không cần backend)

Cần **Node.js 22.22.3+ hoặc 24.15+**.

```bash
cd frontend
npm install
npm run start:mock
```

Mở http://localhost:4200, đăng nhập bằng tài khoản mẫu:

| Vai trò | Email | Mật khẩu |
|---|---|---|
| Học viên | `nam@gmail.com` | `12345678` |
| Quản trị | `admin@cassin.local` | `admin-dev-#123#@` |

Dữ liệu mock lưu trong `localStorage` của trình duyệt. Muốn làm lại từ đầu: menu tài khoản → **Đặt lại dữ liệu mẫu**. Ở chế độ này không có đăng nhập Google, mã xác minh khi đăng ký luôn là `123456`, và nút chat bị ẩn.

### Chạy đầy đủ (backend + database)

**Yêu cầu:** JDK 21, Maven 3.9+, PostgreSQL 16, Docker (cho RabbitMQ), Node.js 22.22.3+ hoặc 24.15+.

#### 1. Tạo database (một lần)

Mở `psql` bằng tài khoản `postgres`:

```bash
psql -U postgres
```

```sql
CREATE USER cassin WITH PASSWORD 'cassin';
CREATE DATABASE cassin OWNER cassin;
```

Bảng và dữ liệu mẫu (bộ từ hệ thống, thành ngữ, chủ đề ngữ pháp) do **Flyway tự tạo** khi backend khởi động lần đầu.

#### 2. Chạy RabbitMQ

```bash
docker compose up -d rabbitmq
```

Giao diện quản trị: http://localhost:15672 (`cassin` / `cassin`). Chưa có Docker thì đặt `RABBIT_ENABLED=false`: huy hiệu vẫn chạy, bằng `@Async` trong app như trước.

#### 3. Chạy backend

```bash
cd backend
mvn spring-boot:run
```

API chạy ở http://localhost:8080. Cấu hình bằng biến môi trường (để trống thì dùng giá trị mặc định cho máy dev). Trên máy dev có thể ghi các biến vào `backend/.env` (mẫu: `backend/.env.example`, file đã bị `.gitignore`):

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/cassin` | Chuỗi kết nối database |
| `DB_USERNAME` / `DB_PASSWORD` | `cassin` / `cassin` | Tài khoản database |
| `JWT_SECRET` | khóa dev có sẵn | Khóa ký JWT, base64, tối thiểu 32 byte. **Bắt buộc đặt khi deploy** |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | `admin@cassin.local` / `admin-dev-#123#@` | Lúc khởi động tạo tài khoản quản trị nếu email chưa có (mật khẩu 8–72 byte). **Bắt buộc đổi khi deploy** |
| `CLOUDINARY_URL` | trống | `cloudinary://<api_key>:<api_secret>@<cloud_name>` (Dashboard của Cloudinary). Để trống thì tắt upload ảnh đại diện |
| `CLOUDINARY_AVATAR_FOLDER` | `cassin/avatars` | Thư mục chứa ảnh đại diện trên Cloudinary |
| `RABBIT_ENABLED` | `true` | `false`: xét huy hiệu bằng `@Async`, không cần RabbitMQ |
| `RABBIT_HOST` / `RABBIT_PORT` | `localhost` / `5672` | Địa chỉ RabbitMQ |
| `RABBIT_USERNAME` / `RABBIT_PASSWORD` | `cassin` / `cassin` | Tài khoản RabbitMQ (khớp `docker-compose.yml`) |
| `GOOGLE_CLIENT_ID` | trống | Client ID loại *Web application* của Google. Để trống thì ẩn nút **Đăng nhập bằng Google** ([hướng dẫn](docs/google-login-otp.md)) |
| `BREVO_API_KEY` | trống | API key Brevo để gửi mã OTP qua email. Để trống thì mã chỉ in ra log backend |
| `MAIL_SENDER_EMAIL` / `MAIL_SENDER_NAME` | `no-reply@cassin.local` / `Cassin` | Người gửi email (phải là địa chỉ đã xác minh trong Brevo) |
| `CHAT_ALLOWED_ORIGINS` | `http://localhost:4200` | Trang web được mở WebSocket chat, phân tách bằng dấu phẩy. **Đặt domain thật khi deploy** |
| `REFRESH_COOKIE_SECURE` | `false` | `true` khi chạy HTTPS (cookie refresh token chỉ gửi qua HTTPS) |

Chạy lần đầu là có sẵn admin `admin@cassin.local` / `admin-dev-#123#@`. Muốn dùng tài khoản khác thì đặt biến môi trường, ví dụ trên Windows (PowerShell):

```powershell
$env:ADMIN_EMAIL = "toi@example.com"
$env:ADMIN_PASSWORD = "mat-khau-cua-toi"
mvn spring-boot:run
```

#### 4. Chạy frontend

```bash
cd frontend
npm install
npm start
```

Mở http://localhost:4200. `ng serve` chuyển mọi request `/api/*` và kết nối WebSocket `/ws` sang `http://localhost:8080` (xem `frontend/proxy.conf.json`), nên không cần cấu hình CORS. Tài khoản học viên thì tự đăng ký: chưa cấu hình Brevo thì mã xác minh in trong log backend (dòng `Mã xác minh ...`).

Muốn thử chat: đăng nhập học viên ở một trình duyệt, admin ở cửa sổ ẩn danh, rồi nhắn qua lại.

#### File mẫu để thử

| Tính năng | Thử với |
|---|---|
| Nhập CSV | Bấm **Tải file mẫu** trong hộp thoại **Nhập CSV**. Định dạng: `term,phonetic,part_of_speech,definition,example_1..example_5` |
| Quét đoạn văn | Bấm **Dùng đoạn mẫu** trên trang **Quét đoạn văn** |

## Chạy test

```bash
cd backend && mvn test      # unit test: luật entity, service, xử lý lỗi
cd backend && mvn verify    # + integration test (*IT): PostgreSQL thật qua Testcontainers, WebSocket thật
cd frontend && npm test     # Vitest
```

- **Unit test** cho từng module: `vocab` (Leitner, từ nhiều nghĩa, nhập CSV, đánh dấu `[ ]`), `scan`, `grammar`, `quiz`, `practice`, `passage`, `report`, `badge`, `auth` (OTP, token Google), `chat` (đã đọc, trạng thái online, quyền subscribe).
- **Integration test** chạy cả app với PostgreSQL thật: đăng ký → OTP → đăng nhập, refresh token, liên kết Google, huy hiệu qua RabbitMQ, và **chat qua kết nối WebSocket thật** (STOMP client nối vào máy chủ chạy trên cổng ngẫu nhiên).

## API

Mọi endpoint (trừ đăng ký / đăng nhập trong `/api/auth/**`) cần header `Authorization: Bearer <token>`; `/api/admin/**` cần vai trò `ADMIN`.

| Nhóm | Endpoint chính |
|---|---|
| Xác thực | `POST /api/auth/register`, `/verify-email`, `/resend-code`, `/login`, `/google`, `/refresh`, `/logout`; `GET /api/auth/config` |
| Thiết bị đăng nhập | `GET /api/auth/sessions`, `DELETE /api/auth/sessions/{familyId}`, `DELETE /api/auth/sessions` |
| Tài khoản | `GET/PUT /api/me`, `PUT /api/me/password`, `POST/DELETE /api/me/avatar` |
| Bộ từ | `GET/POST /api/decks`, `GET/PUT/DELETE /api/decks/{id}`, `POST/DELETE /api/decks/{id}/words/{wordId}` |
| Nhập CSV | `POST /api/decks/{id}/import?dryRun=true\|false` (multipart, tối đa 1MB / 500 dòng) |
| Từ | `GET/POST /api/words`, `GET/PUT/DELETE /api/words/{id}` |
| Thư viện | `GET /api/library` |
| Quét đoạn văn | `POST /api/scan` |
| Ôn thẻ | `GET /api/review-queue`, `POST /api/senses/{id}/review`, `GET /api/review/stats` |
| Luyện tập | `GET /api/practice/fill-blank`, `GET /api/practice/sentence-build`, `POST /api/practice/answers`, `/api/mistakes` |
| Ngữ pháp & trắc nghiệm | `GET /api/grammar/topics`, `POST /api/grammar/topics/{id}/quiz-attempts`, `POST /api/quiz-attempts/{id}/submit` |
| Đọc hiểu | `GET /api/passages`, `POST /api/passages/{id}/attempts`, `POST /api/reading-attempts/{id}/questions/{qid}/hint`, `POST /api/reading-attempts/{id}/submit` |
| Luyện nghe | `GET /api/listening`, `GET /api/listening/{id}`, `POST /api/listening/{id}/submit`; admin `POST /api/admin/listening` (multipart MP3) |
| Huy hiệu | `GET /api/badges`, `GET /api/badges/unseen`, `POST /api/badges/seen` |
| Báo lỗi nội dung | `/api/reports`, `/api/admin/reports` |
| Chat (REST) | `GET /api/chat/messages`; admin: `GET /api/admin/chat/conversations`, `/conversations/{id}/messages`, `/unread` |
| Chat (WebSocket `/ws`) | Gửi: `/app/chat.send`, `/app/chat.typing`, `/app/chat.read`. Nghe: `/user/queue/chat`, `/topic/chat/presence`, `/topic/admin/chat` (admin) |
| Quản trị | `/api/admin/**` (thống kê, bộ từ hệ thống, ngữ pháp, bài đọc) |

Lỗi luôn trả cùng một dạng:

```json
{ "code": "VALIDATION_ERROR", "message": "Dữ liệu không hợp lệ", "fieldErrors": { "email": "Email không hợp lệ" } }
```

## Tài liệu kỹ thuật

Mỗi luồng chính có một tài liệu giải thích luồng chạy, thuật toán, lý do thiết kế, giới hạn đã biết và câu hỏi ôn tập:

| Luồng | Tài liệu |
|---|---|
| Đăng ký, đăng nhập, JWT | [`backend/docs/auth.md`](backend/docs/auth.md) |
| Refresh token xoay vòng | [`backend/docs/refresh-token.md`](backend/docs/refresh-token.md) |
| Thiết bị đang đăng nhập | [`backend/docs/sessions.md`](backend/docs/sessions.md) |
| Đăng nhập Google + mã OTP khi đăng ký | [`docs/google-login-otp.md`](docs/google-login-otp.md) |
| Chat tư vấn realtime (WebSocket, STOMP) | [`docs/support-chat.md`](docs/support-chat.md) |
| Luyện nghe: dữ liệu, giới hạn audio, sinh audio bằng Kokoro TTS | [`docs/listening.md`](docs/listening.md) |
| Deploy thử miễn phí (Render + Neon + EmailJS) | [`docs/deploy.md`](docs/deploy.md) |
| Thêm từ mới vào bộ | [`backend/docs/word-create.md`](backend/docs/word-create.md) |
| Nhập từ bằng file CSV | [`backend/docs/word-import.md`](backend/docs/word-import.md) |
| Quét đoạn văn tìm từ mới | [`backend/docs/text-scan.md`](backend/docs/text-scan.md) |
| Ôn thẻ Leitner | [`backend/docs/review-leitner.md`](backend/docs/review-leitner.md) |
| Cấu trúc frontend, chế độ mock | [`frontend/README.md`](frontend/README.md) |
| Huy hiệu: luật, hình ảnh, bảng màu, API, luồng | [`docs/badges/README.md`](docs/badges/README.md), [`backend/docs/badge.md`](backend/docs/badge.md) |
| Sự kiện huy hiệu qua RabbitMQ | [`backend/docs/rabbitmq.md`](backend/docs/rabbitmq.md) |
| Khởi động / tắt dự án trên máy dev, xử lý sự cố | [`docs/local-dev.md`](docs/local-dev.md) |

## Hướng phát triển

- Giới hạn số lần đăng nhập sai; tự đặt mật khẩu cho tài khoản tạo bằng Google.
- Chat: gửi ảnh / file, chuyển simple broker sang RabbitMQ (STOMP relay) để chạy nhiều máy chủ.
- Gợi ý nghĩa cho từ mới khi quét đoạn văn; ưu tiên từ theo độ phổ biến / CEFR.
- Nhắc ôn qua email khi có thẻ đến hạn.
- Ứng dụng điện thoại dùng chung backend.

---

<div align="center">
Làm bởi <b>HoanNam</b> · <a href="https://github.com/HoHoanNam/cassin">github.com/HoHoanNam/cassin</a>
</div>
