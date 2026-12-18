import { ChangeDetectionStrategy, Component, computed, effect, inject, input, output, signal } from '@angular/core';

import { ListeningApi } from '../../../../core/api/listening.api';
import { errorMessage } from '../../../../core/models/common.models';
import { CEFR_LEVELS, CefrLevel } from '../../../../core/models/grammar.models';
import {
  AdminListening,
  LISTENING_KIND_LABEL,
  LISTENING_LIMITS,
  ListeningKind,
  ListeningQuestionRequest,
  ScriptLineView,
} from '../../../../core/models/listening.models';
import { Modal } from '../../../../shared/ui/modal/modal';

/** Mẫu câu hỏi điền sẵn: admin sửa nội dung, giữ nguyên cấu trúc JSON. */
const MCQ_TEMPLATE: ListeningQuestionRequest = {
  type: 'MCQ',
  prompt: 'When is the new appointment?',
  evidence: 'câu NGUYÊN VĂN trong kịch bản chứa đáp án',
  explanation: 'Giải thích tiếng Việt',
  options: [
    { content: 'Option A', correct: false },
    { content: 'Option B', correct: true },
    { content: 'Option C', correct: false },
  ],
};
const BLANK_TEMPLATE: ListeningQuestionRequest = {
  type: 'BLANK',
  prompt: 'Surname: ____',
  evidence: 'câu NGUYÊN VĂN trong kịch bản chứa đáp án',
  explanation: 'Giải thích tiếng Việt',
  answerKind: 'WORDS',
  maxWords: 1,
  acceptedAnswers: ['Brown'],
};

/**
 * [THÊM] Tạo MỘT bài nghe: file MP3 + kịch bản + câu hỏi.
 *   - Kịch bản: mỗi dòng "Người nói: lời thoại"
 *   - Câu hỏi: JSON (mẫu điền sẵn theo loại bài: 1 câu cho Nghe nhanh, 5 câu cho Theo chủ đề)
 * Kiểm tra nhanh ở trình duyệt (loại file, dung lượng, số câu); backend kiểm tra đầy đủ (độ dài audio thật, câu bằng chứng...).
 */
@Component({
  selector: 'app-listening-form-dialog',
  imports: [Modal],
  templateUrl: './listening-form-dialog.html',
  styleUrl: './listening-form-dialog.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ListeningFormDialog {
  readonly open = input(false);
  readonly closed = output<void>();
  readonly created = output<AdminListening>();

  private readonly api = inject(ListeningApi);

  protected readonly levels = CEFR_LEVELS;
  protected readonly kinds = Object.keys(LISTENING_KIND_LABEL) as ListeningKind[];
  protected readonly kindLabel = LISTENING_KIND_LABEL;

  protected readonly kind = signal<ListeningKind>('CLIP');
  protected readonly level = signal<CefrLevel>('B1');
  protected readonly title = signal('');
  protected readonly topic = signal('');
  protected readonly slug = signal('');
  protected readonly script = signal('');
  protected readonly questions = signal('');
  protected readonly publish = signal(true);
  protected readonly file = signal<File | null>(null);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly limits = computed(() => LISTENING_LIMITS[this.kind()]);

  constructor() {
    // Đổi loại bài → điền lại mẫu câu hỏi đúng số câu (chỉ khi admin chưa sửa gì)
    effect(() => {
      const kind = this.kind();
      const current = this.questions();
      if (!current.trim() || current === template('CLIP') || current === template('TOPIC')) {
        this.questions.set(template(kind));
      }
    });
    effect(() => {
      if (this.open()) {
        this.error.set(null);
      }
    });
  }

  protected value(event: Event): string {
    return (event.target as HTMLInputElement).value;
  }

  protected pickFile(event: Event): void {
    this.file.set((event.target as HTMLInputElement).files?.[0] ?? null);
  }

  protected close(): void {
    if (!this.saving()) {
      this.closed.emit();
    }
  }

  protected submit(): void {
    const problem = this.check();
    if (problem) {
      this.error.set(problem);
      return;
    }
    let questions: ListeningQuestionRequest[];
    try {
      questions = JSON.parse(this.questions()) as ListeningQuestionRequest[];
    } catch (e) {
      this.error.set(`Câu hỏi không phải JSON hợp lệ: ${(e as Error).message}`);
      return;
    }
    if (!Array.isArray(questions) || questions.length !== this.limits().questions) {
      this.error.set(`Bài ${this.kindLabel[this.kind()].toLowerCase()} cần đúng ${this.limits().questions} câu hỏi`);
      return;
    }
    this.saving.set(true);
    this.error.set(null);
    this.api
      .adminCreate(
        {
          slug: this.slug().trim() || null,
          kind: this.kind(),
          level: this.level(),
          title: this.title().trim(),
          topic: this.topic().trim() || null,
          script: parseScript(this.script()),
          questions,
          publish: this.publish(),
        },
        this.file()!,
      )
      .subscribe({
        next: (item) => {
          this.saving.set(false);
          this.reset();
          this.created.emit(item);
        },
        error: (error: unknown) => {
          this.saving.set(false);
          this.error.set(errorMessage(error));
        },
      });
  }

  private check(): string | null {
    const file = this.file();
    if (!this.title().trim()) return 'Vui lòng nhập tiêu đề';
    if (this.kind() === 'TOPIC' && !this.topic().trim()) return 'Bài theo chủ đề phải có chủ đề';
    if (!file) return 'Vui lòng chọn file MP3';
    if (!/\.mp3$/i.test(file.name)) return 'File audio phải là MP3';
    if (file.size > this.limits().maxBytes) return `File ${Math.round(file.size / 1024)} KB, tối đa ${this.limits().maxBytes / 1024} KB`;
    const lines = parseScript(this.script());
    if (lines.length === 0) return 'Vui lòng nhập kịch bản';
    if (lines.some((l) => !l.speaker)) return 'Mỗi dòng kịch bản phải có dạng "Người nói: lời thoại"';
    return null;
  }

  private reset(): void {
    this.title.set('');
    this.topic.set('');
    this.slug.set('');
    this.script.set('');
    this.questions.set(template(this.kind()));
    this.file.set(null);
  }
}

function template(kind: ListeningKind): string {
  const list = kind === 'CLIP' ? [MCQ_TEMPLATE] : [MCQ_TEMPLATE, BLANK_TEMPLATE, MCQ_TEMPLATE, BLANK_TEMPLATE, MCQ_TEMPLATE];
  return JSON.stringify(list, null, 2);
}

/** "Receptionist: Good morning." → { speaker: 'Receptionist', text: 'Good morning.' } (bỏ dòng trống) */
export function parseScript(raw: string): ScriptLineView[] {
  return raw
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
    .map((line) => {
      const colon = line.indexOf(':');
      return colon > 0 && colon <= 40
        ? { speaker: line.slice(0, colon).trim(), text: line.slice(colon + 1).trim() }
        : { speaker: '', text: line };
    });
}
