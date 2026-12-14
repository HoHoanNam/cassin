package com.cassin.badge.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.cassin.passage.ReadingSubmittedEvent;
import com.cassin.practice.PracticeMode;
import com.cassin.practice.ReviewAnsweredEvent;
import com.cassin.quiz.QuizSubmittedEvent;
import com.cassin.report.ReportResolvedEvent;
import com.cassin.vocab.WordsAddedEvent;

/** [THÊM] Routing key sinh từ tên class: activity.<module>.<tên sự kiện kebab>, khớp binding "activity.#". */
class BadgeTriggerPublisherTest {

  @Test
  @DisplayName("Mỗi sự kiện huy hiệu có routing key activity.<module>.<sự kiện>")
  void routingKeys() {
    assertThat(BadgeTriggerPublisher.routingKey(new QuizSubmittedEvent(1L, 2L, 3, 3)))
        .isEqualTo("activity.quiz.quiz-submitted");
    assertThat(BadgeTriggerPublisher.routingKey(new ReviewAnsweredEvent(1L, PracticeMode.FLASHCARD, true)))
        .isEqualTo("activity.practice.review-answered");
    assertThat(BadgeTriggerPublisher.routingKey(new ReadingSubmittedEvent(1L, 2L, 5, 5, 5)))
        .isEqualTo("activity.passage.reading-submitted");
    assertThat(BadgeTriggerPublisher.routingKey(new WordsAddedEvent(1L, 10)))
        .isEqualTo("activity.vocab.words-added");
    assertThat(BadgeTriggerPublisher.routingKey(new ReportResolvedEvent(1L, 2L)))
        .isEqualTo("activity.report.report-resolved");
  }

  @Test
  @DisplayName("Mọi package có sự kiện huy hiệu đều nằm trong trusted packages của converter")
  void eventPackagesAreTrusted() {
    assertThat(BadgeRabbitConfig.TRUSTED_PACKAGES).contains(
        QuizSubmittedEvent.class.getPackageName(),
        ReviewAnsweredEvent.class.getPackageName(),
        ReadingSubmittedEvent.class.getPackageName(),
        WordsAddedEvent.class.getPackageName(),
        ReportResolvedEvent.class.getPackageName());
  }
}
