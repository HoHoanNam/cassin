import { DOCUMENT, Injectable, computed, inject, signal } from '@angular/core';

import { REVEAL_MS, circularReveal } from '../ui/circular-reveal';

export type Theme = 'light' | 'dark';

/** Khóa localStorage. index.html đọc cùng khóa này để đặt theme TRƯỚC khi Angular chạy (chống nháy sáng). */
export const THEME_STORAGE_KEY = 'cassin.theme';

/** Màu thanh trình duyệt trên điện thoại (thẻ meta theme-color) theo từng theme */
const THEME_COLOR: Record<Theme, string> = { light: '#fbfaf7', dark: '#0c1424' };

/** Thời gian hiệu ứng loang tròn */
export const THEME_REVEAL_MS = REVEAL_MS;

/**
 * [THÊM] Theme sáng / tối của cả app.
 *
 * - Người dùng chưa chọn → theo cài đặt sáng/tối của máy (và đổi theo khi máy đổi).
 * - Đã bấm nút → lưu lựa chọn vào localStorage, lần sau mở lại vẫn giữ.
 * - Đổi theme = đặt data-theme lên <html>; styles.scss khai báo bộ biến màu cho [data-theme='dark'].
 *
 * Bấm liên tục (vd. 100 lần): theme MONG MUỐN (signal `theme`) đổi NGAY lúc bấm, còn việc vẽ ra DOM
 * nằm trong hiệu ứng (có thể chạy trễ hoặc bị trình duyệt bỏ qua khi bấm dồn). Lần bấm sau luôn tính
 * từ theme mong muốn, không từ DOM → không có lần bấm nào bị "nuốt", kết quả cuối luôn đúng.
 */
@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly doc = inject(DOCUMENT);
  private readonly win = this.doc.defaultView;
  private readonly systemQuery = this.win?.matchMedia?.('(prefers-color-scheme: dark)') ?? null;

  /** Lựa chọn của người dùng; null = theo máy */
  private readonly chosen = signal<Theme | null>(this.readStored());
  private readonly systemDark = signal(this.systemQuery?.matches ?? false);

  /** Theme đang áp dụng (theo lựa chọn, nếu chưa chọn thì theo máy) */
  readonly theme = computed<Theme>(() => this.chosen() ?? (this.systemDark() ? 'dark' : 'light'));
  readonly isDark = computed(() => this.theme() === 'dark');

  constructor() {
    this.paint(this.theme());
    this.systemQuery?.addEventListener?.('change', (e) => {
      this.systemDark.set(e.matches);
      if (this.chosen() === null) this.paint(this.theme()); // máy đổi theme: đổi ngay, không hiệu ứng
    });
  }

  /**
   * Đảo sáng ↔ tối. origin: tâm vòng loang (thường là giữa nút vừa bấm), mặc định giữa màn hình.
   */
  toggle(origin?: { x: number; y: number }): void {
    const next: Theme = this.theme() === 'dark' ? 'light' : 'dark';
    this.chosen.set(next); // đổi NGAY → lần bấm kế tiếp tính đúng
    this.save(next);
    this.reveal(next, origin);
  }

  /** [SỬA] Hiệu ứng loang tròn dùng chung với đóng / mở sidebar (core/ui/circular-reveal.ts). */
  private reveal(next: Theme, origin?: { x: number; y: number }): void {
    circularReveal(this.doc, () => this.paint(next), origin);
  }

  private paint(theme: Theme): void {
    const root = this.doc.documentElement;
    root.dataset['theme'] = theme;
    this.doc.querySelector('meta[name="theme-color"]')?.setAttribute('content', THEME_COLOR[theme]);
  }

  private readStored(): Theme | null {
    try {
      const v = this.win?.localStorage?.getItem(THEME_STORAGE_KEY);
      return v === 'light' || v === 'dark' ? v : null;
    } catch {
      return null; // chế độ ẩn danh / chặn lưu trữ
    }
  }

  private save(theme: Theme): void {
    try {
      this.win?.localStorage?.setItem(THEME_STORAGE_KEY, theme);
    } catch {
      // không lưu được thì thôi: theme vẫn đổi trong phiên này
    }
  }
}
