import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';

import { ThemeService } from '../../../core/theme/theme.service';
import { Icon } from '../icon/icon';

/**
 * [THÊM] Nút đổi theme sáng / tối. Vòng loang của hiệu ứng tỏa ra từ chính giữa nút.
 * variant "row": nút ngang có chữ (sidebar); "icon": nút tròn chỉ có icon (thanh trên điện thoại).
 */
@Component({
  selector: 'app-theme-toggle',
  imports: [Icon],
  templateUrl: './theme-toggle.html',
  styleUrl: './theme-toggle.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ThemeToggle {
  readonly variant = input<'row' | 'icon'>('row');

  private readonly themes = inject(ThemeService);
  protected readonly isDark = this.themes.isDark;
  protected readonly label = computed(() => (this.isDark() ? 'Chuyển sang giao diện sáng' : 'Chuyển sang giao diện tối'));

  protected toggle(event: MouseEvent): void {
    const r = (event.currentTarget as HTMLElement).getBoundingClientRect();
    this.themes.toggle({ x: r.left + r.width / 2, y: r.top + r.height / 2 });
  }
}
