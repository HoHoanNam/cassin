# Chat tư vấn (học viên ↔ admin)

Nút **Liên hệ** nổi ở góc dưới phải (chỉ học viên đã đăng nhập) mở khung chat với "Cassin hỗ trợ".
Admin trả lời trong **Quản trị → Hộp thư** (`/admin/inbox`). Mọi admin cùng thấy mọi cuộc trò chuyện.

Tính năng: gửi / nhận tức thì, lịch sử, số tin chưa đọc, "đang soạn tin...", "Đã xem", admin trực tuyến.

## 1. Vì sao cần WebSocket?

```
REST (hỏi – đáp)                          WebSocket (kết nối mở liên tục)
trình duyệt ──GET có tin mới không?──▶     trình duyệt ◀════════════════▶ máy chủ
           ◀────── chưa ───────────        máy chủ ĐẨY tin ngay khi có, không cần hỏi
(hỏi liên tục mỗi vài giây: tốn, chậm)
```

STOMP là một "giao thức nhỏ" chạy trên WebSocket: thêm khái niệm **địa chỉ** (destination),
**SUBSCRIBE** (đăng ký nghe một địa chỉ) và **SEND** (gửi tới một địa chỉ). Spring hỗ trợ sẵn STOMP,
nên viết giống `@RestController` (`@MessageMapping` thay cho `@PostMapping`).

## 2. Kiến trúc

```
┌──────── trình duyệt (học viên) ────────┐            ┌──────────────── Spring Boot ─────────────────┐
│ ChatSocket (1 kết nối / tab)           │  ws://…/ws │                                              │
│   CONNECT  Authorization: Bearer <jwt> ├───────────▶│ StompAuthInterceptor: kiểm JWT, gắn danh tính│
│   SUBSCRIBE /user/queue/chat           │            │                      kiểm quyền SUBSCRIBE    │
│   SUBSCRIBE /topic/chat/presence       │            │                                              │
│   SEND /app/chat.send {body, clientId} ├───────────▶│ ChatSocketController ─▶ ChatService ─▶ DB    │
│                                        │            │        │ (commit xong)                       │
│ ChatStore (signals) ◀── events ────────┤◀───────────┤ ChatNotifier ─▶ simple broker (RAM)         │
└────────────────────────────────────────┘            │   /user/{id}/queue/chat   → đúng 1 học viên  │
┌──────── trình duyệt (admin) ───────────┐            │   /topic/admin/chat       → mọi admin        │
│   SUBSCRIBE /topic/admin/chat          │◀───────────┤   /topic/chat/presence    → mọi người        │
│ AdminInboxStore ◀── events             │            └──────────────────────────────────────────────┘
└────────────────────────────────────────┘
```

| Hướng | Địa chỉ | Nội dung |
|---|---|---|
| client → server | `/app/chat.send` | `{conversationId?, body, clientId}` |
| client → server | `/app/chat.typing` | `{conversationId?}` |
| client → server | `/app/chat.read` | `{conversationId?, lastMessageId}` |
| server → học viên | `/user/queue/chat` | `MESSAGE`, `TYPING`, `READ` |
| server → admin | `/topic/admin/chat` | `MESSAGE`, `TYPING`, `READ` (mọi cuộc) |
| server → mọi người | `/topic/chat/presence` | `PRESENCE {adminOnline}` |
| server → người gửi | `/user/queue/errors` | `{code, message}` (tin trống, quá dài...) |

Học viên **không gửi** `conversationId`: máy chủ luôn dùng cuộc trò chuyện của chính người đó,
nên không thể nhắn vào cuộc của người khác. Admin bắt buộc gửi `conversationId`.

REST chỉ để **tải**: `GET /api/chat/messages` (học viên), `GET /api/admin/chat/conversations`,
`GET /api/admin/chat/conversations/{id}/messages`, `GET /api/admin/chat/unread` (admin).

## 3. Xác thực trên WebSocket

Trình duyệt **không cho JavaScript gắn header `Authorization`** vào yêu cầu mở WebSocket. Vì vậy:

1. Handshake `GET /ws` để mở (`permitAll` trong `SecurityConfig`), có kiểm **Origin** (`CHAT_ALLOWED_ORIGINS`)
   để trang lạ không mở được kết nối.
2. Token đi trong khung STOMP **CONNECT** đầu tiên. `StompAuthInterceptor` kiểm JWT bằng chính `JwtService`
   của REST. Sai / hết hạn → khung `ERROR`, đóng kết nối. Frontend lấy token mới (refresh) rồi nối lại.
3. Mỗi **SUBSCRIBE** được kiểm theo danh sách trắng: học viên chỉ nghe được hàng đợi của mình
   và kênh presence; `/topic/admin/chat` chỉ ADMIN.

## 4. Dữ liệu (V20)

```
users 1 ──── 1 chat_conversations 1 ──< chat_messages
               user_last_read_id            id (tăng dần), from_admin, body, created_at
               admin_last_read_id
```

**Đã đọc** không lưu từng tin mà lưu "đọc tới tin id nào" cho mỗi phía (chỉ tăng):

- chưa đọc của học viên = số tin admin có `id > user_last_read_id`
- "Đã xem" dưới tin của mình khi phía kia có `last_read_id >= id` tin đó
- client gửi id bịa (không thuộc cuộc trò chuyện) → bỏ qua

## 5. Những tình huống đã xử lý

| Tình huống | Cách xử lý |
|---|---|
| Bấm gửi → hiện ngay | Bong bóng "đang gửi" với `clientId`; máy chủ trả lại `clientId` để thay bằng tin thật. Quá 10 giây → "Chưa gửi được · Thử lại". |
| Rớt mạng | stompjs tự nối lại mỗi 3 giây; nối lại xong tải lại lịch sử bằng REST để bù tin bị lỡ. |
| Token hết hạn khi đang mở | Kết nối đang mở vẫn dùng tiếp; lần nối lại sau sẽ refresh token trước khi CONNECT. |
| 2 tab gửi tin đầu tiên cùng lúc | `INSERT ... ON CONFLICT DO NOTHING` thay cho "tìm, không có thì tạo". |
| Gõ tiếng Việt (Telex/VNI) | Enter lúc bộ gõ đang ghép chữ (`isComposing`) không gửi tin. |
| Admin mở nhiều tab / đóng laptop | Đếm phiên theo admin; heartbeat 10 giây phát hiện kết nối chết → báo offline. |

## 6. Khi deploy

- Reverse proxy phải chuyển tiếp WebSocket cho `/ws` (nginx: `proxy_http_version 1.1`,
  `proxy_set_header Upgrade $http_upgrade`, `proxy_set_header Connection "upgrade"`, `proxy_read_timeout` > 10s).
- Đặt `CHAT_ALLOWED_ORIGINS=https://domain-cua-ban`.
- **Simple broker** và **AdminPresence** nằm trong RAM của MỘT máy chủ. Chạy từ 2 máy chủ trở lên thì đổi
  `enableSimpleBroker` → `enableStompBrokerRelay` (RabbitMQ có sẵn trong dự án, cần plugin `rabbitmq_stomp`)
  và chuyển danh sách admin online sang nơi dùng chung (Redis).

## 7. Chạy thử ở máy

`npm start` (frontend, đã có proxy `/ws` trong `proxy.conf.json`) + backend. Đăng nhập học viên ở một trình duyệt,
admin ở trình duyệt khác (hoặc cửa sổ ẩn danh) rồi nhắn qua lại. Ở chế độ mock (`npm run start:mock`) chat bị ẩn
vì không có máy chủ WebSocket.
