import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';

import { ListeningQuestionView } from '../../../core/models/listening.models';
import { BLANK_MARKER, PASSAGE_LIMITS, REJECTED_REASON_LABEL } from '../../../core/models/passage.models';
import { checkBlankAnswer, parseInstruction } from '../../../core/util/passage-text';
import { Icon } from '../../../shared/ui/icon/icon';

/** Câu trả lời đang làm của MỘT câu: MCQ dùng choice (vị trí lựa chọn), BLANK dùng text. */
export interface ListeningDraft {
  choice?: number | null;
  text?: string | null;
}

/**
 * [THÊM] Một câu hỏi khi đang làm bài nghe:
 *   MCQ   : 3–4 lựa chọn A, B, C (D)
 *   BLANK : ô nhập nằm ngay chỗ "____" trong câu + dòng hướng dẫn số từ (giống đọc hiểu)
 * Component "ngốc": chỉ hiện và báo sự kiện lên trang cha.
 */
@Component({
  selector: 'app-listening-question',
  imports: [Icon],
  templateUrl: './listening-question.html',
  styleUrl: './listening-question.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ListeningQuestion {
  readonly question = input.required<ListeningQuestionView>();
  readonly answer = input<ListeningDraft | undefined>(undefined);
  readonly answerChange = output<ListeningDraft>();

  protected readonly letters = 'ABCD';
  protected readonly maxText = PASSAGE_LIMITS.answerText;

  protected readonly blankParts = computed(() => {
    const [before, ...rest] = this.question().prompt.split(BLANK_MARKER);
    return { before, after: rest.join(BLANK_MARKER) };
  });

  /** Cảnh báo trước khi nộp nếu câu điền từ sai giới hạn (backend vẫn là nơi chấm). */
  protected readonly blankWarning = computed(() => {
    const text = this.answer()?.text?.trim();
    const rule = parseInstruction(this.question().instruction ?? '');
    if (!text || !rule) {
      return null;
    }
    const reason = checkBlankAnswer(rule.kind, rule.maxWords, text);
    return reason ? REJECTED_REASON_LABEL[reason] : null;
  });

  protected choose(index: number): void {
    this.answerChange.emit({ choice: index });
  }

  protected typeText(event: Event): void {
    this.answerChange.emit({ text: (event.target as HTMLInputElement).value });
  }
}
