import { ChangeDetectionStrategy, Component, computed, inject, input, numberAttribute, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';

import { AdminUserApi } from '../../../core/api/admin-user.api';
import {
  ACTION_LABEL,
  AdminUserActionType,
  AdminUserDetail,
  LearningStats,
  ROLE_LABEL,
  USER_STATUS_LABEL,
} from '../../../core/models/admin-user.models';
import { errorMessage } from '../../../core/models/common.models';
import { MOBILE_OS, Session } from '../../../core/models/session.models';
import { ToastService } from '../../../core/ui/toast.service';
import { relativeDay, timeAgo } from '../../../core/util/dates';
import { initial } from '../../../core/util/text';
import { ConfirmDialog } from '../../../shared/ui/confirm-dialog/confirm-dialog';
import { ErrorState } from '../../../shared/ui/error-state/error-state';
import { Icon, IconName } from '../../../shared/ui/icon/icon';
import { Skeleton } from '../../../shared/ui/skeleton/skeleton';
import { DeleteUserDialog } from './delete-user-dialog/delete-user-dialog';
import { LockUserDialog } from './lock-user-dialog/lock-user-dialog';

type Pending = 'lock' | 'unlock' | 'logout' | 'role' | 'delete';

interface StatTile {
  label: string;
  icon: IconName;
  value: (s: LearningStats) => string | number;
}

const ACTION_ICON: Record<AdminUserActionType, IconName> = {
  LOCK: 'lock',
  UNLOCK: 'unlock',
  LOGOUT_ALL: 'logout',
  CHANGE_ROLE: 'shield',
  DELETE: 'trash',
};

/**
 * [THÊM] Chi tiết một người dùng (admin).
 *   Trái : hồ sơ + thống kê học tập + thiết bị đang đăng nhập.
 *   Phải : bảng thao tác (khóa / mở khóa, đăng xuất mọi nơi, đổi vai trò, xóa) + nhật ký thao tác.
 * Nút nào bị luật backend chặn thì tắt sẵn và ghi lý do ngay bên dưới, không để admin bấm rồi mới báo lỗi.
 */
@Component({
  selector: 'app-admin-user-page',
  imports: [RouterLink, ConfirmDialog, DeleteUserDialog, ErrorState, Icon, LockUserDialog, Skeleton],
  templateUrl: './admin-user-page.html',
  styleUrl: './admin-user-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminUserPage {
  readonly userId = input.required({ transform: numberAttribute });

  private readonly api = inject(AdminUserApi);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  protected readonly roleLabel = ROLE_LABEL;
  protected readonly statusLabel = USER_STATUS_LABEL;
  protected readonly actionLabel = ACTION_LABEL;
  protected readonly actionIcon = ACTION_ICON;
  protected readonly initial = initial;
  protected readonly relativeDay = relativeDay;
  protected readonly timeAgo = timeAgo;

  protected readonly statTiles: StatTile[] = [
    { label: 'Bộ từ cá nhân', icon: 'decks', value: (s) => s.decks },
    { label: 'Từ tự thêm', icon: 'type', value: (s) => s.words },
    { label: 'Thẻ đang học', icon: 'cards', value: (s) => s.learningCards },
    { label: 'Lượt ôn', icon: 'refresh', value: (s) => s.reviews },
    { label: 'Bài ngữ pháp', icon: 'grammar', value: (s) => s.quizAttempts },
    { label: 'Bài đọc đã nộp', icon: 'book', value: (s) => s.readingSubmitted },
    { label: 'Bài nghe', icon: 'headphones', value: (s) => s.listeningAttempts },
    { label: 'Huy hiệu', icon: 'trophy', value: (s) => s.badges },
  ];

  protected readonly user = rxResource({
    params: () => this.userId(),
    stream: ({ params }) => this.api.get(params),
  });
  protected readonly pending = signal<Pending | null>(null);
  protected readonly busy = signal(false);

  /** Nội dung hộp xác nhận chung cho 3 thao tác nhẹ */
  protected readonly confirm = computed(() => {
    const u = this.user.value();
    const kind = this.pending();
    if (!u || (kind !== 'unlock' && kind !== 'logout' && kind !== 'role')) {
      return null;
    }
    if (kind === 'unlock') {
      return { title: `Mở khóa ${u.displayName}?`, message: 'Người dùng đăng nhập lại được ngay.', label: 'Mở khóa', danger: false };
    }
    if (kind === 'logout') {
      return {
        title: 'Đăng xuất mọi thiết bị?',
        message: `${u.sessions.length} thiết bị sẽ bị đăng xuất ngay. Tài khoản không bị khóa: người dùng đăng nhập lại bình thường.`,
        label: 'Đăng xuất tất cả',
        danger: true,
      };
    }
    return u.role === 'USER'
      ? {
          title: `Cấp quyền quản trị cho ${u.displayName}?`,
          message: 'Người này sẽ sửa được nội dung hệ thống, xem hộp thư và quản lý người dùng khác (trừ bạn). Có hiệu lực ngay.',
          label: 'Cấp quyền quản trị',
          danger: true,
        }
      : {
          title: `Hạ ${u.displayName} xuống Học viên?`,
          message: 'Mất quyền vào khu vực quản trị ngay lập tức, kể cả tab đang mở.',
          label: 'Hạ xuống Học viên',
          danger: true,
        };
  });

  protected providers(u: AdminUserDetail): string {
    const list = [u.hasPassword && 'Email + mật khẩu', u.googleLinked && 'Google'].filter(Boolean);
    return list.length ? list.join(' · ') : 'Chưa có';
  }

  protected device(session: Session): { icon: IconName; label: string } {
    return { icon: MOBILE_OS.has(session.os) ? 'phone' : 'monitor', label: `${session.browser} trên ${session.os}` };
  }

  protected doLock(reason: string): void {
    this.run(this.api.lock(this.userId(), reason), 'Đã khóa tài khoản và đăng xuất mọi thiết bị');
  }

  protected doConfirm(): void {
    const u = this.user.value();
    switch (this.pending()) {
      case 'unlock':
        this.run(this.api.unlock(this.userId()), 'Đã mở khóa tài khoản');
        break;
      case 'logout':
        this.run(this.api.logoutAll(this.userId()), 'Đã đăng xuất mọi thiết bị');
        break;
      case 'role':
        if (u) {
          const next = u.role === 'USER' ? 'ADMIN' : 'USER';
          this.run(this.api.changeRole(this.userId(), next), next === 'ADMIN' ? 'Đã cấp quyền quản trị' : 'Đã hạ xuống Học viên');
        }
        break;
    }
  }

  protected doDelete(confirmEmail: string): void {
    this.busy.set(true);
    this.api.delete(this.userId(), confirmEmail).subscribe({
      next: () => {
        this.busy.set(false);
        this.pending.set(null);
        this.toast.success('Đã xóa tài khoản');
        void this.router.navigate(['/admin/users']);
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.toast.error(errorMessage(error));
      },
    });
  }

  private run(request: Observable<AdminUserDetail>, message: string): void {
    this.busy.set(true);
    request.subscribe({
      next: (detail) => {
        this.busy.set(false);
        this.pending.set(null);
        this.user.set(detail);
        this.toast.success(message);
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.toast.error(errorMessage(error));
      },
    });
  }
}
