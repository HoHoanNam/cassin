import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject } from '@angular/core';

import { AdminInboxStore } from '../../../core/chat/admin-inbox.store';
import { InboxItem } from '../../../core/models/chat.models';
import { ChatComposer } from '../../../shared/chat/chat-composer/chat-composer';
import { ChatThread } from '../../../shared/chat/chat-thread/chat-thread';
import { EmptyState } from '../../../shared/ui/empty-state/empty-state';
import { ErrorState } from '../../../shared/ui/error-state/error-state';
import { Icon } from '../../../shared/ui/icon/icon';
import { Skeleton } from '../../../shared/ui/skeleton/skeleton';

/**
 * [THÊM] Hộp thư admin: /admin/inbox
 *
 *   ┌─────────────── danh sách ───────────────┬──────────── cuộc đang mở ────────────┐
 *   │ (L) Lan Nguyễn        09:12      (2)   │ Lan Nguyễn · lan@gmail.com            │
 *   │     Cho mình hỏi gói Pro...              │   ...tin nhắn...                      │
 *   │ (H) Hùng              hôm qua           │                                       │
 *   │     Bạn: Đã sửa rồi nhé                  │ [ Trả lời... ]                    ➤  │
 *   └──────────────────────────────────────────┴───────────────────────────────────────┘
 *
 * Điện thoại: chỉ hiện 1 cột: danh sách, bấm vào thì sang cuộc trò chuyện (có nút quay lại).
 */
@Component({
  selector: 'app-admin-inbox-page',
  imports: [ChatThread, ChatComposer, EmptyState, ErrorState, Icon, Skeleton],
  templateUrl: './admin-inbox-page.html',
  styleUrl: './admin-inbox-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminInboxPage {
  protected readonly inbox = inject(AdminInboxStore);

  protected readonly connectionWarning = computed(() => {
    switch (this.inbox.connection()) {
      case 'reconnecting':
        return 'Mất kết nối, đang thử kết nối lại... Tin mới sẽ hiện khi kết nối lại.';
      case 'connecting':
        return 'Đang kết nối...';
      default:
        return null;
    }
  });

  constructor() {
    this.inbox.setViewing(true);
    inject(DestroyRef).onDestroy(() => this.inbox.setViewing(false));
  }

  protected initial(item: InboxItem): string {
    return (item.displayName || item.email).trim().charAt(0).toUpperCase();
  }

  protected shortTime(value: string): string {
    const date = new Date(value);
    const now = new Date();
    if (date.toDateString() === now.toDateString()) {
      return date.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
    }
    const yesterday = new Date(now);
    yesterday.setDate(now.getDate() - 1);
    if (date.toDateString() === yesterday.toDateString()) {
      return 'Hôm qua';
    }
    return date.toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit' });
  }
}
