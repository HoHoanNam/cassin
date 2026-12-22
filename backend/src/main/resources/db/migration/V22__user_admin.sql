-- [THÊM] Quản lý người dùng (trang /admin/users).
--
-- 1. Khóa tài khoản: locked_at khác NULL = đang bị khóa. Lưu lý do + admin đã khóa để hiển thị và đối chiếu.
-- 2. last_login_at: lần mở phiên đăng nhập gần nhất (mật khẩu, Google, xác minh email), để admin biết ai còn dùng.
-- 3. admin_user_actions: nhật ký thao tác của admin lên tài khoản. Giữ cả khi admin hoặc người dùng bị xóa
--    (khóa ngoại SET NULL + chép sẵn email), để luôn trả lời được "ai đã làm gì, lúc nào".

ALTER TABLE users
    ADD COLUMN locked_at     TIMESTAMPTZ,
    ADD COLUMN locked_reason VARCHAR(300),
    ADD COLUMN locked_by     BIGINT REFERENCES users (id) ON DELETE SET NULL,
    ADD COLUMN last_login_at TIMESTAMPTZ,
    ADD CONSTRAINT chk_users_lock CHECK (
        (locked_at IS NULL AND locked_reason IS NULL) OR
        (locked_at IS NOT NULL AND locked_reason IS NOT NULL)
    );

-- Danh sách mặc định: mới nhất trước; lọc "đang khóa" quét ít dòng nhờ index một phần.
CREATE INDEX idx_users_created_at ON users (created_at DESC);
CREATE INDEX idx_users_locked ON users (locked_at) WHERE locked_at IS NOT NULL;

CREATE TABLE admin_user_actions (
    id             BIGSERIAL PRIMARY KEY,
    admin_id       BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    admin_email    VARCHAR(255) NOT NULL,
    target_user_id BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    target_email   VARCHAR(255) NOT NULL,
    action         VARCHAR(30)  NOT NULL CHECK (action IN ('LOCK', 'UNLOCK', 'LOGOUT_ALL', 'CHANGE_ROLE', 'DELETE')),
    detail         VARCHAR(300),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Trang chi tiết: "các thao tác lên người này, mới nhất trước".
CREATE INDEX idx_admin_user_actions_target ON admin_user_actions (target_user_id, created_at DESC);
