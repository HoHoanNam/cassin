package com.cassin.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/**
 * [THÊM] Một RabbitMQ thật trong Docker cho RabbitBadgeIT. Giống PostgresContainerConfig:
 * container là bean, @ServiceConnection tự điền spring.rabbitmq.host/port/username/password.
 * Chỉ RabbitBadgeIT import lớp này → các IT khác không phải khởi động RabbitMQ.
 */
@TestConfiguration(proxyBeanMethods = false)
public class RabbitContainerConfig {

  @Bean
  @ServiceConnection
  RabbitMQContainer rabbitmq() {
    return new RabbitMQContainer("rabbitmq:4-alpine");
  }
}
