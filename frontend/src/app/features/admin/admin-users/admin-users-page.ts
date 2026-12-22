import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { debounceTime, distinctUntilChanged } from 'rxjs';

import { AdminUserApi } from '../../../core/api/admin-user.api';
import {
  AdminUserOverview,
  AdminUserSort,
  AdminUserSummary,
  PROVIDER_LABEL,
  ROLE_LABEL,
  SignInProvider,
  USER_SORT_LABEL,
  USER_STATUS_LABEL,
  UserStatus,
} from '../../../core/models/admin-user.models';
import { Role } from '../../../core/models/user.models';
import { relativeDay, timeAgo } from '../../../core/util/dates';
import { initial } from '../../../core/util/text';
import { EmptyState } from '../../../shared/ui/empty-state/empty-state';
import { ErrorState } from '../../../shared/ui/error-state/error-state';
import { Icon, IconName } from '../../../shared/ui/icon/icon';
import { Pager } from '../../../shared/ui/pager/pager';
import { Skeleton } from '../../../shared/ui/skeleton/skeleton';

interface OverviewTile {
  key: keyof AdminUserOverview;
  label: string;
  icon: IconName;
  /** Bấm ô → áp bộ lọc tương ứng (ô không có bộ lọc thì chỉ để xem) */
  filter?: { role?: Role; status?: UserStatus };
}

const PAGE_SIZE = 20;

/**
 * [THÊM] Danh sách người dùng (admin).
 *   - 6 ô số liệu; ô "Quản trị / Đã khóa / Chưa xác minh" bấm được để lọc nhanh.
 *   - Tìm theo email / tên (gõ xong 300ms mới gọi API), lọc vai trò / trạng thái / cách đăng nhập, sắp xếp.
 *   - Màn rộng: bảng. Màn hẹp (< 720px): thẻ xếp dọc. Bấm vào ai → trang chi tiết để thao tác.
 */
@Component({
  selector: 'app-admin-users-page',
  imports: [RouterLink, EmptyState, ErrorState, Icon, Pager, Skeleton],
  templateUrl: './admin-users-page.html',
  styleUrl: './admin-users-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminUsersPage {
  private readonly api = inject(AdminUserApi);
  private readonly router = inject(Router);

  protected readonly roles = Object.keys(ROLE_LABEL) as Role[];
  protected readonly statuses = Object.keys(USER_STATUS_LABEL) as UserStatus[];
  protected readonly providers = Object.keys(PROVIDER_LABEL) as SignInProvider[];
  protected readonly sorts = Object.keys(USER_SORT_LABEL) as AdminUserSort[];
  protected readonly roleLabel = ROLE_LABEL;
  protected readonly statusLabel = USER_STATUS_LABEL;
  protected readonly providerLabel = PROVIDER_LABEL;
  protected readonly sortLabel = USER_SORT_LABEL;
  protected readonly initial = initial;
  protected readonly relativeDay = relativeDay;

  protected readonly tiles: OverviewTile[] = [
    { key: 'total', label: 'Tổng tài khoản', icon: 'users' },
    { key: 'activeLast7Days', label: 'Đăng nhập 7 ngày', icon: 'flame' },
    { key: 'newLast7Days', label: 'Mới trong 7 ngày', icon: 'plus' },
    { key: 'admins', label: 'Quản trị viên', icon: 'shield', filter: { role: 'ADMIN' } },
    { key: 'locked', label: 'Đã khóa', icon: 'lock', filter: { status: 'LOCKED' } },
    { key: 'unverified', label: 'Chưa xác minh', icon: 'mail', filter: { status: 'UNVERIFIED' } },
  ];

  protected readonly qInput = signal('');
  private readonly q = toSignal(toObservable(this.qInput).pipe(debounceTime(300), distinctUntilChanged()), {
    initialValue: '',
  });
  protected readonly role = signal<Role | null>(null);
  protected readonly status = signal<UserStatus | null>(null);
  protected readonly provider = signal<SignInProvider | null>(null);
  protected readonly sort = signal<AdminUserSort>('createdAt,desc');
  protected readonly page = signal(0);

  protected readonly filtered = computed(
    () => !!this.q().trim() || !!this.role() || !!this.status() || !!this.provider(),
  );

  protected readonly overview = rxResource({ stream: () => this.api.overview() });
  protected readonly users = rxResource({
    params: () => ({
      q: this.q(),
      role: this.role(),
      status: this.status(),
      provider: this.provider(),
      sort: this.sort(),
      page: this.page(),
      size: PAGE_SIZE,
    }),
    stream: ({ params }) => this.api.list(params),
  });

  /** Đổi bộ lọc nào cũng quay về trang đầu */
  protected pick<T>(target: { set(value: T | null): void }, event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    target.set((value || null) as T | null);
    this.page.set(0);
  }

  protected search(event: Event): void {
    this.qInput.set((event.target as HTMLInputElement).value);
    this.page.set(0);
  }

  protected pickSort(event: Event): void {
    this.sort.set((event.target as HTMLSelectElement).value as AdminUserSort);
    this.page.set(0);
  }

  protected applyTile(tile: OverviewTile): void {
    if (!tile.filter) return;
    this.role.set(tile.filter.role ?? null);
    this.status.set(tile.filter.status ?? null);
    this.page.set(0);
  }

  protected isTileActive(tile: OverviewTile): boolean {
    return !!tile.filter && (tile.filter.role ?? null) === this.role() && (tile.filter.status ?? null) === this.status();
  }

  protected clear(): void {
    this.qInput.set('');
    this.role.set(null);
    this.status.set(null);
    this.provider.set(null);
    this.page.set(0);
  }

  protected open(user: AdminUserSummary): void {
    void this.router.navigate(['/admin/users', user.id]);
  }

  protected lastLogin(user: AdminUserSummary): string {
    return user.lastLoginAt ? timeAgo(user.lastLoginAt) : 'Chưa ghi nhận';
  }
}
