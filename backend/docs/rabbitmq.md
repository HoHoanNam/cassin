# RabbitMQ cho huy hiệu

Từ nhánh này, sự kiện học tập (nộp quiz, ôn thẻ, nộp bài đọc, thêm từ, báo lỗi được duyệt) không còn được xét huy hiệu bằng `@Async` trong bộ nhớ nữa. Sự kiện được gửi sang RabbitMQ, nằm trong một queue bền, rồi module huy hiệu lấy ra xử lý.

## Luồng chạy

```mermaid
flowchart LR
    S["QuizService, PassageService,<br/>ReviewService, PracticeService,<br/>WordService, AdminReportService"] -->|publishEvent| P[BadgeTriggerPublisher<br/>AFTER_COMMIT]
    P -->|"activity.quiz.quiz-submitted<br/>activity.practice.review-answered ..."| X{{cassin.events<br/>topic exchange}}
    X -->|"activity.#"| Q[(badge.queue)]
    Q --> L[BadgeQueueListener] --> A[BadgeAwardService]
    Q -.->|"lỗi sau 3 lần thử"| D{{cassin.dlx}} --> DLQ[(badge.dlq)]
```

1. Service phát sự kiện như cũ (`publisher.publishEvent(new QuizSubmittedEvent(...))`). Không service nào phải sửa.
2. `BadgeTriggerPublisher` nghe mọi `BadgeTrigger` **sau khi transaction commit**, rồi gửi JSON sang exchange `cassin.events`. Routing key được sinh từ tên class: `activity.<module>.<sự-kiện>`.
3. `badge.queue` bind với mẫu `activity.#`, nên nhận mọi sự kiện học tập.
4. `BadgeQueueListener` nhận message (2–4 consumer song song), gọi `BadgeAwardService.evaluate`. Xong thì Spring ack và RabbitMQ xóa message.
5. Nếu lỗi: thử lại tổng cộng 3 lần (cách 1s, rồi 2s). Vẫn lỗi thì message bị từ chối và chuyển sang `badge.dlq` để xem lại, không bị mất.

## So với bản `@Async` cũ

| | `@Async` (cũ) | RabbitMQ (mới) |
|---|---|---|
| Tắt app khi còn sự kiện chưa xét | Mất (hàng đợi nằm trong RAM) | Còn trong `badge.queue`, chạy lại app là xét tiếp |
| Hàng đợi đầy | Bỏ sự kiện, chỉ ghi log | Queue trên đĩa, không giới hạn 500 |
| Lỗi khi xét | Ghi log rồi bỏ qua | Tự thử lại, hết lượt thì vào `badge.dlq` |
| Xem đang có gì trong hàng đợi | Không xem được | Giao diện quản trị http://localhost:15672 |
| Chạy nhiều instance backend | Mỗi instance tự xét phần của mình | Các instance chia nhau một queue chung |
| Thêm nơi nghe mới (thống kê, email...) | Sửa listener hoặc thêm `@EventListener` | Tạo queue mới, bind vào `cassin.events`, không sửa code cũ |

## Bật / tắt

| Biến môi trường | Mặc định | Ý nghĩa |
|---|---|---|
| `RABBIT_ENABLED` | `true` | `false`: quay về đường `@Async` cũ (`BadgeEventListener`), không cần RabbitMQ |
| `RABBIT_HOST` / `RABBIT_PORT` | `localhost` / `5672` | Địa chỉ RabbitMQ |
| `RABBIT_USERNAME` / `RABBIT_PASSWORD` | `cassin` / `cassin` | Khớp với `docker-compose.yml` |

Chỉ một trong hai đường được bật (`@ConditionalOnProperty`), nên không bao giờ xét huy hiệu hai lần.

Integration test mặc định tắt RabbitMQ (`application-it.yml`). Riêng `RabbitBadgeIT` bật lại và chạy RabbitMQ thật bằng Testcontainers.

## Các file

| File | Vai trò |
|---|---|
| `badge/messaging/BadgeRabbitConfig.java` | Khai báo exchange, queue, binding, dead-letter, JSON converter |
| `badge/messaging/BadgeTriggerPublisher.java` | Spring event → RabbitMQ, sau commit |
| `badge/messaging/BadgeQueueListener.java` | Consumer của `badge.queue` |
| `badge/BadgeEventListener.java` | Đường `@Async` cũ, giờ chỉ chạy khi tắt RabbitMQ |
| `docker-compose.yml` (gốc repo) | RabbitMQ 4 kèm giao diện quản trị |

## Thử bằng tay

1. `docker compose up -d rabbitmq`, rồi chạy backend.
2. Mở http://localhost:15672 (cassin / cassin), vào tab **Queues** sẽ thấy `badge.queue` và `badge.dlq`.
3. Thử tính bền: tạm đặt `spring.rabbitmq.listener.simple.auto-startup: false`, làm vài bài quiz, rồi thấy message nằm chờ trong `badge.queue` (cột Ready). Bỏ dòng đó, chạy lại backend: message được xử lý hết, huy hiệu được cấp.
4. Thử DLQ: tạm cho `BadgeAwardService.evaluate` ném exception, nộp một bài. Log báo lỗi 3 lần, sau đó message nằm trong `badge.dlq`.

## Giới hạn đã biết

- **RabbitMQ sập đúng lúc gửi** thì sự kiện đó mất (publisher chỉ ghi log để không làm hỏng request của người học). Cách khắc phục đầy đủ là mẫu *Transactional Outbox*: ghi sự kiện vào một bảng trong cùng transaction, rồi job đẩy dần sang RabbitMQ.
- **Message có thể đến hai lần** (app tắt sau khi cấp huy hiệu nhưng trước khi ack). Trường hợp này an toàn vì `BadgeAwardService` bỏ qua cấp đã có và INSERT dùng `on conflict do nothing`.
- **Trusted packages so khớp chính xác tên package.** Thêm loại sự kiện ở package mới thì phải thêm package đó vào `BadgeRabbitConfig.TRUSTED_PACKAGES`, nếu không message sẽ vào `badge.dlq`. `BadgeTriggerPublisherTest` sẽ báo nếu quên với các sự kiện hiện có.

## Câu hỏi ôn tập

1. Vì sao publisher dùng `AFTER_COMMIT` mà không gửi ngay trong `@Transactional`?
2. Vì sao `BadgeQueueListener` không bọc `try/catch` như `BadgeEventListener`?
3. `default-requeue-rejected: false` thiếu thì chuyện gì xảy ra khi có một message luôn lỗi?
4. Muốn thêm module "thống kê ngữ pháp" chỉ nghe sự kiện quiz thì cần tạo gì và bind với mẫu nào?
