import { DestroyRef, Injectable, effect, inject, signal } from '@angular/core';
import { Client, IMessage } from '@stomp/stompjs';
import { Observable, Subject, firstValueFrom } from 'rxjs';

import { AuthStore } from '../auth/auth.store';
import { TokenRefresher } from '../auth/token-refresher';
import { APP_ENV } from '../config/app-env';
import { ChatError, ChatEvent } from '../models/chat.models';

/** Chat chỉ chạy với backend thật (chế độ mock không có máy chủ WebSocket). */
export const CHAT_ENABLED = !APP_ENV.useMockApi;

/** Kết nối lại sau khi rớt mạng / máy chủ khởi động lại. */
const RECONNECT_DELAY_MS = 3_000;
/** Khớp HEARTBEAT_MS ở ChatWebSocketConfig: 2 phía cùng "ping" nhau mỗi 10 giây. */
const HEARTBEAT_MS = 10_000;

export type SocketState = 'idle' | 'connecting' | 'connected' | 'reconnecting';

/**
 * [THÊM] MỘT kết nối STOMP cho cả tab, tự mở khi đăng nhập và tự đóng khi đăng xuất.
 *
 *   AuthStore.user() ──effect──▶ activate() ─┐
 *                                            ▼
 *   beforeConnect: token sắp hết hạn? → refresh → CONNECT {Authorization: Bearer ...}
 *                                            ▼
 *   onConnect: SUBSCRIBE /user/queue/chat, /user/queue/errors, /topic/chat/presence (+ /topic/admin/chat nếu admin)
 *                                            ▼
 *   events$ ◀── mọi khung nhận được (ChatStore / AdminInboxStore lắng nghe)
 *
 * Rớt kết nối: stompjs tự thử lại mỗi 3 giây. Kết nối lại xong bắn connected$ để các store
 * tải lại lịch sử qua REST (bù những tin có thể đã lỡ trong lúc mất kết nối).
 */
@Injectable({ providedIn: 'root' })
export class ChatSocket {
  private readonly store = inject(AuthStore);
  private readonly refresher = inject(TokenRefresher);

  private readonly eventsSubject = new Subject<ChatEvent>();
  private readonly errorsSubject = new Subject<ChatError>();
  private readonly connectedSubject = new Subject<void>();
  private client: Client | null = null;
  private everConnected = false;
  private forceRefresh = false;

  readonly state = signal<SocketState>('idle');
  readonly events$: Observable<ChatEvent> = this.eventsSubject.asObservable();
  readonly errors$: Observable<ChatError> = this.errorsSubject.asObservable();
  /** Mỗi lần kết nối (lần đầu và mỗi lần nối lại) thành công. */
  readonly connected$: Observable<void> = this.connectedSubject.asObservable();

  constructor() {
    if (!CHAT_ENABLED) {
      return;
    }
    // Đổi tài khoản (đăng xuất → đăng nhập người khác) cũng phải nối lại với danh tính mới.
    // Chỉ phản ứng khi ĐỔI NGƯỜI (id / role), không phải mỗi lần sửa tên hay avatar.
    let current: string | null = null;
    effect(() => {
      const user = this.store.user();
      const key = user ? `${user.id}:${user.role}` : null;
      if (key === current) {
        return;
      }
      current = key;
      this.stop();
      if (user) {
        this.start(user.role === 'ADMIN');
      }
    });
    inject(DestroyRef).onDestroy(() => this.stop());
  }

  /** Gửi một khung STOMP tới /app/{destination}. Trả false nếu đang mất kết nối. */
  publish(destination: 'chat.send' | 'chat.typing' | 'chat.read', body: object): boolean {
    if (!this.client?.connected) {
      return false;
    }
    this.client.publish({ destination: `/app/${destination}`, body: JSON.stringify(body) });
    return true;
  }

  private start(isAdmin: boolean): void {
    this.everConnected = false;
    this.state.set('connecting');
    const client = new Client({
      brokerURL: socketUrl(),
      reconnectDelay: RECONNECT_DELAY_MS,
      heartbeatIncoming: HEARTBEAT_MS,
      heartbeatOutgoing: HEARTBEAT_MS,
      // Chạy TRƯỚC MỖI lần kết nối (kể cả nối lại): luôn dùng access token còn hạn.
      beforeConnect: async () => {
        if (this.forceRefresh || this.store.accessTokenExpired(30_000)) {
          this.forceRefresh = false;
          try {
            await firstValueFrom(this.refresher.refresh());
          } catch {
            // Refresh thất bại = phiên đã hết, TokenRefresher đã đăng xuất → effect ở trên sẽ dừng socket.
          }
        }
        client.connectHeaders = { Authorization: `Bearer ${this.store.token() ?? ''}` };
      },
      onConnect: () => {
        // Subscription tự hủy khi client đóng; nối lại thì onConnect chạy lại và subscribe lại từ đầu.
        const toEvents = (frame: IMessage) => this.emit(this.eventsSubject, frame);
        client.subscribe('/user/queue/chat', toEvents);
        client.subscribe('/topic/chat/presence', toEvents);
        client.subscribe('/user/queue/errors', (frame) => this.emit(this.errorsSubject, frame));
        if (isAdmin) {
          client.subscribe('/topic/admin/chat', toEvents);
        }
        this.everConnected = true;
        this.state.set('connected');
        this.connectedSubject.next();
      },
      // Máy chủ từ chối CONNECT (thường là token hết hạn sớm hơn đồng hồ máy này nghĩ):
      // lần nối lại kế tiếp bắt buộc lấy token mới.
      onStompError: () => {
        this.forceRefresh = true;
      },
      onWebSocketClose: () => {
        if (this.client === client) {
          this.state.set(this.everConnected ? 'reconnecting' : 'connecting');
        }
      },
    });
    this.client = client;
    client.activate();
  }

  private stop(): void {
    const client = this.client;
    this.client = null;
    this.state.set('idle');
    void client?.deactivate(); // mỗi Client độc lập: không cần chờ cái cũ đóng xong mới mở cái mới
  }

  private emit<T>(subject: Subject<T>, frame: IMessage): void {
    try {
      subject.next(JSON.parse(frame.body) as T);
    } catch {
      // Khung không phải JSON: bỏ qua, không làm sập cả luồng.
    }
  }
}

/** ws://host/ws khi chạy http, wss:// khi chạy https. Cùng origin với trang (dev đi qua proxy.conf.json). */
function socketUrl(): string {
  const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${protocol}//${location.host}/ws`;
}
