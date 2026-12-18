/**
 * [THÊM] Hiệu ứng "loang tròn" dùng chung (đổi theme, đóng / mở sidebar).
 *
 *   1. Trình duyệt chụp ảnh giao diện CŨ.
 *   2. apply() đổi DOM sang trạng thái MỚI (phải đổi ĐỒNG BỘ ngay trong hàm này).
 *   3. Ảnh giao diện MỚI nằm trên, được mở dần bằng clip-path hình tròn từ `origin` (thường là nút vừa bấm).
 *
 *      ┌──────────────┐     ┌──────────────┐     ┌──────────────┐
 *      │  cũ          │  →  │  cũ  (mới)   │  →  │     mới      │
 *      │      ●       │     │    ◯◯◯◯      │     │              │
 *      └──────────────┘     └──────────────┘     └──────────────┘
 *
 * Trình duyệt không có View Transitions hoặc máy bật "giảm chuyển động" → đổi ngay, không hiệu ứng.
 * Bấm dồn liên tục: trình duyệt bỏ hiệu ứng cũ để chạy cái mới; trạng thái cuối luôn đúng vì apply() vẫn chạy.
 * CSS đi kèm: html.circle-reveal::view-transition-old/new(root) trong styles.scss.
 */
export const REVEAL_MS = 550;
const REVEAL_CLASS = 'circle-reveal';

interface ViewTransitionLike {
  ready: Promise<void>;
  finished: Promise<void>;
}

type DocumentWithTransitions = Document & { startViewTransition?: (cb: () => void) => ViewTransitionLike };

/** Số hiệu ứng đang chạy: chỉ gỡ class khi hiệu ứng CUỐI CÙNG xong. */
let running = 0;

export function circularReveal(doc: Document, apply: () => void, origin?: { x: number; y: number }): void {
  const win = doc.defaultView;
  const start = (doc as DocumentWithTransitions).startViewTransition;
  if (!start || !win || win.matchMedia?.('(prefers-reduced-motion: reduce)').matches) {
    apply();
    return;
  }

  const root = doc.documentElement;
  const w = win.innerWidth;
  const h = win.innerHeight;
  const x = origin?.x ?? w / 2;
  const y = origin?.y ?? h / 2;
  const radius = Math.hypot(Math.max(x, w - x), Math.max(y, h - y));

  running++;
  root.classList.add(REVEAL_CLASS);
  const vt = start.call(doc, apply);
  vt.ready
    .then(() => {
      root.animate(
        { clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${radius}px at ${x}px ${y}px)`] },
        { duration: REVEAL_MS, easing: 'cubic-bezier(.4, 0, .2, 1)', pseudoElement: '::view-transition-new(root)' },
      );
    })
    .catch(() => undefined); // bị hiệu ứng mới thay thế: không phải lỗi
  vt.finished
    .catch(() => undefined)
    .finally(() => {
      if (--running === 0) {
        root.classList.remove(REVEAL_CLASS);
      }
    });
}

/** Tâm của một phần tử (để vòng loang bắt đầu đúng từ nút vừa bấm). */
export function centerOf(element: Element | null | undefined): { x: number; y: number } | undefined {
  if (!element) {
    return undefined;
  }
  const r = element.getBoundingClientRect();
  return { x: r.left + r.width / 2, y: r.top + r.height / 2 };
}
