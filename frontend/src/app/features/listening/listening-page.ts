import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';

import { ListeningApi } from '../../core/api/listening.api';
import { CEFR_LEVELS, CefrLevel } from '../../core/models/grammar.models';
import { ListeningSummary, formatSeconds } from '../../core/models/listening.models';
import { ErrorState } from '../../shared/ui/error-state/error-state';
import { EmptyState } from '../../shared/ui/empty-state/empty-state';
import { Icon } from '../../shared/ui/icon/icon';
import { LevelBadge } from '../../shared/ui/level-badge/level-badge';
import { ScoreStamp } from '../../shared/ui/score-stamp/score-stamp';
import { Skeleton } from '../../shared/ui/skeleton/skeleton';

interface ClipGroup {
  level: CefrLevel;
  clips: ListeningSummary[];
  done: number;
  /** Bài đầu tiên chưa làm, để nút "Nghe tiếp" */
  next: ListeningSummary | null;
}

/**
 * [THÊM] Trang Luyện nghe, hai phần:
 *   - Nghe theo chủ đề: mỗi chủ đề IELTS một bài 1–2 phút, 5 câu hỏi
 *   - Nghe nhanh: theo từng trình độ, mỗi bài ≤ 30 giây, 1 câu hỏi; có thanh tiến độ "đã làm x / 20"
 * Tải MỘT lần toàn bộ bài đã publish (vài trăm dòng nhẹ), lọc trình độ ngay trên trình duyệt.
 */
@Component({
  selector: 'app-listening-page',
  imports: [RouterLink, EmptyState, ErrorState, Icon, LevelBadge, ScoreStamp, Skeleton],
  templateUrl: './listening-page.html',
  styleUrl: './listening-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ListeningPage {
  private readonly api = inject(ListeningApi);

  protected readonly levels = CEFR_LEVELS;
  protected readonly level = signal<CefrLevel | null>(loadLevel());
  protected readonly formatSeconds = formatSeconds;

  protected readonly all = rxResource({ stream: () => this.api.list(null, null) });

  private readonly visible = computed(() => {
    const items = this.all.hasValue() ? this.all.value() : [];
    const level = this.level();
    return level ? items.filter((i) => i.level === level) : items;
  });

  protected readonly topics = computed(() => this.visible().filter((i) => i.kind === 'TOPIC'));

  protected readonly clipGroups = computed<ClipGroup[]>(() =>
    this.levels
      .map((level) => {
        const clips = this.visible().filter((i) => i.kind === 'CLIP' && i.level === level);
        return {
          level,
          clips,
          done: clips.filter((c) => c.attempts > 0).length,
          next: clips.find((c) => c.attempts === 0) ?? null,
        };
      })
      .filter((g) => g.clips.length > 0),
  );

  /** Chế độ "Tất cả": mỗi trình độ thu gọn còn thanh tiến độ, bấm mới mở danh sách 20 bài. */
  protected readonly expanded = signal<ReadonlySet<CefrLevel>>(new Set());

  protected isOpen(level: CefrLevel): boolean {
    return this.level() !== null || this.expanded().has(level);
  }

  protected toggleGroup(level: CefrLevel): void {
    this.expanded.update((set) => {
      const next = new Set(set);
      if (!next.delete(level)) {
        next.add(level);
      }
      return next;
    });
  }

  protected pickLevel(level: CefrLevel | null): void {
    this.level.set(level);
    try {
      localStorage.setItem(LEVEL_KEY, level ?? '');
    } catch {
      // trình duyệt chặn lưu: bỏ qua, chỉ là ghi nhớ bộ lọc
    }
  }
}

const LEVEL_KEY = 'cassin.listening.level';

function loadLevel(): CefrLevel | null {
  try {
    const saved = localStorage.getItem(LEVEL_KEY);
    return (CEFR_LEVELS as readonly string[]).includes(saved ?? '') ? (saved as CefrLevel) : null;
  } catch {
    return null;
  }
}
