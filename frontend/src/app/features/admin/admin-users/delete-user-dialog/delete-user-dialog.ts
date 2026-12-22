import { ChangeDetectionStrategy, Component, computed, effect, input, output, signal } from '@angular/core';

import { LearningStats } from '../../../../core/models/admin-user.models';
import { Modal } from '../../../../shared/ui/modal/modal';

/**
 * [THÊM] Xóa vĩnh viễn: phải gõ lại đúng email (không phân biệt hoa thường) mới bấm được.
 * Liệt kê những gì sẽ mất theo số liệu thật của tài khoản để admin cân nhắc.
 */
@Component({
  selector: 'app-delete-user-dialog',
  imports: [Modal],
  templateUrl: './delete-user-dialog.html',
  styleUrl: './delete-user-dialog.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DeleteUserDialog {
  readonly open = input(false);
  readonly email = input.required<string>();
  readonly stats = input.required<LearningStats>();
  readonly busy = input(false);
  readonly confirmed = output<string>();
  readonly cancelled = output<void>();

  protected readonly typed = signal('');
  protected readonly matches = computed(() => this.typed().trim().toLowerCase() === this.email().toLowerCase());

  constructor() {
    effect(() => {
      if (this.open()) {
        this.typed.set('');
      }
    });
  }

  protected type(event: Event): void {
    this.typed.set((event.target as HTMLInputElement).value);
  }

  protected submit(): void {
    if (this.matches() && !this.busy()) {
      this.confirmed.emit(this.typed().trim());
    }
  }

  protected cancel(): void {
    if (!this.busy()) {
      this.cancelled.emit();
    }
  }
}
