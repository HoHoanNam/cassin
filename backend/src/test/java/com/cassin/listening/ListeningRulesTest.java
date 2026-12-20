package com.cassin.listening;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** [THÊM] Giới hạn audio: CLIP ≤ 30 giây / 256 KB, TOPIC 60–120 giây / 1 MB. */
class ListeningRulesTest {

  @Test
  @DisplayName("Bài nghe nhanh: tối đa 30 giây, 256 KB")
  void clip() {
    assertThat(ListeningRules.checkAudio(ListeningKind.CLIP, 30.0, 180_000)).isNull();
    assertThat(ListeningRules.checkAudio(ListeningKind.CLIP, 30.1, 180_000)).contains("30 giây");
    assertThat(ListeningRules.checkAudio(ListeningKind.CLIP, 10, 256 * 1024 + 1)).contains("256 KB");
  }

  @Test
  @DisplayName("Bài theo chủ đề: 60–120 giây, tối đa 1 MB")
  void topic() {
    assertThat(ListeningRules.checkAudio(ListeningKind.TOPIC, 60, 400_000)).isNull();
    assertThat(ListeningRules.checkAudio(ListeningKind.TOPIC, 120, 1024 * 1024)).isNull();
    assertThat(ListeningRules.checkAudio(ListeningKind.TOPIC, 59.9, 400_000)).contains("60–120");
    assertThat(ListeningRules.checkAudio(ListeningKind.TOPIC, 121, 400_000)).contains("60–120");
    assertThat(ListeningRules.checkAudio(ListeningKind.TOPIC, 90, 1024 * 1024 + 1)).contains("1024 KB");
  }

  @Test
  @DisplayName("Số câu hỏi theo loại bài")
  void questionCount() {
    assertThat(ListeningRules.questionCount(ListeningKind.CLIP)).isEqualTo(1);
    assertThat(ListeningRules.questionCount(ListeningKind.TOPIC)).isEqualTo(5);
  }
}
