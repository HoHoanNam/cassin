import { ChangeDetectionStrategy, Component, DestroyRef, afterNextRender, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';

import { SidebarState } from '../../core/layout/sidebar-state';
import { BadgeStore } from '../../core/state/badge.store';
import { StudyStatsStore } from '../../core/state/study-stats.store';
import { BadgeUnlockDialog } from '../../features/badges/badge-unlock-dialog/badge-unlock-dialog';
import { Icon } from '../../shared/ui/icon/icon';
import { Logo } from '../../shared/ui/logo/logo';
import { BottomNav } from '../bottom-nav/bottom-nav';
import { ChatWidget } from '../chat-widget/chat-widget';
import { Sidebar } from '../sidebar/sidebar';
import { ThemeToggle } from '../../shared/ui/theme-toggle/theme-toggle';
import { UserMenu } from '../user-menu/user-menu';

/**
 * Khung của khu vực đã đăng nhập:
 *   - Máy tính (≥ 768px): sidebar bên trái + nội dung
 *   - Điện thoại: thanh trên (logo + avatar) + nội dung + thanh điều hướng dưới đáy
 * Các trang tập trung (ôn thẻ, làm bài) KHÔNG nằm trong khung này để người học không bị phân tâm.
 *
 * Vùng nội dung dùng nền vở ô li (class "notebook") cho mọi trang bên trong:
 * từng trang KHÔNG tự vẽ nền nữa, chỉ cần dùng class "page-pad" để chữ nằm bên phải đường lề đỏ.
 */
@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, Logo, Icon, Sidebar, BottomNav, UserMenu, BadgeUnlockDialog, ThemeToggle, ChatWidget],
  templateUrl: './app-shell.html',
  styleUrl: './app-shell.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown)': 'onKeydown($event)' },
})
export class AppShell {
  protected readonly sidebar = inject(SidebarState); // [THÊM]
  protected readonly stats = inject(StudyStatsStore); // [THÊM] chấm báo thẻ đến hạn trên nút mở sidebar
  /** [THÊM] Chỉ bật hiệu ứng trượt SAU lần vẽ đầu: mở web khi sidebar đang đóng thì không thấy nó trượt đi. */
  protected readonly animated = signal(false);

  constructor() {
    afterNextRender(() => setTimeout(() => this.animated.set(true)));
    // Mỗi lần vào khu vực đăng nhập (kể cả đổi tài khoản), lấy lại số liệu mới nhất.
    this.stats.refresh();

    // [THÊM] Hỏi huy hiệu mới khi vào khung và sau MỖI lần chuyển trang trong khung.
    // Ôn thẻ / làm bài là trang tập trung (ngoài khung): học xong quay về → popup hiện đúng lúc.
    const badges = inject(BadgeStore);
    badges.check();
    inject(Router)
      .events.pipe(
        filter((e) => e instanceof NavigationEnd),
        takeUntilDestroyed(inject(DestroyRef)),
      )
      .subscribe(() => badges.check());
  }

  /** [THÊM] Ctrl + \ (⌘ + \ trên Mac): đóng / mở sidebar. Esc: thu sidebar đang ló ra. */
  protected onKeydown(event: KeyboardEvent): void {
    if (window.innerWidth < 768) {
      return; // điện thoại không có sidebar
    }
    if ((event.ctrlKey || event.metaKey) && event.key === '\\') {
      event.preventDefault();
      this.sidebar.toggle();
    } else if (event.key === 'Escape' && this.sidebar.peeking()) {
      this.sidebar.unpeekNow();
    }
  }
}
