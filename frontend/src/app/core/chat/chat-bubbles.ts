import { ChatBubble, ChatMessage } from '../models/chat.models';

/**
 * [THÊM] Các phép trên danh sách bong bóng chat, dùng chung cho học viên (ChatStore) và admin (AdminInboxStore).
 * Hàm thuần: nhận mảng, trả mảng MỚI (signal chỉ báo thay đổi khi tham chiếu đổi).
 */

let tempId = 0;

/** Mã tạm cho tin đang gửi. Ưu tiên randomUUID; trình duyệt cũ / http không an toàn thì tự ghép. */
export function newClientId(): string {
  return globalThis.crypto?.randomUUID?.() ?? `c-${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

export function toBubble(message: ChatMessage): ChatBubble {
  return { ...message, status: 'sent' };
}

/** Bong bóng "đang gửi" hiện ngay khi bấm gửi, trước khi máy chủ xác nhận. id âm để không trùng tin thật. */
export function pendingBubble(conversationId: number, fromAdmin: boolean, body: string, clientId: string): ChatBubble {
  return {
    id: --tempId,
    conversationId,
    fromAdmin,
    senderName: '',
    body,
    createdAt: new Date().toISOString(),
    clientId,
    status: 'sending',
  };
}

/**
 * Nhận một tin thật từ máy chủ:
 *   - khớp clientId của bong bóng đang gửi → thay tại chỗ (không nhảy vị trí)
 *   - đã có id này rồi (nhận 2 lần, hoặc vừa tải REST) → bỏ qua
 *   - còn lại → thêm vào cuối
 */
export function receive(list: ChatBubble[], message: ChatMessage): ChatBubble[] {
  if (message.clientId) {
    const index = list.findIndex((b) => b.clientId === message.clientId && b.status !== 'sent');
    if (index >= 0) {
      const next = [...list];
      next[index] = toBubble(message);
      return next;
    }
  }
  if (list.some((b) => b.id === message.id)) {
    return list;
  }
  return [...list, toBubble(message)];
}

/** Tải lại trang mới nhất từ REST (lúc mở / nối lại), GIỮ các bong bóng đang gửi hoặc lỗi. */
export function replaceWithHistory(list: ChatBubble[], history: ChatMessage[]): ChatBubble[] {
  const unsent = list.filter((b) => b.status !== 'sent' && !history.some((m) => m.clientId && m.clientId === b.clientId));
  return [...history.map(toBubble), ...unsent];
}

/** Thêm trang tin CŨ hơn vào đầu danh sách. */
export function prependOlder(list: ChatBubble[], older: ChatMessage[]): ChatBubble[] {
  const known = new Set(list.map((b) => b.id));
  return [...older.filter((m) => !known.has(m.id)).map(toBubble), ...list];
}

export function setStatus(list: ChatBubble[], clientId: string, status: ChatBubble['status']): ChatBubble[] {
  return list.map((b) => (b.clientId === clientId && b.status !== 'sent' ? { ...b, status } : b));
}

/** Id tin thật mới nhất do phía bên kia gửi (để báo "đã đọc tới đây"). */
export function lastIdFrom(list: ChatBubble[], fromAdmin: boolean): number {
  for (let i = list.length - 1; i >= 0; i--) {
    if (list[i].status === 'sent' && list[i].fromAdmin === fromAdmin) {
      return list[i].id;
    }
  }
  return 0;
}

/** Số tin phía bên kia gửi có id > lastReadId (đếm trên những tin đang có). */
export function countAfter(list: ChatBubble[], fromAdmin: boolean, lastReadId: number): number {
  return list.filter((b) => b.status === 'sent' && b.fromAdmin === fromAdmin && b.id > lastReadId).length;
}
