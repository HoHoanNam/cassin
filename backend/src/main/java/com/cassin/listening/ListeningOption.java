package com.cassin.listening;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** [THÊM] Một lựa chọn của câu MCQ. Thuộc hẳn về câu hỏi → @Embeddable, học viên chọn theo VỊ TRÍ (0, 1, 2...). */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ListeningOption {
  @Column(name = "content", nullable = false, length = 255)
  private String content;

  @Column(name = "is_correct", nullable = false)
  private boolean correct;

  public ListeningOption(String content, boolean correct) {
    this.content = content;
    this.correct = correct;
  }
}
