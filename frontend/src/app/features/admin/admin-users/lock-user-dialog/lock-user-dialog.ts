import { ChangeDetectionStrategy, Component, computed, effect, input, output, signal } from '@angular/core';

import { LOCK_REASON_MAX, LOCK_REASON_PRESETS } from '../../../../core/models/admin-user.models';
import { Modal } from '../../../../shared/ui/modal/modal';

/**
 * [THÊM] Khóa tài khoản: bắt buộc ghi lý do (người bị khóa sẽ thấy lý do này khi đăng nhập).
 * Có sẵn vài lý do hay gặp để bấm điền nhanh; vẫn sửa tự do, tối đa 300 ký tự.
 */
@Component({
  selector: 'app-lock-user-dialog',
  imports: [Modal],
  templateUrl: './lock-user-dialog.html',
  styleUrl: './lock-user-dialog.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LockUserDialog {
  readonly open = input(false);
  readonly displayName = input.required<string>();
  readonly busy = input(false);
  readonly confirmed = output<string>();
  readonly cancelled = output<void>();

  protected readonly presets = LOCK_REASON_PRESETS;
  protected readonly max = LOCK_REASON_MAX;
  protected readonly reason = signal('');
  protected readonly length = computed(() => this.reason().trim().length);
  protected readonly valid = computed(() => this.length() > 0 && this.length() <= this.max);

  constructor() {
    // Mỗi lần mở là một lần khóa mới: xóa lý do cũ
    effect(() => {
      if (this.open()) {
        this.reason.set('');
      }
    });
  }

  protected type(event: Event): void {
    this.reason.set((event.target as HTMLTextAreaElement).value);
  }

  protected submit(): void {
    if (this.valid() && !this.busy()) {
      this.confirmed.emit(this.reason().trim());
    }
  }

  protected cancel(): void {
    if (!this.busy()) {
      this.cancelled.emit();
    }
  }
}
