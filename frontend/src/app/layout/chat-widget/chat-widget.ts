import { ChangeDetectionStrategy, Component, ElementRef, computed, effect, inject, viewChild } from '@angular/core';

import { ChatStore } from '../../core/chat/chat.store';
import { ChatComposer } from '../../shared/chat/chat-composer/chat-composer';
import { ChatThread } from '../../shared/chat/chat-thread/chat-thread';
import { Icon } from '../../shared/ui/icon/icon';
import { Logo } from '../../shared/ui/logo/logo';

/** Câu hỏi gợi ý khi chưa nhắn tin nào: bấm là gửi luôn. */
const SUGGESTIONS = ['Cách ôn thẻ hiệu quả?', 'Mình gặp lỗi khi đăng nhập', 'Mình muốn góp ý tính năng'];

/**
 * [THÊM] Nút "Liên hệ" nổi ở góc dưới bên phải + khung chat với đội Cassin.
 *
 *                                         ┌──────────────────────┐
 *                                         │ 🐦 Cassin hỗ trợ   ✕ │ ● Đang trực tuyến
 *                                         │  ...tin nhắn...      │
 *                                         │ [ Nhập tin nhắn ] ➤ │
 *                                         └──────────────────────┘
 *                                                          ( 💬 )²  ← nút nổi, số tin chưa đọc
 *
 * Chỉ hiện với học viên (admin trả lời trong /admin/inbox) và khi chạy với backend thật.
 * Điện thoại: khung chat chiếm gần hết màn hình, nút nổi đặt trên thanh điều hướng dưới đáy.
 */
@Component({
  selector: 'app-chat-widget',
  imports: [ChatThread, ChatComposer, Icon, Logo],
  templateUrl: './chat-widget.html',
  styleUrl: './chat-widget.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown.escape)': 'onEscape()' },
})
export class ChatWidget {
  protected readonly chat = inject(ChatStore);
  protected readonly suggestions = SUGGESTIONS;

  private readonly composer = viewChild(ChatComposer);
  private readonly fab = viewChild<ElementRef<HTMLButtonElement>>('fab');

  protected readonly unreadLabel = computed(() => {
    const unread = this.chat.unread();
    return unread > 9 ? '9+' : String(unread);
  });
  protected readonly statusText = computed(() => {
    const connection = this.chat.connection();
    if (connection === 'reconnecting') {
      return 'Đang kết nối lại...';
    }
    if (connection === 'connecting') {
      return 'Đang kết nối...';
    }
    return this.chat.adminOnline() ? 'Đang trực tuyến' : 'Thường trả lời trong vài giờ';
  });

  constructor() {
    // Mở khung → đưa con trỏ vào ô nhập ngay.
    effect(() => {
      if (this.chat.open()) {
        queueMicrotask(() => this.composer()?.focus());
      }
    });
  }

  protected close(): void {
    this.chat.setOpen(false);
    this.fab()?.nativeElement.focus(); // trả focus về nút đã mở khung (người dùng bàn phím)
  }

  protected onEscape(): void {
    if (this.chat.open()) {
      this.close();
    }
  }
}
