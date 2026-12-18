-- Chat tư vấn giữa học viên và đội admin. Thiết kế: docs/support-chat.md
--
--   users 1 ──── 1 chat_conversations 1 ──< chat_messages
--   (mỗi học viên ĐÚNG 1 cuộc trò chuyện với "Cassin hỗ trợ"; admin nào trả lời cũng được)
--
-- Đã đọc / chưa đọc KHÔNG lưu từng tin, mà lưu "đã đọc tới tin id nào" cho mỗi phía:
--   chưa đọc của học viên = số tin admin gửi có id > user_last_read_id
--   "Đã xem" dưới tin cuối của mình = phía bên kia có last_read_id >= id tin đó
-- id tin nhắn tăng dần theo thời gian (BIGSERIAL), nên so sánh id là đủ.

CREATE TABLE chat_conversations (
    id                 BIGSERIAL   PRIMARY KEY,
    user_id            BIGINT      NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    -- NULL khi chưa có tin nào: hộp thư admin chỉ hiện cuộc trò chuyện đã có tin.
    last_message_at    TIMESTAMPTZ,
    user_last_read_id  BIGINT      NOT NULL DEFAULT 0,
    admin_last_read_id BIGINT      NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Hộp thư admin: sắp theo tin mới nhất.
CREATE INDEX idx_chat_conversations_last_message ON chat_conversations (last_message_at DESC)
    WHERE last_message_at IS NOT NULL;

CREATE TABLE chat_messages (
    id              BIGSERIAL     PRIMARY KEY,
    conversation_id BIGINT        NOT NULL REFERENCES chat_conversations (id) ON DELETE CASCADE,
    -- Admin bị xóa tài khoản thì tin vẫn còn (người gửi thành NULL, hiện là "Cassin hỗ trợ").
    sender_id       BIGINT        REFERENCES users (id) ON DELETE SET NULL,
    from_admin      BOOLEAN       NOT NULL,
    body            VARCHAR(2000) NOT NULL CHECK (length(btrim(body)) > 0),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- Tải lịch sử theo trang ("các tin cũ hơn id X") và đếm chưa đọc đều đi theo index này.
CREATE INDEX idx_chat_messages_conversation ON chat_messages (conversation_id, id);
