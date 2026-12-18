import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { firstValueFrom } from 'rxjs';

import { ChatApi } from '../api/chat.api';
import { AuthStore } from '../auth/auth.store';
import {
  CHAT_SEND_TIMEOUT_MS,
  CHAT_TYPING_THROTTLE_MS,
  CHAT_TYPING_TTL_MS,
  ChatBubble,
  ChatEvent,
} from '../models/chat.models';
import { errorMessage } from '../models/common.models';
import { ToastService } from '../ui/toast.service';
import {
  countAfter,
  lastIdFrom,
  newClientId,
  pendingBubble,
  prependOlder,
  receive,
  replaceWithHistory,
  setStatus,
} from './chat-bubbles';
import { CHAT_ENABLED, ChatSocket } from './chat-socket';

/**
 * [THÊM] Trạng thái khung chat của HỌC VIÊN (một cuộc trò chuyện với "Cassin hỗ trợ").
 *
 *   REST  GET /api/chat/messages  ──▶ lịch sử (lúc kết nối / nối lại / kéo lên xem tin cũ)
 *   WS    /user/queue/chat        ──▶ MESSAGE | TYPING | READ      ┐
 *   WS    /topic/chat/presence    ──▶ PRESENCE                       ├─▶ signals bên dưới ─▶ ChatWidget
 *   WS    /app/chat.send|typing|read ◀── send() / typing() / markRead() ┘
 *
 * Chưa đọc: đếm tin admin có id > myLastReadId. Mở khung chat (và tab đang hiện) = đọc hết.
 */
@Injectable({ providedIn: 'root' })
export class ChatStore {
  private readonly api = inject(ChatApi);
  private readonly socket = inject(ChatSocket);
  private readonly auth = inject(AuthStore);
  private readonly toast = inject(ToastService);

  readonly enabled = computed(() => CHAT_ENABLED && this.auth.user()?.role === 'USER');
  readonly connection = this.socket.state;

  readonly open = signal(false);
  readonly bubbles = signal<ChatBubble[]>([]);
  readonly conversationId = signal<number | null>(null);
  readonly loaded = signal(false);
  readonly loadingOlder = signal(false);
  readonly hasMore = signal(false);
  readonly adminOnline = signal(false);
  readonly adminTyping = signal(false);
  /** Admin đã đọc tới tin id nào ("Đã xem" dưới tin của mình). */
  readonly adminLastReadId = signal(0);
  /** Mình đã đọc tới tin admin id nào. */
  private readonly myLastReadId = signal(0);

  readonly unread = computed(() => countAfter(this.bubbles(), true, this.myLastReadId()));
  /** Tin cuối của mình mà admin đã đọc: hiện "Đã xem" dưới đúng tin này. */
  readonly seenMessageId = computed(() => {
    const read = this.adminLastReadId();
    const mine = this.bubbles().filter((b) => !b.fromAdmin && b.status === 'sent' && b.id <= read);
    return mine.length ? mine[mine.length - 1].id : null;
  });

  private typingTimer: ReturnType<typeof setTimeout> | null = null;
  private lastTypingSentAt = 0;

  constructor() {
    if (!CHAT_ENABLED) {
      return;
    }
    const destroyRef = inject(DestroyRef);
    this.socket.connected$.pipe(takeUntilDestroyed(destroyRef)).subscribe(() => {
      if (this.enabled()) {
        void this.reload();
      }
    });
    this.socket.events$.pipe(takeUntilDestroyed(destroyRef)).subscribe((event) => {
      if (this.enabled()) {
        this.onEvent(event);
      }
    });
    this.socket.errors$.pipe(takeUntilDestroyed(destroyRef)).subscribe((error) => {
      if (this.enabled()) {
        this.failPending();
        this.toast.error(error.message);
      }
    });
    // Quay lại tab khi khung chat đang mở → coi như đã đọc tin mới đến lúc vắng mặt.
    const onVisible = () => this.markReadIfVisible();
    document.addEventListener('visibilitychange', onVisible);
    destroyRef.onDestroy(() => document.removeEventListener('visibilitychange', onVisible));
  }

  toggle(): void {
    this.setOpen(!this.open());
  }

  setOpen(open: boolean): void {
    this.open.set(open);
    if (open) {
      this.markReadIfVisible();
    }
  }

