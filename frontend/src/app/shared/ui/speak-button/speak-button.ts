import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';

import { Speech, toSpeakable } from '../../../core/speech/speech';
import { Icon } from '../icon/icon';

/**
 * [THÊM] Nút loa nhỏ: bấm để nghe phát âm. Tự ẩn nếu trình duyệt không hỗ trợ đọc.
 * Dùng: <app-speak-button [text]="word.term" />
 */
@Component({
  selector: 'app-speak-button',
  imports: [Icon],
  templateUrl: './speak-button.html',
  styleUrl: './speak-button.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SpeakButton {
  private readonly speech = inject(Speech);

  readonly text = input.required<string>();
  readonly size = input(18);

  protected readonly supported = this.speech.supported;
  protected readonly playing = computed(() => this.speech.speaking() === toSpeakable(this.text()));

  protected play(event: Event): void {
    event.stopPropagation(); // không lật thẻ / không mở dòng chứa nút
    this.speech.speak(this.text());
  }
}
