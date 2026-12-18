import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, debounceTime, firstValueFrom } from 'rxjs';

import { ChatApi } from '../api/chat.api';
import { AuthStore } from '../auth/auth.store';
import {
  CHAT_SEND_TIMEOUT_MS,
  CHAT_TYPING_THROTTLE_MS,
  CHAT_TYPING_TTL_MS,
  ChatBubble,
  ChatEvent,
  ChatMessage,
  InboxItem,
} from '../models/chat.models';
import { errorMessage } from '../models/common.models';
import { ToastService } from '../ui/toast.service';
import { lastIdFrom, newClientId, pendingBubble, prependOlder, receive, replaceWithHistory, setStatus } from './chat-bubbles';
import { CHAT_ENABLED, ChatSocket } from './chat-socket';

/**
 * [THÊM] Hộp thư của ADMIN: danh sách cuộc trò chuyện + cuộc đang mở.
 *
 *   /topic/admin/chat (mọi admin cùng nghe)
 *     MESSAGE từ học viên → đưa cuộc đó lên đầu, +1 chưa đọc (trừ khi đang mở đúng cuộc đó)
 *     MESSAGE từ admin    → admin khác trả lời: cập nhật xem trước, thêm vào khung nếu đang mở
 *     TYPING              → "đang soạn tin..." ở dòng của cuộc đó
 *     READ (admin)        → admin nào đó đã đọc: xóa số chưa đọc cho MỌI admin
 *     READ (học viên)     → "Đã xem" dưới tin admin
 */
@Injectable({ providedIn: 'root' })
export class AdminInboxStore {
  private readonly api = inject(ChatApi);
  private readonly socket = inject(ChatSocket);
  private readonly auth = inject(AuthStore);
  private readonly toast = inject(ToastService);

  readonly enabled = computed(() => CHAT_ENABLED && this.auth.isAdmin());
  readonly connection = this.socket.state;

  readonly items = signal<InboxItem[]>([]);
  readonly loading = signal(false);
  readonly loaded = signal(false);
  readonly failed = signal(false);
  /** Tổng tin chưa đọc mọi cuộc (badge tab Hộp thư). */
  readonly unreadTotal = signal(0);
  /** Cuộc trò chuyện đang có người gõ (id → hết hạn lúc nào). */
  readonly typingIn = signal<ReadonlySet<number>>(new Set());

  readonly selectedId = signal<number | null>(null);
  readonly bubbles = signal<ChatBubble[]>([]);
  readonly threadLoading = signal(false);
  readonly hasMore = signal(false);
  readonly loadingOlder = signal(false);

  readonly selected = computed(() => this.items().find((i) => i.conversationId === this.selectedId()) ?? null);
  readonly seenMessageId = computed(() => {
    const read = this.selected()?.userLastReadId ?? 0;
    const mine = this.bubbles().filter((b) => b.fromAdmin && b.status === 'sent' && b.id <= read);
    return mine.length ? mine[mine.length - 1].id : null;
  });

  /** Trang hộp thư đang mở trên màn hình (chỉ khi đó mới tự đánh dấu đã đọc). */
  private viewing = false;
  private lastTypingSentAt = 0;
  private readonly typingTimers = new Map<number, ReturnType<typeof setTimeout>>();
  private readonly refreshTotal$ = new Subject<void>();

