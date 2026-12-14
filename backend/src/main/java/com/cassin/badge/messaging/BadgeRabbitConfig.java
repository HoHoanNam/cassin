package com.cassin.badge.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * [THÊM] Khai báo hạ tầng RabbitMQ cho huy hiệu (xem backend/docs/rabbitmq.md).
 *
 *   cassin.events (topic)  ──activity.#──▶  badge.queue  ──lỗi sau retry──▶  cassin.dlx  ──▶  badge.dlq
 *
 * Spring tự tạo exchange / queue / binding trên RabbitMQ lúc kết nối lần đầu (RabbitAdmin), không cần tạo tay.
 * Chỉ bật khi cassin.messaging.rabbit.enabled=true. Tắt thì huy hiệu chạy như cũ bằng @Async (BadgeEventListener).
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = BadgeRabbitConfig.ENABLED, havingValue = "true")
public class BadgeRabbitConfig {
  public static final String ENABLED = "cassin.messaging.rabbit.enabled";

  /** Exchange chung cho mọi sự kiện "người học vừa làm gì đó". Module khác về sau bind thêm queue của mình. */
  public static final String EVENTS_EXCHANGE = "cassin.events";
  /** Mọi routing key bắt đầu bằng activity. (xem BadgeTriggerPublisher.routingKey). */
  public static final String ACTIVITY_PATTERN = "activity.#";

  public static final String BADGE_QUEUE = "badge.queue";
  public static final String DEAD_LETTER_EXCHANGE = "cassin.dlx";
  public static final String BADGE_DLQ = "badge.dlq";

  /**
   * Chỉ đọc JSON thành class thuộc các package này (đọc header __TypeId__). Spring AMQP so khớp CHÍNH XÁC tên package,
   * không hỗ trợ "com.cassin.*" → thêm loại sự kiện ở package mới thì phải thêm package vào đây, nếu không message
   * bị từ chối và rơi vào badge.dlq (log ghi rõ "not in the trusted packages").
   */
  static final String[] TRUSTED_PACKAGES = {
      "com.cassin.quiz", // QuizSubmittedEvent
      "com.cassin.practice", // ReviewAnsweredEvent
      "com.cassin.passage", // ReadingSubmittedEvent
      "com.cassin.vocab", // WordsAddedEvent
      "com.cassin.report", // ReportResolvedEvent
      "com.cassin.badge" // sự kiện giả trong test
  };

  @Bean
  TopicExchange eventsExchange() {
    return new TopicExchange(EVENTS_EXCHANGE); // durable: RabbitMQ khởi động lại vẫn còn
  }

  @Bean
  DirectExchange deadLetterExchange() {
    return new DirectExchange(DEAD_LETTER_EXCHANGE);
  }

  /** durable + message persistent (mặc định của RabbitTemplate): tắt app, khởi động lại RabbitMQ vẫn không mất sự kiện. */
  @Bean
  Queue badgeQueue() {
    return QueueBuilder.durable(BADGE_QUEUE)
        .deadLetterExchange(DEAD_LETTER_EXCHANGE)
        .deadLetterRoutingKey(BADGE_QUEUE)
        .build();
  }

  /** Message xét huy hiệu lỗi hẳn (hết lượt retry) nằm đây để xem lại trên giao diện quản trị, không bị mất. */
  @Bean
  Queue badgeDeadLetterQueue() {
    return QueueBuilder.durable(BADGE_DLQ).build();
  }

  @Bean
  Binding badgeActivityBinding() {
    return BindingBuilder.bind(badgeQueue()).to(eventsExchange()).with(ACTIVITY_PATTERN);
  }

  @Bean
  Binding badgeDeadLetterBinding() {
    return BindingBuilder.bind(badgeDeadLetterQueue()).to(deadLetterExchange()).with(BADGE_QUEUE);
  }

  /**
   * Gửi / nhận JSON thay vì Java serialization. Dựa trên JsonMapper của Spring Boot (cùng module, cùng định dạng ngày giờ
   * với REST API). Spring Boot tự gắn bean này vào RabbitTemplate và @RabbitListener.
   *
   * Tắt FAIL_ON_UNKNOWN_PROPERTIES: record như QuizSubmittedEvent có thêm isPerfect() nên JSON gửi đi có thể kèm
   * "perfect": true; lúc đọc lại, trường không có trong record phải được bỏ qua chứ không làm message lỗi.
   * Jackson 3 mặc định đã tắt, ghi rõ ở đây để không phụ thuộc vào mặc định hay cấu hình spring.jackson.*.
   */
  @Bean
  MessageConverter rabbitMessageConverter(JsonMapper jsonMapper) {
    JsonMapper lenient = jsonMapper.rebuild().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
    return new JacksonJsonMessageConverter(lenient, TRUSTED_PACKAGES);
  }
}
