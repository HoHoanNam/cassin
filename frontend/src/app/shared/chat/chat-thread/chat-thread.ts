import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  Injector,
  afterNextRender,
  computed,
  effect,
  inject,
  input,
  output,
  untracked,
  viewChild,
} from '@angular/core';

import { ChatBubble } from '../../../core/models/chat.models';

/** Hai tin liên tiếp cùng người gửi cách nhau dưới 5 phút thì gộp nhóm (chỉ tin cuối nhóm hiện giờ). */
const GROUP_GAP_MS = 5 * 60_000;
/** Đang cách đáy dưới mức này thì coi như "đang xem tin mới nhất" → tin mới tới tự cuộn xuống. */
const STICK_TO_BOTTOM_PX = 80;

interface Row {
  bubble: ChatBubble;
  mine: boolean;
  /** Dòng ngày ("Hôm nay", "Hôm qua", 12/12/2026) hiện TRƯỚC tin này. */
  dayLabel: string | null;
  /** Tin cuối của một nhóm: hiện giờ gửi, bo góc kiểu "đuôi". */
  groupEnd: boolean;
  time: string;
}

/**
 * [THÊM] Danh sách tin nhắn, dùng chung cho khung chat của học viên và hộp thư admin.
 *
 *   ┌──────────── Xem tin cũ hơn ────────────┐
 *   │               — Hôm nay —               │
 *   │ ╭──────────╮                            │  tin phía bên kia: trái
 *   │ │ Chào bạn │ 09:12                      │
 *   │                        ╭─────────────╮  │  tin của mình: phải, màu brand
 *   │                  09:13 │ Cho mình hỏi│  │
 *   │                              Đã xem     │
 *   │ ● ● ●  (đang soạn tin)                  │
 *   └─────────────────────────────────────────┘
 *
 * Tự cuộn: tin mới tới khi đang ở gần đáy (hoặc tin của chính mình) → cuộn xuống đáy;
 * tải tin cũ thêm ở đầu → giữ nguyên chỗ đang đọc (không bị giật lên trên cùng).
 */
@Component({
  selector: 'app-chat-thread',
  templateUrl: './chat-thread.html',
  styleUrl: './chat-thread.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ChatThread {
  readonly bubbles = input.required<ChatBubble[]>();
  /** Người đang xem là admin? (quyết định tin nào là "của mình", nằm bên phải). */
  readonly viewerIsAdmin = input(false);
  /** Hiện "Đã xem" dưới tin này. */
  readonly seenMessageId = input<number | null>(null);
  readonly typing = input(false);
  readonly hasMore = input(false);
  readonly loadingOlder = input(false);
  /** Nhãn đọc cho trình đọc màn hình. */
  readonly label = input('Tin nhắn');

  readonly loadOlder = output<void>();
  readonly retry = output<string>();

  private readonly scroller = viewChild.required<ElementRef<HTMLDivElement>>('scroller');
  private readonly injector = inject(Injector);

  protected readonly rows = computed<Row[]>(() => {
    const list = this.bubbles();
    const viewerIsAdmin = this.viewerIsAdmin();
    return list.map((bubble, i) => {
      const previous = list[i - 1];
      const next = list[i + 1];
      const at = new Date(bubble.createdAt);
      const day = dayKey(at);
      return {
        bubble,
        mine: bubble.fromAdmin === viewerIsAdmin,
        dayLabel: !previous || dayKey(new Date(previous.createdAt)) !== day ? dayLabel(at) : null,
        groupEnd: !next || next.fromAdmin !== bubble.fromAdmin
          || new Date(next.createdAt).getTime() - at.getTime() > GROUP_GAP_MS
          || dayKey(new Date(next.createdAt)) !== day,
        time: at.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' }),
      };
    });
  });

  private firstId: number | null = null;
  private lastId: number | null = null;

  constructor() {
    effect(() => {
      const list = this.bubbles();
      const typing = this.typing();
      untracked(() => this.keepScroll(list, typing));
    });
  }

  private keepScroll(list: ChatBubble[], typing: boolean): void {
    const element = this.scroller().nativeElement;
    // Đo TRƯỚC khi Angular vẽ danh sách mới.
    const previousHeight = element.scrollHeight;
    const previousTop = element.scrollTop;
    const nearBottom = previousHeight - previousTop - element.clientHeight < STICK_TO_BOTTOM_PX;
    const first = list[0]?.id ?? null;
    const last = list[list.length - 1];
    const prepended = this.firstId !== null && first !== this.firstId && last?.id === this.lastId;
    const firstRender = this.lastId === null;
    const lastIsMine = !!last && last.fromAdmin === this.viewerIsAdmin() && last.status !== 'sent';
    this.firstId = first;
    this.lastId = last?.id ?? null;

    afterNextRender(
      () => {
        if (prepended) {
          element.scrollTop = element.scrollHeight - previousHeight + previousTop;
        } else if (firstRender || nearBottom || lastIsMine || typing) {
          element.scrollTop = element.scrollHeight;
        }
      },
      { injector: this.injector },
    );
  }
}

function dayKey(date: Date): string {
  return `${date.getFullYear()}-${date.getMonth()}-${date.getDate()}`;
}

function dayLabel(date: Date): string {
  const today = new Date();
  const yesterday = new Date(today);
  yesterday.setDate(today.getDate() - 1);
  if (dayKey(date) === dayKey(today)) {
    return 'Hôm nay';
  }
  if (dayKey(date) === dayKey(yesterday)) {
    return 'Hôm qua';
  }
  return date.toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' });
}
