package com.cassin.badge.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.cassin.badge.BadgeAwardService;
import com.cassin.badge.event.BadgeTrigger;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Consumer của badge.queue: nhận sự kiện học tập → xét huy hiệu. Thay BadgeEventListener khi bật RabbitMQ.
 *
 * Tham số kiểu interface BadgeTrigger: converter không suy ra được class từ interface nên đọc header __TypeId__
 * (RabbitTemplate tự gắn tên class thật lúc gửi) → nhận đúng QuizSubmittedEvent, ReviewAnsweredEvent...
 *
 * KHÔNG try/catch như bản @Async: để lỗi ném ra thì Spring mới
 *   1. thử lại (spring.rabbitmq.listener.simple.retry, 3 lần tổng cộng, cách 1s rồi 2s),
 *   2. hết lượt thì từ chối, không đẩy lại queue (default-requeue-rejected=false) → RabbitMQ chuyển sang badge.dlq.
 * Không lỗi thì Spring tự ack → RabbitMQ xóa message.
 *
 * Xử lý trùng an toàn: một message có thể tới 2 lần (app tắt sau khi cấp huy hiệu nhưng trước khi kịp ack).
 * BadgeAwardService bỏ qua cấp đã có + INSERT "on conflict do nothing" → lần 2 không cấp trùng.
 *
 * concurrency 2-4: tương đương thread pool badge cũ (AsyncConfig).
 */
@Component
@ConditionalOnProperty(name = BadgeRabbitConfig.ENABLED, havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class BadgeQueueListener {
  private final BadgeAwardService awardService;

  @RabbitListener(queues = BadgeRabbitConfig.BADGE_QUEUE, concurrency = "2-4")
  public void on(BadgeTrigger event) {
    log.debug("Nhận sự kiện huy hiệu {}", event);
    awardService.evaluate(event);
  }
}
