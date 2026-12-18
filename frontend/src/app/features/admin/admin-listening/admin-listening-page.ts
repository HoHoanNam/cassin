import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';

import { ListeningApi } from '../../../core/api/listening.api';
import { CEFR_LEVELS, CefrLevel } from '../../../core/models/grammar.models';
import {
  AdminListening,
  LISTENING_KIND_LABEL,
  ListeningKind,
  ListeningStatus,
  formatSeconds,
} from '../../../core/models/listening.models';
import { PASSAGE_STATUS_LABEL } from '../../../core/models/passage.models';
import { EmptyState } from '../../../shared/ui/empty-state/empty-state';
import { ErrorState } from '../../../shared/ui/error-state/error-state';
import { Icon } from '../../../shared/ui/icon/icon';
import { LevelBadge } from '../../../shared/ui/level-badge/level-badge';
import { Skeleton } from '../../../shared/ui/skeleton/skeleton';
import { ListeningFormDialog } from './listening-form-dialog/listening-form-dialog';

/**
 * [THÊM] Danh sách bài nghe để quản trị, lọc theo trình độ / loại / trạng thái.
 * Nạp hàng loạt dùng scripts/load-dataset.mjs; nút "Thêm bài nghe" để tạo lẻ từng bài (MP3 + kịch bản + câu hỏi).
 */
@Component({
  selector: 'app-admin-listening-page',
  imports: [RouterLink, EmptyState, ErrorState, Icon, LevelBadge, ListeningFormDialog, Skeleton],
  templateUrl: './admin-listening-page.html',
  styleUrl: './admin-listening-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminListeningPage {
  private readonly api = inject(ListeningApi);
  private readonly router = inject(Router);

  protected readonly levels = CEFR_LEVELS;
  protected readonly kinds = Object.keys(LISTENING_KIND_LABEL) as ListeningKind[];
  protected readonly statuses = Object.keys(PASSAGE_STATUS_LABEL) as ListeningStatus[];
  protected readonly kindLabel = LISTENING_KIND_LABEL;
  protected readonly statusLabel = PASSAGE_STATUS_LABEL;
  protected readonly formatSeconds = formatSeconds;

  protected readonly level = signal<CefrLevel | null>(null);
  protected readonly kind = signal<ListeningKind | null>(null);
  protected readonly status = signal<ListeningStatus | null>(null);
  protected readonly creating = signal(false);

  protected readonly items = rxResource({
    params: () => ({ level: this.level(), kind: this.kind(), status: this.status() }),
    stream: ({ params }) => this.api.adminList(params.status, params.level, params.kind),
  });

  protected pick<T>(target: { set(value: T | null): void }, event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    target.set((value || null) as T | null);
  }

  protected created(item: AdminListening): void {
    this.creating.set(false);
    void this.router.navigate(['/admin/listening', item.id]);
  }

  protected kb(bytes: number): string {
    return `${Math.round(bytes / 1024)} KB`;
  }
}