  constructor() {
    if (!CHAT_ENABLED) {
      return;
    }
    const destroyRef = inject(DestroyRef);
    this.socket.connected$.pipe(takeUntilDestroyed(destroyRef)).subscribe(() => {
      if (this.enabled()) {
        this.refreshTotal$.next();
        if (this.viewing) {
          void this.loadInbox();
          const id = this.selectedId();
          if (id) {
            void this.loadThread(id);
          }
        }
      }
    });
    this.socket.events$.pipe(takeUntilDestroyed(destroyRef)).subscribe((event) => {
      if (this.enabled()) {
        this.onEvent(event);
      }
    });
    this.socket.errors$.pipe(takeUntilDestroyed(destroyRef)).subscribe((error) => {
      if (this.enabled()) {
        const pending = [...this.bubbles()].reverse().find((b) => b.status === 'sending');
        if (pending?.clientId) {
          this.bubbles.update((list) => setStatus(list, pending.clientId!, 'failed'));
        }
        this.toast.error(error.message);
      }
    });
    // Gộp nhiều sự kiện liền nhau thành 1 lần hỏi lại tổng chưa đọc.
    this.refreshTotal$.pipe(debounceTime(300), takeUntilDestroyed(destroyRef)).subscribe(() => {
      void firstValueFrom(this.api.adminUnread())
        .then((r) => this.unreadTotal.set(r.unread))
        .catch(() => undefined);
    });
    const onVisible = () => this.markReadIfVisible();
    document.addEventListener('visibilitychange', onVisible);
    destroyRef.onDestroy(() => document.removeEventListener('visibilitychange', onVisible));
  }

  /** Gọi khi vào khu quản trị: lấy số chưa đọc cho badge. */
  init(): void {
    if (this.enabled()) {
      this.refreshTotal$.next();
    }
  }

  /** Trang hộp thư mở / đóng. */
  setViewing(viewing: boolean): void {
    this.viewing = viewing;
    if (viewing) {
      void this.loadInbox();
    } else {
      this.selectedId.set(null);
      this.bubbles.set([]);
    }
  }

  async loadInbox(): Promise<void> {
    this.loading.set(true);
    this.failed.set(false);
    try {
      const page = await firstValueFrom(this.api.inbox(0, 50));
      this.items.set(page.content);
      this.loaded.set(true);
    } catch {
      this.failed.set(true);
    } finally {
      this.loading.set(false);
    }
  }

  async select(conversationId: number | null): Promise<void> {
    this.selectedId.set(conversationId);
    this.bubbles.set([]);
    this.hasMore.set(false);
    if (conversationId !== null) {
      await this.loadThread(conversationId);
    }
  }

  send(body: string): void {
    const conversationId = this.selectedId();
    const text = body.trim();
    if (!conversationId || !text) {
      return;
    }
    const clientId = newClientId();
    this.bubbles.update((list) => [...list, pendingBubble(conversationId, true, text, clientId)]);
    this.deliver(conversationId, text, clientId);
  }

  retry(clientId: string): void {
    const bubble = this.bubbles().find((b) => b.clientId === clientId);
    if (bubble) {
      this.bubbles.update((list) => setStatus(list, clientId, 'sending'));
      this.deliver(bubble.conversationId, bubble.body, clientId);
    }
  }

  typing(): void {
    const conversationId = this.selectedId();
    const now = Date.now();
    if (conversationId && now - this.lastTypingSentAt >= CHAT_TYPING_THROTTLE_MS) {
      this.lastTypingSentAt = now;
      this.socket.publish('chat.typing', { conversationId });
    }
  }

  async loadOlder(): Promise<void> {
    const conversationId = this.selectedId();
    const oldest = this.bubbles().find((b) => b.status === 'sent');
    if (!conversationId || !oldest || this.loadingOlder() || !this.hasMore()) {
      return;
    }
    this.loadingOlder.set(true);
    try {
      const page = await firstValueFrom(this.api.adminThread(conversationId, oldest.id));
      if (this.selectedId() === conversationId) {
        this.bubbles.update((list) => prependOlder(list, page.messages));
        this.hasMore.set(page.hasMore);
      }
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.loadingOlder.set(false);
    }
  }

  private deliver(conversationId: number, text: string, clientId: string): void {
    if (!this.socket.publish('chat.send', { conversationId, body: text, clientId })) {
      this.bubbles.update((list) => setStatus(list, clientId, 'failed'));
      return;
    }
    setTimeout(() => this.bubbles.update((list) => setStatus(list, clientId, 'failed')), CHAT_SEND_TIMEOUT_MS);
  }

  private async loadThread(conversationId: number): Promise<void> {
    this.threadLoading.set(true);
    try {
      const thread = await firstValueFrom(this.api.adminThread(conversationId));
      if (this.selectedId() !== conversationId) {
        return; // đã chọn cuộc khác trong lúc chờ
      }
      this.bubbles.update((list) => replaceWithHistory(list, thread.messages));
      this.hasMore.set(thread.hasMore);
      this.patchItem(conversationId, { userLastReadId: thread.otherLastReadId });
      this.markReadIfVisible();
    } catch (error) {
      this.toast.error(errorMessage(error));
    } finally {
      this.threadLoading.set(false);
    }
  }

