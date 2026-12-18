import { Injectable, computed, signal } from '@angular/core';

/** Khóa localStorage: nhớ sidebar đang đóng hay mở giữa các lần mở web. */
export const SIDEBAR_STORAGE_KEY = 'cassin.sidebar';
/** Rời chuột khỏi sidebar đang "ló ra" bao lâu thì thu lại (để lỡ tay trượt ra ngoài một chút không bị đóng ngay). */
const UNPEEK_DELAY_MS = 280;

/**
 * [THÊM] Trạng thái đóng / mở sidebar (chỉ màn hình ≥ 768px; điện thoại dùng thanh dưới đáy).
 *
 *   MỞ (mặc định)          ĐÓNG                         ĐÓNG + LÓ RA (peek)
 *   ┌────┬──────────┐      ┌─────────────────┐          ┌────┬────────────┐
 *   │ ▤  │ nội dung │  →   │ ☰  nội dung     │  rê sát  │ ▤  │ nội dung   │  sidebar nổi ĐÈ lên,
 *   │    │          │      │    rộng thêm    │  mép ─►  │    │ (không xê  │  nội dung đứng yên;
 *   └────┴──────────┘      └─────────────────┘  trái    └────┴─ dịch) ───┘  rời chuột là thu lại
 *
 * Đóng/mở: nút trên sidebar, nút ☰ góc trái trên, hoặc phím tắt Ctrl + \ (⌘ + \ trên Mac).
 * Lựa chọn đóng/mở được nhớ trong localStorage; "ló ra" thì không (chỉ là tạm thời).
 */
@Injectable({ providedIn: 'root' })
export class SidebarState {
  /** Người dùng đã đóng sidebar. */
  readonly collapsed = signal(readCollapsed());
  /** Đang đóng nhưng tạm trượt ra vì rê chuột sát mép trái. */
  readonly peeking = signal(false);
  /** Sidebar đang nhìn thấy được (mở hẳn hoặc đang ló ra). Ẩn thì phải `inert` để Tab không lọt vào. */
  readonly visible = computed(() => !this.collapsed() || this.peeking());

  private unpeekTimer: ReturnType<typeof setTimeout> | null = null;

  toggle(): void {
    this.setCollapsed(!this.collapsed());
  }

  setCollapsed(collapsed: boolean): void {
    this.cancelUnpeek();
    this.peeking.set(false);
    this.collapsed.set(collapsed);
    try {
      localStorage.setItem(SIDEBAR_STORAGE_KEY, collapsed ? 'collapsed' : 'expanded');
    } catch {
      // Chế độ ẩn danh / chặn lưu trữ: vẫn đóng mở được, chỉ là không nhớ cho lần sau.
    }
  }

  peek(): void {
    this.cancelUnpeek();
    if (this.collapsed()) {
      this.peeking.set(true);
    }
  }

  unpeekSoon(): void {
    if (!this.peeking()) {
      return;
    }
    this.cancelUnpeek();
    this.unpeekTimer = setTimeout(() => this.peeking.set(false), UNPEEK_DELAY_MS);
  }

  unpeekNow(): void {
    this.cancelUnpeek();
    this.peeking.set(false);
  }

  cancelUnpeek(): void {
    if (this.unpeekTimer !== null) {
      clearTimeout(this.unpeekTimer);
      this.unpeekTimer = null;
    }
  }
}

function readCollapsed(): boolean {
  try {
    return localStorage.getItem(SIDEBAR_STORAGE_KEY) === 'collapsed';
  } catch {
    return false;
  }
}
