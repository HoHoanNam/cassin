# Luyện nghe

Học viên nghe một đoạn audio (hội thoại, thông báo, bài giảng) rồi trả lời câu hỏi theo dạng đề IELTS.
Nộp xong xem được đáp án, giải thích tiếng Việt và **kịch bản** có tô câu chứa đáp án.

## 1. Hai loại bài

| Loại | Tên trên giao diện | Số câu | Độ dài audio | File tối đa | Dataset |
|---|---|---|---|---|---|
| `CLIP` | Nghe nhanh | 1 | ≤ 30 giây | 256 KB | 20 bài mỗi trình độ (120 bài) |
| `TOPIC` | Theo chủ đề IELTS | 5 | 60–120 giây | 1 MB | 12 bài, một bài cho mỗi chủ đề của bộ từ IELTS |

**Định dạng audio chuẩn: MP3 mono, 24 kHz, 48 kbps** (≈ 6 KB mỗi giây → bài 30 giây ≈ 180 KB, bài 2 phút ≈ 720 KB).
Giới hạn file có dư để admin tải file tự thu (bitrate cao hơn một chút) vẫn qua.

Chủ đề theo trình độ:

| Trình độ | Chủ đề |
|---|---|
| A1 | Family & Society · Travel & Tourism |
| A2 | Health · Education |
| B1 | Work & Career · Environment |
| B2 | Technology · Media & Advertising |
| C1 | Urbanisation · Economy & Globalisation |
| C2 | Crime & Law · Science & Research |

Câu hỏi có 2 dạng: **MCQ** (3–4 lựa chọn, thường A/B/C như IELTS) và **BLANK** (điền từ, cùng luật chấm với đọc hiểu:
`ONE WORD ONLY`, `A NUMBER`, `NO MORE THAN TWO WORDS AND/OR A NUMBER`…).

## 2. Luồng

```mermaid
sequenceDiagram
  participant FE as Angular
  participant BE as Spring Boot
  participant CDN as Cloudinary
  FE->>BE: GET /api/listening (danh sách + điểm cao nhất của tôi)
  FE->>BE: GET /api/listening/{id} (audioUrl + câu hỏi, KHÔNG có đáp án / kịch bản)
  FE->>CDN: <audio src=audioUrl> (phát, tua, đổi tốc độ)
  FE->>BE: POST /api/listening/{id}/submit
  BE-->>FE: điểm, đáp án, giải thích, kịch bản, nextId (bài tiếp theo)
```

- Nghe không có "lượt đang làm dở" như đọc hiểu: nộp = tạo một lượt và chấm luôn. Nộp lại bao nhiêu lần cũng được; danh sách hiện điểm cao nhất.
- `nextId`: bài kế tiếp cùng trình độ và cùng loại → nút **Bài tiếp theo** để nghe liền mạch.

## 3. Backend (`com.cassin.listening`)

| Thành phần | Vai trò |
|---|---|
| `V21__create_listening.sql` | 7 bảng: bài, kịch bản, câu hỏi, lựa chọn, đáp án điền từ, lượt nộp, câu trả lời. CHECK giới hạn audio theo loại bài |
| `ListeningExercise` | Aggregate root: đúng số câu theo loại, câu bằng chứng phải có NGUYÊN VĂN trong kịch bản, audio đúng giới hạn |
| `ListeningRules` | Bảng giới hạn ở mục 1 (Java thuần, có unit test) |
| `audio/Mp3Info` | Đọc độ dài thật từ byte của file MP3 (thẻ Xing/Info hoặc tính theo bitrate). Không tin số client gửi |
| `audio/CloudinaryAudioStorage` | Lưu audio trên Cloudinary (`resource_type = video`, thư mục `cassin/listening` qua `asset_folder`) khi có `CLOUDINARY_URL`. File tải lên trước khi có `asset_folder`: chạy `node scripts/cloudinary-organize.mjs` một lần |
| `audio/LocalAudioStorage` | Chưa có `CLOUDINARY_URL` (máy dev, test): ghi vào `data/listening-audio/`, phát qua `/media/listening/**` (công khai, vì thẻ `<audio>` không gửi được token) |

