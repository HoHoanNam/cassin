import { ChangeDetectionStrategy, Component, inject, input, numberAttribute, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';

import { ListeningApi } from '../../../core/api/listening.api';
import { errorMessage } from '../../../core/models/common.models';
import { AdminListening, LISTENING_KIND_LABEL, formatSeconds } from '../../../core/models/listening.models';
import { PASSAGE_STATUS_LABEL } from '../../../core/models/passage.models';
import { blankInstruction } from '../../../core/util/passage-text';
import { ToastService } from '../../../core/ui/toast.service';
import { AudioPlayer } from '../../../shared/listening/audio-player/audio-player';
import { ConfirmDialog } from '../../../shared/ui/confirm-dialog/confirm-dialog';
import { ErrorState } from '../../../shared/ui/error-state/error-state';
import { Icon } from '../../../shared/ui/icon/icon';
import { LevelBadge } from '../../../shared/ui/level-badge/level-badge';
import { Skeleton } from '../../../shared/ui/skeleton/skeleton';

/**
 * [THÊM] Xem một bài nghe (admin): nghe thử, kịch bản, đáp án; publish / lưu trữ / xóa.
 * Không sửa nội dung tại chỗ: audio và kịch bản đi liền nhau, muốn sửa thì xóa (khi chưa ai làm) rồi tạo lại.
 */
@Component({
  selector: 'app-admin-listening-detail-page',
  imports: [RouterLink, AudioPlayer, ConfirmDialog, ErrorState, Icon, LevelBadge, Skeleton],
  templateUrl: './admin-listening-detail-page.html',
  styleUrl: './admin-listening-detail-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminListeningDetailPage {
  readonly exerciseId = input.required({ transform: numberAttribute });

  private readonly api = inject(ListeningApi);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  protected readonly kindLabel = LISTENING_KIND_LABEL;
  protected readonly statusLabel = PASSAGE_STATUS_LABEL;
  protected readonly formatSeconds = formatSeconds;
  protected readonly instruction = blankInstruction;
  protected readonly letters = 'ABCD';

  protected readonly item = rxResource({
    params: () => this.exerciseId(),
    stream: ({ params }) => this.api.adminGet(params),
  });
  protected readonly busy = signal(false);
  protected readonly confirmDelete = signal(false);

  protected publish(): void {
    this.run(this.api.adminPublish(this.exerciseId()), 'Đã publish bài nghe');
  }

  protected archive(): void {
    this.run(this.api.adminArchive(this.exerciseId()), 'Đã lưu trữ: học viên không còn thấy bài này');
  }

  protected remove(): void {
    this.busy.set(true);
    this.api.adminDelete(this.exerciseId()).subscribe({
      next: () => {
        this.toast.success('Đã xóa bài nghe');
        void this.router.navigate(['/admin/listening']);
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.confirmDelete.set(false);
        this.toast.error(errorMessage(error));
      },
    });
  }

  private run(call: Observable<AdminListening>, message: string): void {
    this.busy.set(true);
    call.subscribe({
      next: (updated) => {
        this.busy.set(false);
        this.item.set(updated);
        this.toast.success(message);
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.toast.error(errorMessage(error));
      },
    });
  }
}
