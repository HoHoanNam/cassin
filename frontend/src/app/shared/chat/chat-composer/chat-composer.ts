import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';

import { CHAT_MAX_LENGTH } from '../../../core/models/chat.models';
import { Icon } from '../../ui/icon/icon';

/** Bắt đầu hiện bộ đếm ký tự khi gần chạm giới hạn. */
const COUNTER_FROM = CHAT_MAX_LENGTH - 200;

/**
 * [THÊM] Ô soạn tin dùng chung (học viên + admin).
 *   - Enter: gửi. Shift+Enter: xuống dòng.
 *   - Đang gõ tiếng Việt bằng bộ gõ (Telex/VNI, isComposing) thì Enter KHÔNG gửi: Enter lúc đó là để
 *     bộ gõ chốt chữ, gửi luôn sẽ mất dấu chữ cuối.
 *   - Ô tự cao lên theo nội dung, tối đa 5 dòng rồi cuộn.
 */
@Component({
  selector: 'app-chat-composer',
  imports: [Icon],
  templateUrl: './chat-composer.html',
  styleUrl: './chat-composer.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ChatComposer {
  readonly placeholder = input('Nhập tin nhắn...');
  readonly disabled = input(false);

  readonly send = output<string>();
  readonly typing = output<void>();

  private readonly textarea = viewChild.required<ElementRef<HTMLTextAreaElement>>('textarea');

  protected readonly text = signal('');
  protected readonly max = CHAT_MAX_LENGTH;
  protected readonly canSend = computed(() => {
    const value = this.text().trim();
    return !this.disabled() && value.length > 0 && value.length <= CHAT_MAX_LENGTH;
  });
  protected readonly showCounter = computed(() => this.text().length >= COUNTER_FROM);

  focus(): void {
    this.textarea().nativeElement.focus();
  }

  protected onInput(event: Event): void {
    const element = event.target as HTMLTextAreaElement;
    this.text.set(element.value);
    this.autosize(element);
    if (element.value.trim()) {
      this.typing.emit();
    }
  }

  protected onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing && event.keyCode !== 229) {
      event.preventDefault();
      this.submit();
    }
  }

  protected submit(): void {
    if (!this.canSend()) {
      return;
    }
    this.send.emit(this.text().trim());
    const element = this.textarea().nativeElement;
    element.value = '';
    this.text.set('');
    this.autosize(element);
    element.focus();
  }

  /**
   * [SỬA] Cao theo nội dung, tối đa 5 dòng; chỉ hiện thanh cuộn khi đã chạm 5 dòng.
   * scrollHeight KHÔNG gồm viền, còn height (box-sizing: border-box) thì gồm: phải cộng viền vào,
   * thiếu 3px là textarea tràn và hiện thanh cuộn.
   */
  private autosize(element: HTMLTextAreaElement): void {
    const style = getComputedStyle(element);
    const borders = parseFloat(style.borderTopWidth) + parseFloat(style.borderBottomWidth);
    const max = parseFloat(style.maxHeight);
    element.style.height = 'auto';
    const wanted = element.scrollHeight + borders;
    element.style.height = `${Math.min(wanted, max)}px`;
    element.style.overflowY = wanted > max ? 'auto' : 'hidden';
  }
}