API:

| Ai | Endpoint |
|---|---|
| Học viên | `GET /api/listening?level=&kind=` · `GET /api/listening/{id}` · `POST /api/listening/{id}/submit` · `GET /api/listening/attempts/{attemptId}` |
| Admin | `GET /api/admin/listening?status=&level=&kind=` · `GET /api/admin/listening/{id}` · `POST /api/admin/listening` (multipart: `data` JSON + `audio` MP3) · `PATCH /{id}/publish` · `PATCH /{id}/archive` · `DELETE /{id}` |

Mã lỗi: `LISTENING_NOT_FOUND` (404), `INVALID_ANSWER` / `INVALID_LISTENING` (400), `LISTENING_SLUG_EXISTS` / `LISTENING_LOCKED` (409, bài đã có người nộp thì chỉ lưu trữ được), `AUDIO_UPLOAD_FAILED` (502).

Tạo bài: kiểm nội dung → đọc MP3 → tải audio lên → lưu DB. Không giữ transaction trong lúc upload; lưu DB lỗi thì xóa file vừa tải.

## 4. Frontend

| Trang | Đường dẫn |
|---|---|
| Danh sách (theo chủ đề + nghe nhanh theo trình độ, thanh tiến độ "đã làm x/20") | `/listening` |
| Làm bài + kết quả ngay trên trang (chế độ tập trung) | `/listening/:exerciseId` |
| Quản trị: danh sách, thêm bài, xem / publish / lưu trữ / xóa | `/admin/listening`, `/admin/listening/:id` |

Trình phát (`shared/listening/audio-player`): phát / dừng, tua, lùi 5 giây, tốc độ 0.75× / 1× / 1.25×, phím Space và ←. Dính dưới thanh trên cùng khi cuộn xuống câu hỏi.

## 5. Dataset + sinh audio + nạp

```
dataset/listening/
  A1.json … C2.json            { level, clips: [20], sets: [2] }
  audio/<LEVEL>/<id>.mp3        do script sinh
```

Mỗi bài: `id` (`b1-c07`, `b1-t01`), `title`, `topic` (bài theo chủ đề), `speakers` (tên hiển thị), `script` (từng câu: vai `W1 W2 M1 M2 N` + lời thoại),
`question` (clip) hoặc `questions` (5 câu), và `audio` (script sinh tự ghi vào).

**Bước 1: sinh audio** bằng [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M) (Apache-2.0), chạy offline trên CPU:

```bash
pip install kokoro-onnx lameenc
python scripts/generate-listening-audio.py          # lần đầu tải model (~330 MB) + giọng từ huggingface.co
python scripts/generate-listening-audio.py --check  # kiểm lại giới hạn
```

- Mỗi vai một giọng; bài chẵn giọng Mỹ, bài lẻ giọng Anh (IELTS dùng cả hai).
- Tốc độ đọc theo trình độ: A1 0.85 · A2 0.9 · B1 0.95 · B2–C2 1.0. Bài vượt giới hạn tự chỉnh tốc độ (0.8–1.15) rồi đọc lại.
- Đánh vần trong kịch bản (`D-A-L-T-O-N`) được đổi thành `D, A, L, T, O, N` trước khi đọc để giọng đọc từng chữ rõ ràng; kịch bản hiển thị giữ nguyên.
- Chạy lại chỉ sinh bài còn thiếu; `--force --only a1-c01` để sinh lại một bài.

**Bước 2: nạp** (backend đang chạy, tài khoản admin; có `CLOUDINARY_URL` thì audio lên Cloudinary):

```bash
node scripts/load-dataset.mjs --only listening --dry-run
node scripts/load-dataset.mjs --only listening --email <admin> --password <mật khẩu>
```

Khớp theo `id` của bài: đã có thì bỏ qua, chạy lại nhiều lần an toàn. Bài chưa có audio thì bỏ qua kèm nhắc.
