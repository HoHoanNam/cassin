-- [THÊM] Luyện nghe: bài nghe (audio + kịch bản) → câu hỏi (MCQ / BLANK); lượt nộp → câu trả lời.
--
-- Hai loại bài (cột kind):
--   CLIP  : nghe nhanh, ngữ cảnh riêng, ĐÚNG 1 câu hỏi, audio ≤ 30 giây, file ≤ 256 KB
--   TOPIC : nghe theo chủ đề IELTS, ĐÚNG 5 câu hỏi, audio 60–120 giây, file ≤ 1 MB
-- Số câu và giới hạn audio kiểm trong Java (ListeningRules) để báo lỗi dễ hiểu; CHECK dưới đây là lưới an toàn.
--
-- Audio KHÔNG nằm trong DB: lưu trên Cloudinary (hoặc ổ đĩa khi chạy máy dev), DB giữ link + public_id để xóa.
-- Giữ lịch sử giống V17: bài đã có người nộp thì KHÔNG xóa được (khóa ngoại NO ACTION), chỉ lưu trữ (ARCHIVED).

CREATE TABLE listening_exercises (
    id              BIGSERIAL PRIMARY KEY,
    -- Mã ổn định của dataset ("b1-c07"), để script nạp chạy lại nhiều lần không tạo trùng. Bài admin tự tạo có thể để trống.
    slug            VARCHAR(40)  UNIQUE,
    kind            VARCHAR(10)  NOT NULL CHECK (kind IN ('CLIP', 'TOPIC')),
    level           VARCHAR(2)   NOT NULL CHECK (level IN ('A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
    title           VARCHAR(150) NOT NULL,
    -- Chủ đề IELTS ("Health"), bắt buộc với TOPIC.
    topic           VARCHAR(60),
    status          VARCHAR(20)  NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    audio_url       VARCHAR(500) NOT NULL,
    -- Cloudinary public_id (hoặc tên file khi lưu ổ đĩa), để xóa file khi xóa bài.
    audio_key       VARCHAR(200) NOT NULL,
    -- Tính ở backend từ chính file MP3 (Mp3Info), không tin số client gửi.
    audio_seconds   NUMERIC(5,1) NOT NULL CHECK (audio_seconds > 0),
    audio_bytes     INTEGER      NOT NULL CHECK (audio_bytes > 0),
    created_by      BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at    TIMESTAMPTZ,

    CONSTRAINT chk_listening_topic CHECK (kind = 'CLIP' OR topic IS NOT NULL),
    CONSTRAINT chk_listening_audio_limits CHECK (
        (kind = 'CLIP'  AND audio_seconds <= 30 AND audio_bytes <= 262144) OR
        (kind = 'TOPIC' AND audio_seconds BETWEEN 60 AND 120 AND audio_bytes <= 1048576)
    ),
    CONSTRAINT chk_listening_published_at CHECK (
        (status = 'DRAFT' AND published_at IS NULL) OR
        (status <> 'DRAFT' AND published_at IS NOT NULL)
    )
);

-- Danh sách cho học viên: WHERE status = 'PUBLISHED' [AND level = ?] ORDER BY kind, level, slug.
CREATE INDEX idx_listening_status_level ON listening_exercises (status, level);

-- Kịch bản (transcript), hiện cho học viên SAU khi nộp. speaker = tên hiển thị ("Receptionist").
CREATE TABLE listening_script_lines (
    exercise_id BIGINT      NOT NULL REFERENCES listening_exercises (id) ON DELETE CASCADE,
    position    INTEGER     NOT NULL CHECK (position >= 0),
    speaker     VARCHAR(40) NOT NULL,
    text        TEXT        NOT NULL,
    PRIMARY KEY (exercise_id, position)
);

CREATE TABLE listening_questions (
    id            BIGSERIAL PRIMARY KEY,
    exercise_id   BIGINT      NOT NULL REFERENCES listening_exercises (id) ON DELETE CASCADE,
    position      INTEGER     NOT NULL CHECK (position BETWEEN 0 AND 4),
    question_type VARCHAR(10) NOT NULL CHECK (question_type IN ('MCQ', 'BLANK')),
    prompt        TEXT        NOT NULL,
    -- Câu NGUYÊN VĂN trong kịch bản chứa đáp án (Java kiểm tra). FE tô sáng trong transcript sau khi nộp.
    evidence      TEXT        NOT NULL,
    explanation   TEXT        NOT NULL,
    -- Chỉ BLANK, cùng luật với reading_questions (V17).
    answer_kind   VARCHAR(20) CHECK (answer_kind IN ('WORDS', 'NUMBER', 'WORDS_AND_OR_NUMBER')),
    max_words     INTEGER     CHECK (max_words BETWEEN 1 AND 3),

    CONSTRAINT uq_listening_questions_position UNIQUE (exercise_id, position),
    CONSTRAINT chk_listening_questions_type_columns CHECK (
        (question_type = 'MCQ' AND answer_kind IS NULL AND max_words IS NULL) OR
        (question_type = 'BLANK' AND answer_kind IS NOT NULL AND
            ((answer_kind = 'NUMBER' AND max_words IS NULL) OR (answer_kind <> 'NUMBER' AND max_words IS NOT NULL)))
    )
);

-- Chỉ MCQ: 3–4 lựa chọn (IELTS listening thường 3: A, B, C). "Đúng 1 đáp án đúng" kiểm trong Java.
CREATE TABLE listening_options (
    question_id BIGINT       NOT NULL REFERENCES listening_questions (id) ON DELETE CASCADE,
    position    INTEGER      NOT NULL CHECK (position BETWEEN 0 AND 3),
    content     VARCHAR(255) NOT NULL,
    is_correct  BOOLEAN      NOT NULL,
    PRIMARY KEY (question_id, position)
);

-- Chỉ BLANK: các đáp án được chấp nhận.
CREATE TABLE listening_blank_answers (
    question_id BIGINT       NOT NULL REFERENCES listening_questions (id) ON DELETE CASCADE,
    position    INTEGER      NOT NULL CHECK (position BETWEEN 0 AND 4),
    answer      VARCHAR(100) NOT NULL,
    PRIMARY KEY (question_id, position)
);

-- Một lần nộp = một dòng. Nghe không có "lượt đang làm dở" như đọc: nghe xong, trả lời, nộp một lần.
CREATE TABLE listening_attempts (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    -- Không ON DELETE: chặn xóa bài đã có người nộp.
    exercise_id  BIGINT      NOT NULL REFERENCES listening_exercises (id),
    score        INTEGER     NOT NULL CHECK (score >= 0),
    total        INTEGER     NOT NULL CHECK (total BETWEEN 1 AND 5),
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_listening_attempts_score CHECK (score <= total)
);

CREATE INDEX idx_listening_attempts_user_exercise ON listening_attempts (user_id, exercise_id);
CREATE INDEX idx_listening_attempts_exercise      ON listening_attempts (exercise_id);

-- Câu trả lời của từng câu (để xem lại kết quả).
CREATE TABLE listening_attempt_answers (
    attempt_id      BIGINT       NOT NULL REFERENCES listening_attempts (id) ON DELETE CASCADE,
    position        INTEGER      NOT NULL CHECK (position BETWEEN 0 AND 4),
    question_id     BIGINT       NOT NULL REFERENCES listening_questions (id) ON DELETE CASCADE,
    -- MCQ: vị trí lựa chọn đã chọn; BLANK: chữ đã gõ. Bỏ trống thì cả hai NULL.
    choice          INTEGER      CHECK (choice BETWEEN 0 AND 3),
    text_answer     VARCHAR(200),
    correct         BOOLEAN      NOT NULL,
    rejected_reason VARCHAR(30),
    PRIMARY KEY (attempt_id, position)
);
