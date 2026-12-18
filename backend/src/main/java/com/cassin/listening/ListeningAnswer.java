package com.cassin.listening;

import com.cassin.passage.RejectedReason;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** [THÊM] Câu trả lời của một câu trong lượt nộp. */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ListeningAnswer {
  @Column(name = "question_id", nullable = false)
  private Long questionId;

  @Column(name = "choice")
  private Integer choice;

  @Column(name = "text_answer", length = 200)
  private String textAnswer;

  @Column(name = "correct", nullable = false)
  private boolean correct;

  @Enumerated(EnumType.STRING)
  @Column(name = "rejected_reason", length = 30)
  private RejectedReason rejectedReason;

  ListeningAnswer(Long questionId, Integer choice, String textAnswer, ListeningQuestion.Outcome outcome) {
    this.questionId = questionId;
    this.choice = choice;
    this.textAnswer = textAnswer;
    this.correct = outcome.correct();
    this.rejectedReason = outcome.rejectedReason();
  }
}
