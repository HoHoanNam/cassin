/** [THÊM] Chat tư vấn học viên ↔ admin. Khớp các DTO trong backend com.cassin.chat.dto. */

/** Khớp ChatMessageResponse. */
export interface ChatMessage {
  id: number;
  conversationId: number;
  fromAdmin: boolean;
  senderName: string;
  body: string;
  createdAt: string;
  /** Mã tạm người gửi tự sinh; chỉ có trong tin vừa gửi (để thay bong bóng "đang gửi"). */
  clientId: string | null;
}

/** Tin trên giao diện: tin thật, hoặc tin đang gửi / gửi lỗi (chưa có id thật). */
export interface ChatBubble extends Omit<ChatMessage, 'id'> {
  /** Tin chưa được máy chủ xác nhận dùng id âm tạm thời. */
  id: number;
  status: 'sent' | 'sending' | 'failed';
}

/** Khớp ChatThreadResponse: 1 trang lịch sử, cũ → mới. */
export interface ChatThread {
  conversationId: number | null;
  messages: ChatMessage[];
  hasMore: boolean;
  unread: number;
  /** Người xem đã đọc tới tin id nào. */
  myLastReadId: number;
  /** Phía bên kia đã đọc tới tin id nào ("Đã xem"). */
  otherLastReadId: number;
  adminOnline: boolean;
}

/** Khớp InboxItemResponse: 1 dòng hộp thư admin. */
export interface InboxItem {
  conversationId: number;
  userId: number;
  displayName: string;
  email: string;
  avatarUrl: string | null;
  lastMessageAt: string;
  lastMessagePreview: string;
  lastMessageFromAdmin: boolean;
  unread: number;
  userLastReadId: number;
}

/** Khớp ChatEvent: sự kiện realtime nhận qua WebSocket. */
export interface ChatEvent {
  type: 'MESSAGE' | 'TYPING' | 'READ' | 'PRESENCE';
  conversationId?: number;
  message?: ChatMessage;
  /** MESSAGE/TYPING: do admin gửi? READ: admin đọc? */
  fromAdmin?: boolean;
  lastReadId?: number;
  adminOnline?: boolean;
}

/** Lỗi nghiệp vụ gửi về /user/queue/errors (cùng dạng ErrorResponse của REST). */
export interface ChatError {
  code: string;
  message: string;
}

export const CHAT_MAX_LENGTH = 2000;
export const CHAT_PAGE_SIZE = 30;
/** Hết thời gian này mà máy chủ chưa xác nhận thì coi như gửi lỗi (cho bấm gửi lại). */
export const CHAT_SEND_TIMEOUT_MS = 10_000;
/** "Đang soạn tin..." tự tắt nếu không nhận thêm tín hiệu. */
export const CHAT_TYPING_TTL_MS = 4_000;
/** Gửi tín hiệu "đang soạn" tối đa 1 lần mỗi khoảng này. */
export const CHAT_TYPING_THROTTLE_MS = 2_000;
