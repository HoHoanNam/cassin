import { DOCUMENT, Injectable, inject, signal } from '@angular/core';


/** Khóa localStorage: nhớ sidebar đang đóng hay mở giữa các lần mở web. */
export const SIDEBAR_STORAGE_KEY = 'cassin.sidebar';
const SIDEBAR_TRANSITION_CLASS = 'sidebar-transition';

/**
 * [THÊM] Đóng / mở sidebar (chỉ màn hình ≥ 768px; điện thoại dùng thanh dưới đáy).
 *
 *   MỞ (layout gốc)                ĐÓNG (toàn màn hình)
 *   ┌────┬──────────────┐          ┌──────────────────────┐
 *   │ ▤  │ nội dung     │  ◀────▶  │ ▯  nội dung rộng ra  │
 *   │    │ 1 cột        │  loang   │    2 cột             │
 *   └────┴──────────────┘  tròn    └──────────────────────┘
 *
 * Hiệu ứng (View Transitions, cùng cơ chế với đổi theme nhưng kiểu chuyển động riêng cho đổi LAYOUT):
 *   - sidebar trượt ra bên trái khi đóng, trượt vào khi mở
 *   - vùng nội dung dời chỗ + giãn / co theo; ảnh layout cũ mờ dần để lộ layout mới bên dưới
 *     (nền vở không chớp, chữ không bị kéo giãn). CSS: html.sidebar-transition trong styles.scss.
 * (Loang tròn như đổi theme không hợp ở đây: hai layout khác nhau bị cắt ghép giữa chừng nhìn rất rối.)
 *
 * View Transition chụp ảnh "sau" NGAY khi hàm đổi trạng thái chạy xong, nên DOM phải đổi ĐỒNG BỘ:
 * ghi thẳng `data-sidebar` lên <html> (CSS ẩn / hiện dựa vào đó), không chờ Angular vẽ lại.
 * Signal `collapsed` đổi trước, ngay lúc bấm → bấm dồn liên tục vẫn ra đúng trạng thái cuối.
 */
@Injectable({ providedIn: 'root' })
export class SidebarState {
  private readonly doc = inject(DOCUMENT);

  readonly collapsed = signal(readCollapsed());

  constructor() {
    this.paint(this.collapsed());
  }

  /** Số hiệu ứng đang chạy: chỉ gỡ class khi hiệu ứng CUỐI CÙNG xong (bấm dồn liên tục). */
  private running = 0;

  /** Đảo đóng ↔ mở. */
  toggle(): void {
    const next = !this.collapsed();
    this.collapsed.set(next);
    save(next);
    this.transition(() => this.paint(next));
  }

  private transition(apply: () => void): void {
    const doc = this.doc as Document & { startViewTransition?: (cb: () => void) => { finished: Promise<void> } };
    const reduced = doc.defaultView?.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    if (!doc.startViewTransition || reduced) {
      apply(); // trình duyệt cũ / giảm chuyển động: đổi ngay
      return;
    }
    // Đặt tên view-transition cho sidebar + nội dung CHỈ trong lúc đóng/mở (qua class này),
    // để hiệu ứng chuyển trang của router vẫn là kiểu mờ dần mặc định.
    const root = doc.documentElement;
    this.running++;
    root.classList.add(SIDEBAR_TRANSITION_CLASS);
    doc
      .startViewTransition(apply)
      .finished.catch(() => undefined)
      .finally(() => {
        if (--this.running === 0) {
          root.classList.remove(SIDEBAR_TRANSITION_CLASS);
        }
      });
  }

  private paint(collapsed: boolean): void {
    this.doc.documentElement.dataset['sidebar'] = collapsed ? 'collapsed' : 'expanded';
  }
}

function readCollapsed(): boolean {
  try {
    return localStorage.getItem(SIDEBAR_STORAGE_KEY) === 'collapsed';
  } catch {
    return false;
  }
}

function save(collapsed: boolean): void {
  try {
    localStorage.setItem(SIDEBAR_STORAGE_KEY, collapsed ? 'collapsed' : 'expanded');
  } catch {
    // Chế độ ẩn danh / chặn lưu trữ: vẫn đóng mở được, chỉ là không nhớ cho lần sau.
  }
}
