import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { APP_ENV } from '../config/app-env';
import { ChatThread, CHAT_PAGE_SIZE, InboxItem } from '../models/chat.models';
import { PageResponse } from '../models/common.models';

/**
 * [THÊM] REST của chat: chỉ để TẢI dữ liệu (lịch sử, hộp thư). Gửi tin / đang soạn / đã đọc đi qua
 * WebSocket (ChatSocket). Không có bản mock: ở chế độ mock (npm run start:mock) chat bị ẩn,
 * vì không có máy chủ WebSocket để nói chuyện.
 */
@Injectable({ providedIn: 'root' })
export class ChatApi {
  private readonly http = inject(HttpClient);
  private readonly base = APP_ENV.apiBaseUrl;

  /** Học viên: lịch sử của chính mình. before = id tin cũ nhất đang có (tải thêm tin cũ hơn). */
  myThread(before?: number): Observable<ChatThread> {
    return this.http.get<ChatThread>(`${this.base}/chat/messages`, { params: pageParams(before) });
  }

  /** Admin: danh sách cuộc trò chuyện, mới nhất trước. */
  inbox(page = 0, size = 30): Observable<PageResponse<InboxItem>> {
    return this.http.get<PageResponse<InboxItem>>(`${this.base}/admin/chat/conversations`, {
      params: { page, size },
    });
  }

  /** Admin: lịch sử một cuộc trò chuyện. */
  adminThread(conversationId: number, before?: number): Observable<ChatThread> {
    return this.http.get<ChatThread>(`${this.base}/admin/chat/conversations/${conversationId}/messages`, {
      params: pageParams(before),
    });
  }

  /** Admin: tổng tin học viên gửi mà chưa admin nào đọc (badge tab Hộp thư). */
  adminUnread(): Observable<{ unread: number }> {
    return this.http.get<{ unread: number }>(`${this.base}/admin/chat/unread`);
  }
}

function pageParams(before?: number): Record<string, number> {
  return before ? { before, limit: CHAT_PAGE_SIZE } : { limit: CHAT_PAGE_SIZE };
}
