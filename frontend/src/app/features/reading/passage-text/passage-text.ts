import { ChangeDetectionStrategy, Component, ElementRef, afterRenderEffect, computed, inject, input, output } from '@angular/core';

import { Mark, highlight, paragraphLabel, paragraphs } from '../../../core/util/passage-text';

/**
 * [THÊM] Hiện bài đọc theo từng đoạn (Paragraph A, B, C...) và tô sáng:
 *   - vàng  (hint)     : cụm đồng nghĩa trong bài mà học viên vừa mở gợi ý
 *   - xanh  (evidence) : câu bằng chứng, ở trang kết quả
 * Dùng chung cho trang làm bài và trang kết quả.
 */
import { normalizeLookup } from '../../../core/util/lookup-word';
@Component({
  selector: 'app-passage-text',
  host: { '(dblclick)': 'onDoubleClick()' },
  templateUrl: './passage-text.html',
  styleUrl: './passage-text.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PassageText {
  readonly content = input.required<string>();
  /** [THÊM] Bấm đúp một từ trong bài → phát từ đã chuẩn hóa để trang mở khung tra nghĩa. */
  readonly lookup = output<string>();
  readonly marks = input<Mark[]>([]);
  /** Có giá trị → cuộn tới chỗ tô sáng đầu tiên (vd. khi bấm "Xem trong bài"). Đổi số để cuộn lại. */
  readonly scrollKey = input<number | null>(null);

  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly label = paragraphLabel;

  protected readonly blocks = computed(() =>
    paragraphs(this.content()).map((text) => highlight(text, this.marks())),
  );

  constructor() {
    afterRenderEffect(() => {
      if (this.scrollKey() !== null) {
        this.host.nativeElement.querySelector('mark')?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
      }
    });
  }

  /** Trình duyệt tự bôi đen từ khi bấm đúp; lấy đúng chữ đó. */
  protected onDoubleClick(): void {
    const word = normalizeLookup(window.getSelection()?.toString() ?? '');
    if (word) {
      this.lookup.emit(word);
    }
  }
}
