package com.cassin.listening;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** [THÊM] Một câu trong kịch bản: ai nói + nói gì. Hiện cho học viên sau khi nộp bài. */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ScriptLine {
  public static final int MAX_SPEAKER = 40;
  public static final int MAX_TEXT = 1000;

  @Column(name = "speaker", nullable = false, length = MAX_SPEAKER)
  private String speaker;

  @Column(name = "text", nullable = false, columnDefinition = "TEXT")
  private String text;

  public ScriptLine(String speaker, String text) {
    this.speaker = speaker;
    this.text = text;
  }
}