  private onEvent(event: ChatEvent): void {
    const conversationId = event.conversationId;
    switch (event.type) {
      case 'MESSAGE':
        if (event.message) {
          this.onMessage(event.message);
        }
        break;
      case 'TYPING':
        if (!event.fromAdmin && conversationId) {
          this.showTyping(conversationId);
        }
        break;
      case 'READ':
        if (!conversationId) {
          break;
        }
        if (event.fromAdmin) {
          // Một admin (có thể chính mình ở tab khác) đã đọc cuộc này.
          this.patchItem(conversationId, { unread: 0 });
          this.refreshTotal$.next();
        } else {
          const item = this.items().find((i) => i.conversationId === conversationId);
          this.patchItem(conversationId, {
            userLastReadId: Math.max(item?.userLastReadId ?? 0, event.lastReadId ?? 0),
          });
        }
        break;
      case 'PRESENCE':
        break;
    }
  }

  private onMessage(message: ChatMessage): void {
    const conversationId = message.conversationId;
    if (!message.fromAdmin) {
      this.clearTyping(conversationId);
    }
    const isOpen = this.selectedId() === conversationId;
    if (isOpen) {
      this.bubbles.update((list) => receive(list, message));
    }
    const existing = this.items().find((i) => i.conversationId === conversationId);
    if (!existing) {
      // Học viên mới nhắn lần đầu: chưa có thông tin người dùng → tải lại danh sách.
      if (this.viewing) {
        void this.loadInbox();
      }
      if (!message.fromAdmin) {
        this.unreadTotal.update((n) => n + 1);
      }
      return;
    }
    const countAsUnread = !message.fromAdmin && !(isOpen && this.viewing && document.visibilityState === 'visible');
    const updated: InboxItem = {
      ...existing,
      lastMessageAt: message.createdAt,
      lastMessagePreview: message.body.replace(/\s+/g, ' ').slice(0, 120),
      lastMessageFromAdmin: message.fromAdmin,
      unread: countAsUnread ? existing.unread + 1 : existing.unread,
    };
    this.items.update((list) => [updated, ...list.filter((i) => i.conversationId !== conversationId)]);
    if (countAsUnread) {
      this.unreadTotal.update((n) => n + 1);
    }
    if (isOpen && !message.fromAdmin) {
      this.markReadIfVisible();
    }
  }

  private markReadIfVisible(): void {
    const conversationId = this.selectedId();
    if (!conversationId || !this.viewing || document.visibilityState !== 'visible') {
      return;
    }
    const last = lastIdFrom(this.bubbles(), false);
    const item = this.items().find((i) => i.conversationId === conversationId);
    if (last > 0 && (item?.unread ?? 1) > 0) {
      this.unreadTotal.update((n) => Math.max(0, n - (item?.unread ?? 0)));
      this.patchItem(conversationId, { unread: 0 });
      this.socket.publish('chat.read', { conversationId, lastMessageId: last });
    }
  }

  private patchItem(conversationId: number, patch: Partial<InboxItem>): void {
    this.items.update((list) => list.map((i) => (i.conversationId === conversationId ? { ...i, ...patch } : i)));
  }

  private showTyping(conversationId: number): void {
    this.typingIn.update((set) => new Set(set).add(conversationId));
    clearTimeout(this.typingTimers.get(conversationId));
    this.typingTimers.set(conversationId, setTimeout(() => this.clearTyping(conversationId), CHAT_TYPING_TTL_MS));
  }

  private clearTyping(conversationId: number): void {
    clearTimeout(this.typingTimers.get(conversationId));
    this.typingTimers.delete(conversationId);
    if (this.typingIn().has(conversationId)) {
      this.typingIn.update((set) => {
        const next = new Set(set);
        next.delete(conversationId);
        return next;
      });
    }
  }
}
