package com.cassin.badge.messaging;

import java.util.Locale;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.cassin.badge.event.BadgeTrigger;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Cầu nối Spring event → RabbitMQ. Thay cho phần @Async của BadgeEventListener khi bật RabbitMQ.
 *
 * Các service (QuizService, PassageService...) KHÔNG đổi gì: vẫn publisher.publishEvent(new ...Event(...)).
 * Lớp này nghe mọi BadgeTrigger rồi gửi sang exchange cassin.events.
 *
 *   AFTER_COMMIT      : chỉ gửi khi hành động học tập đã lưu thật. Gửi trong transaction mà sau đó rollback
 *                       thì module huy hiệu sẽ xét một bài làm không tồn tại.
 *   fallbackExecution : sự kiện phát ngoài transaction (hiếm) vẫn được gửi.
 *   try/catch         : RabbitMQ sập thì chỉ ghi log, không làm hỏng request của người học (DB đã commit rồi).
 *                       Giới hạn đã biết: sự kiện đó mất (xem "Giới hạn" trong backend/docs/rabbitmq.md).
 */
@Component
@ConditionalOnProperty(name = BadgeRabbitConfig.ENABLED, havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class BadgeTriggerPublisher {
  private final RabbitTemplate rabbitTemplate;

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void on(BadgeTrigger event) {
    String routingKey = routingKey(event);
    try {
      rabbitTemplate.convertAndSend(BadgeRabbitConfig.EVENTS_EXCHANGE, routingKey, event);
    } catch (AmqpException ex) {
      log.error("Không gửi được sự kiện {} sang RabbitMQ ({})", event, routingKey, ex);
    }
  }

  /**
   * activity.<module>.<tên sự kiện dạng kebab, bỏ đuôi Event>, lấy từ chính class nên thêm sự kiện mới không phải sửa ở đây:
   *
   *   com.cassin.quiz.QuizSubmittedEvent        → activity.quiz.quiz-submitted
   *   com.cassin.practice.ReviewAnsweredEvent   → activity.practice.review-answered
   *   com.cassin.report.ReportResolvedEvent     → activity.report.report-resolved
   *
   * Queue khác về sau có thể chỉ nghe một phần, vd thống kê ngữ pháp bind "activity.quiz.*".
   */
  static String routingKey(BadgeTrigger event) {
    Class<?> type = event.getClass();
    String pkg = type.getPackageName();
    String module = pkg.substring(pkg.lastIndexOf('.') + 1);
    String name = type.getSimpleName().replaceFirst("Event$", "");
    String kebab = name.replaceAll("([a-z0-9])([A-Z])", "$1-$2").toLowerCase(Locale.ROOT);
    return "activity." + module + "." + kebab;
  }
}
