import { ChangeDetectionStrategy, Component, computed, effect, inject, input, numberAttribute, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';

import { ListeningApi } from '../../core/api/listening.api';
import { ApiError, errorMessage } from '../../core/models/common.models';
import {
  LISTENING_KIND_LABEL,
  ListeningAnswer,
  ListeningQuestionResult,
  ListeningResult,
  formatSeconds,
} from '../../core/models/listening.models';
import { REJECTED_REASON_LABEL } from '../../core/models/passage.models';
import { ToastService } from '../../core/ui/toast.service';
import { AudioPlayer } from '../../shared/listening/audio-player/audio-player';
import { ConfirmDialog } from '../../shared/ui/confirm-dialog/confirm-dialog';
import { EmptyState } from '../../shared/ui/empty-state/empty-state';
import { ErrorState } from '../../shared/ui/error-state/error-state';
import { Icon } from '../../shared/ui/icon/icon';
import { LevelBadge } from '../../shared/ui/level-badge/level-badge';
import { ScoreStamp } from '../../shared/ui/score-stamp/score-stamp';
import { ListeningDraft, ListeningQuestion } from './listening-question/listening-question';
import { Segment, markEvidence } from './transcript-marks';

/**
 * [THÊM] Làm một bài nghe (chế độ tập trung, không có sidebar).
 *
 *   Mở trang ──GET /listening/{id}──▶ audio + câu hỏi (chưa có đáp án, chưa có kịch bản)
 *   Nghe (tua, lùi 5 giây, đổi tốc độ) ─▶ trả lời ─▶ Nộp ──POST .../submit──▶ kết quả NGAY TRÊN TRANG:
 *     điểm, đáp án + giải thích từng câu, kịch bản có tô câu bằng chứng, nút "Bài tiếp theo"
 *   "Làm lại" = xóa câu trả lời, nghe lại từ đầu (mỗi lần nộp là một lượt, danh sách giữ điểm cao nhất).
 */
@Component({
  selector: 'app-listening-exercise-page',
  imports: [RouterLink, AudioPlayer, ConfirmDialog, EmptyState, ErrorState, Icon, LevelBadge, ListeningQuestion, ScoreStamp],
  templateUrl: './listening-exercise-page.html',
  styleUrl: './listening-exercise-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ListeningExercisePage {
  readonly exerciseId = input.required({ transform: numberAttribute });

  private readonly api = inject(ListeningApi);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  protected readonly kindLabel = LISTENING_KIND_LABEL;
  protected readonly rejectedLabel = REJECTED_REASON_LABEL;
  protected readonly formatSeconds = formatSeconds;
  protected readonly letters = 'ABCD';

  protected readonly exercise = rxResource({
    params: () => this.exerciseId(),
    stream: ({ params }) => this.api.get(params),
  });

  protected readonly answers = signal<Record<number, ListeningDraft>>({});
  protected readonly result = signal<ListeningResult | null>(null);
  protected readonly submitting = signal(false);
  protected readonly confirmSubmit = signal(false);
  /** Câu đang soi trong kịch bản (null = tô mọi câu bằng chứng) */
  protected readonly focused = signal<number | null>(null);

  protected readonly view = computed(() => (this.exercise.hasValue() ? this.exercise.value() : null));
  protected readonly questions = computed(() => this.view()?.questions ?? []);
  protected readonly answeredCount = computed(() => this.questions().filter((q) => isAnswered(this.answers()[q.id])).length);
  protected readonly unanswered = computed(() => this.questions().length - this.answeredCount());

  protected readonly notFound = computed(() => {
    const error = this.exercise.error();
    return error instanceof ApiError && error.status === 404;
  });

  /** Kịch bản đã tách đoạn để tô câu bằng chứng */
  protected readonly transcript = computed(() => {
    const r = this.result();
    if (!r) {
      return [];
    }
    const focused = this.focused();
    const evidences = r.questions
      .filter((q) => focused === null || q.position === focused)
      .map((q) => ({ position: q.position, evidence: q.evidence }));
    return r.transcript.map((line, i) => ({
      speaker: line.speaker,
      sameAsPrevious: i > 0 && r.transcript[i - 1].speaker === line.speaker,
      segments: markEvidence(line.text, evidences) as Segment[],
    }));
  });

  protected readonly remark = computed(() => {
    const r = this.result();
    if (!r) {
      return '';
    }
    const ratio = r.score / r.total;
    if (ratio === 1) return r.total === 1 ? 'Chính xác!' : 'Xuất sắc! Đúng hết.';
    if (ratio >= 0.6) return 'Khá tốt. Nghe lại đoạn có câu sai nhé.';
    return r.total === 1 ? 'Chưa đúng. Đọc kịch bản rồi nghe lại.' : 'Nghe lại và đối chiếu với kịch bản.';
  });

  constructor() {
    // Sang bài khác (Bài tiếp theo) → làm mới toàn bộ
    effect(() => {
      this.exerciseId();
      this.reset();
    });
  }

  protected answerOf(questionId: number): ListeningDraft | undefined {
    return this.answers()[questionId];
  }

  protected setAnswer(questionId: number, answer: ListeningDraft): void {
    this.answers.update((all) => ({ ...all, [questionId]: answer }));
  }

  protected requestSubmit(): void {
    if (this.unanswered() > 0) {
      this.confirmSubmit.set(true);
    } else {
      this.submit();
    }
  }

  protected submit(): void {
    const view = this.view();
    if (!view || this.submitting()) {
      return;
    }
    this.submitting.set(true);
    const answers: ListeningAnswer[] = view.questions
      .filter((q) => isAnswered(this.answers()[q.id]))
      .map((q) => ({ questionId: q.id, ...this.answers()[q.id] }));
    this.api.submit(view.id, { answers }).subscribe({
      next: (result) => {
        this.submitting.set(false);
        this.confirmSubmit.set(false);
        this.result.set(result);
        window.scrollTo({ top: 0, behavior: 'smooth' });
      },
      error: (error: unknown) => {
        this.submitting.set(false);
        this.confirmSubmit.set(false);
        this.toast.error(`Chưa nộp được bài. ${errorMessage(error)}`, { label: 'Thử lại', run: () => this.submit() });
      },
    });
  }

  protected retry(): void {
    this.reset();
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  protected next(): void {
    const nextId = this.result()?.nextId;
    if (nextId) {
      void this.router.navigate(['/listening', nextId]);
    }
  }

  protected focus(position: number): void {
    this.focused.set(this.focused() === position ? null : position);
    document.getElementById('transcript')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  protected yourAnswer(q: ListeningQuestionResult): string | null {
    if (q.type === 'MCQ') {
      return q.yourChoice === null ? null : `${this.letters[q.yourChoice]}. ${q.options[q.yourChoice]}`;
    }
    return q.yourText?.trim() || null;
  }

  protected correctAnswer(q: ListeningQuestionResult): string {
    if (q.type === 'MCQ') {
      return q.correctOption === null ? '' : `${this.letters[q.correctOption]}. ${q.options[q.correctOption]}`;
    }
    return q.acceptedAnswers.join(' / ');
  }

  private reset(): void {
    this.answers.set({});
    this.result.set(null);
    this.focused.set(null);
    this.confirmSubmit.set(false);
  }
}

function isAnswered(answer: ListeningDraft | undefined): boolean {
  return !!answer && (answer.choice != null || !!answer.text?.trim());
}
