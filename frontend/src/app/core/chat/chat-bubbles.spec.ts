import { describe, expect, it } from 'vitest';

import { ChatMessage } from '../models/chat.models';
import { countAfter, lastIdFrom, pendingBubble, prependOlder, receive, replaceWithHistory, setStatus, toBubble } from './chat-bubbles';

/** [THÊM] Ghép tin thật / tin đang gửi / lịch sử REST mà không trùng, không mất tin. */
describe('chat-bubbles', () => {
  const msg = (id: number, fromAdmin = false, clientId: string | null = null): ChatMessage => ({
    id, conversationId: 1, fromAdmin, senderName: '', body: `tin ${id}`, createdAt: '2026-12-18T12:00:00Z', clientId,
  });

  it('tin máy chủ xác nhận thay đúng bong bóng "đang gửi" tại chỗ', () => {
    const list = [toBubble(msg(1)), pendingBubble(1, false, 'xin chào', 'c-1'), toBubble(msg(2, true))];
    const next = receive(list, { ...msg(5, false, 'c-1'), body: 'xin chào' });
    expect(next.map((b) => b.id)).toEqual([1, 5, 2]);
    expect(next[1].status).toBe('sent');
  });

  it('nhận trùng một tin (2 tab, vừa tải REST) thì bỏ qua', () => {
    const list = [toBubble(msg(1)), toBubble(msg(2, true))];
    expect(receive(list, msg(2, true))).toBe(list);
    expect(receive(list, msg(3, true)).map((b) => b.id)).toEqual([1, 2, 3]);
  });

  it('tải lại lịch sử giữ tin đang gửi / lỗi, bỏ tin đã có trong lịch sử', () => {
    const list = [pendingBubble(1, false, 'a', 'c-a'), setStatus([pendingBubble(1, false, 'b', 'c-b')], 'c-b', 'failed')[0]];
    const next = replaceWithHistory(list, [msg(1), msg(2, false, 'c-a')]);
    expect(next.map((b) => b.clientId ?? b.id)).toEqual([1, 'c-a', 'c-b']);
    expect(next[2].status).toBe('failed');
  });

  it('thêm trang tin cũ vào đầu, không trùng', () => {
    const next = prependOlder([toBubble(msg(10)), toBubble(msg(11))], [msg(8), msg(9), msg(10)]);
    expect(next.map((b) => b.id)).toEqual([8, 9, 10, 11]);
  });

  it('đếm chưa đọc và tin cuối của phía bên kia chỉ tính tin thật', () => {
    const list = [toBubble(msg(1, true)), toBubble(msg(2)), toBubble(msg(3, true)), pendingBubble(1, true, 'x', 'c')];
    expect(countAfter(list, true, 1)).toBe(1);
    expect(lastIdFrom(list, true)).toBe(3);
    expect(lastIdFrom(list, false)).toBe(2);
  });
});
