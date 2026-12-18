package com.cassin.listening;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.cassin.listening.dto.AdminListeningResponse;
import com.cassin.listening.dto.AdminListeningSummary;
import com.cassin.listening.dto.ListeningQuestionRequest.OptionRequest;
import com.cassin.listening.dto.ListeningResult;
import com.cassin.listening.dto.ListeningResult.QuestionResult;
import com.cassin.listening.dto.ListeningResult.ScriptLineView;
import com.cassin.listening.dto.ListeningSummary;
import com.cassin.listening.dto.ListeningView;

/** [THÊM] Entity → DTO. Gọi TRONG transaction (đọc kịch bản, câu hỏi LAZY). */
@Component
public class ListeningMapper {

  public ListeningSummary toSummary(ListeningExercise e, ListeningBestScore best) {
    return new ListeningSummary(e.getId(), e.getKind(), e.getLevel(), e.getTitle(), e.getTopic(), e.durationSeconds(),
        ListeningRules.questionCount(e.getKind()), best == null ? null : best.bestScore(),
        best == null ? 0 : best.attempts());
  }

  public ListeningView toView(ListeningExercise e) {
    List<ListeningView.QuestionView> questions = e.getQuestions().stream()
        .map(q -> new ListeningView.QuestionView(q.getId(), q.getPosition(), q.getType(), q.getPrompt(),
            optionTexts(q), q.instruction()))
        .toList();
    return new ListeningView(e.getId(), e.getKind(), e.getLevel(), e.getTitle(), e.getTopic(), e.getAudioUrl(),
        e.durationSeconds(), questions);
  }

  public ListeningResult toResult(ListeningAttempt attempt, Integer bestScore, Long nextId) {
    ListeningExercise e = attempt.getExercise();
    Map<Long, ListeningAnswer> answers = attempt.getAnswers().stream()
        .collect(Collectors.toMap(ListeningAnswer::getQuestionId, Function.identity()));
    List<QuestionResult> questions = e.getQuestions().stream().map(q -> {
      ListeningAnswer a = answers.get(q.getId());
      boolean mcq = q.getType() == ListeningQuestionType.MCQ;
      return new QuestionResult(q.getId(), q.getPosition(), q.getType(), q.getPrompt(), optionTexts(q),
          q.instruction(), a == null ? null : a.getChoice(), a == null ? null : a.getTextAnswer(),
          a != null && a.isCorrect(), mcq ? q.correctOption() : null, mcq ? List.of() : List.copyOf(q.getAcceptedAnswers()),
          a == null ? null : a.getRejectedReason(), q.getEvidence(), q.getExplanation());
    }).toList();
    return new ListeningResult(attempt.getId(), e.getId(), attempt.getScore(), attempt.getTotal(), bestScore,
        transcript(e), questions, nextId);
  }

  public AdminListeningSummary toAdminSummary(ListeningExercise e, long attempts) {
    return new AdminListeningSummary(e.getId(), e.getSlug(), e.getKind(), e.getLevel(), e.getTitle(), e.getTopic(),
        e.getStatus(), e.durationSeconds(), e.getAudioBytes(), e.getAudioUrl(), attempts, e.getPublishedAt());
  }

  public AdminListeningResponse toAdmin(ListeningExercise e, long attempts) {
    List<AdminListeningResponse.Question> questions = e.getQuestions().stream()
        .map(q -> new AdminListeningResponse.Question(q.getId(), q.getPosition(), q.getType(), q.getPrompt(),
            q.getEvidence(), q.getExplanation(),
            q.getOptions().stream().map(o -> new OptionRequest(o.getContent(), o.isCorrect())).toList(),
            q.getAnswerKind(), q.getMaxWords(), List.copyOf(q.getAcceptedAnswers())))
        .toList();
    return new AdminListeningResponse(e.getId(), e.getSlug(), e.getKind(), e.getLevel(), e.getTitle(), e.getTopic(),
        e.getStatus(), e.getAudioUrl(), e.durationSeconds(), e.getAudioBytes(), attempts, e.getCreatedAt(),
        e.getPublishedAt(), transcript(e), questions);
  }

  private static List<String> optionTexts(ListeningQuestion q) {
    return q.getOptions().stream().map(ListeningOption::getContent).toList();
  }

  private static List<ScriptLineView> transcript(ListeningExercise e) {
    return e.getScript().stream().map(l -> new ScriptLineView(l.getSpeaker(), l.getText())).toList();
  }
}