  /** Gửi tin. Hiện bong bóng "đang gửi" ngay; máy chủ xác nhận thì thành tin thật, quá 10 giây thì báo lỗi. */
  send(body: string): void {
    const text = body.trim();
    if (!text) {
      return;
    }
    const clientId = newClientId();
    this.bubbles.update((list) => [...list, pendingBubble(this.conversationId() ?? 0, false, text, clientId)]);
    this.deliver(text, clientId);
  }

  /** Gửi lại tin bị lỗi (bấm "Thử lại" dưới bong bóng). */
  retry(clientId: string): void {
    const bubble = this.bubbles().find((b) => b.clientId === clientId);
    if (bubble) {
      this.bubbles.update((list) => setStatus(list, clientId, 'sending'));
      this.deliver(bubble.body, clientId);
    }
  }

  /** Báo "đang soạn tin", tối đa 1 lần / 2 giây (gõ liên tục không làm ngập máy chủ). */
  typing(): void {
    const now = Date.now();
    if (now - this.lastTypingSentAt >= CHAT_TYPING_THROTTLE_MS) {
      this.lastTypingSentAt = now;
      this.socket.publish('chat.typing', {});
    }
  }

  async loadOlder(): Promise<void> {
    const oldest = this.bubbles().find((b) => b.status === 'sent');
    if (!oldest || this.loadingOlder() || !this.hasMore()) {
      return;
    }
    this.loadingOlder.set(true);
    try {
      const page = await firstValueFrom(this.api.myThread(oldest.id));
      this.bubbles.update((list) => prependOlder(list, page.messages));
      this.hasMore.set(page.hasMore);
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.loadingOlder.set(false);
    }
  }

  private deliver(text: string, clientId: string): void {
    if (!this.socket.publish('chat.send', { body: text, clientId })) {
      this.bubbles.update((list) => setStatus(list, clientId, 'failed'));
      return;
    }
    setTimeout(() => this.bubbles.update((list) => setStatus(list, clientId, 'failed')), CHAT_SEND_TIMEOUT_MS);
  }

  private async reload(): Promise<void> {
    try {
      const thread = await firstValueFrom(this.api.myThread());
      this.conversationId.set(thread.conversationId);
      this.bubbles.update((list) => replaceWithHistory(list, thread.messages));
      this.hasMore.set(thread.hasMore);
      this.adminOnline.set(thread.adminOnline);
      this.adminLastReadId.set(thread.otherLastReadId);
      this.myLastReadId.set(thread.myLastReadId ?? 0);
      this.loaded.set(true);
      this.markReadIfVisible();
    } catch {
      // Mất mạng lúc tải: lần nối lại sau sẽ thử tiếp.
    }
  }

  private onEvent(event: ChatEvent): void {
    switch (event.type) {
      case 'MESSAGE':
        if (event.message) {
          this.conversationId.set(event.message.conversationId);
          this.bubbles.update((list) => receive(list, event.message!));
          if (event.message.fromAdmin) {
            this.adminTyping.set(false);
            this.markReadIfVisible();
          }
        }
        break;
      case 'TYPING':
        if (event.fromAdmin) {
          this.showAdminTyping();
        }
        break;
      case 'READ':
        if (event.fromAdmin) {
          this.adminLastReadId.update((id) => Math.max(id, event.lastReadId ?? 0));
        } else {
          // Chính mình đọc ở tab khác.
          this.myLastReadId.update((id) => Math.max(id, event.lastReadId ?? 0));
        }
        break;
      case 'PRESENCE':
        this.adminOnline.set(!!event.adminOnline);
        break;
    }
  }

  private markReadIfVisible(): void {
    if (!this.open() || document.visibilityState !== 'visible') {
      return;
    }
    const last = lastIdFrom(this.bubbles(), true);
    if (last > this.myLastReadId()) {
      this.myLastReadId.set(last); // giảm badge ngay, không chờ máy chủ
      this.socket.publish('chat.read', { lastMessageId: last });
    }
  }

  private showAdminTyping(): void {
    this.adminTyping.set(true);
    if (this.typingTimer) {
      clearTimeout(this.typingTimer);
    }
    this.typingTimer = setTimeout(() => this.adminTyping.set(false), CHAT_TYPING_TTL_MS);
  }

  /** Máy chủ trả lỗi (tin trống / quá dài): đánh dấu lỗi tin đang gửi gần nhất. */
  private failPending(): void {
    const pending = [...this.bubbles()].reverse().find((b) => b.status === 'sending');
    if (pending?.clientId) {
      this.bubbles.update((list) => setStatus(list, pending.clientId!, 'failed'));
    }
  }
}
