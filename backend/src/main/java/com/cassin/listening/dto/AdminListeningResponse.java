package com.cassin.listening.dto;

import java.time.Instant;
import java.util.List;

import com.cassin.grammar.CefrLevel;
import com.cassin.listening.ListeningKind;
import com.cassin.listening.ListeningQuestionType;
import com.cassin.listening.ListeningStatus;
import com.cassin.passage.AnswerKind;

/** [THÊM] Chi tiết bài nghe cho admin: đủ kịch bản, đáp án, giải thích. */
public record AdminListeningResponse(Long id, String slug, ListeningKind kind, CefrLevel level, String title,
    String topic, ListeningStatus status, String audioUrl, double durationSeconds, int audioBytes, long attempts,
    Instant createdAt, Instant publishedAt, List<ListeningResult.ScriptLineView> script, List<Question> questions) {

  public record Question(Long id, int position, ListeningQuestionType type, String prompt, String evidence,
      String explanation, List<ListeningQuestionRequest.OptionRequest> options, AnswerKind answerKind, Integer maxWords,
      List<String> acceptedAnswers) {
  }
}
