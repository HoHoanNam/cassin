import { ChangeDetectionStrategy, Component, input } from '@angular/core';

// [THÊM] Mỗi logo một id mask riêng: trang có nhiều logo (sidebar bị ẩn trên điện thoại + thanh trên cùng),
// dùng chung id thì logo đang hiện có thể trỏ vào mask nằm trong logo đang bị ẩn và mất phần khoét.
let nextMaskId = 0;

/**
 * Logo Cassin = biểu tượng + chữ.
 *
 * [SỬA] Biểu tượng: chú chim sẻ màu xanh bút bi đậu trên cành vàng (cành gợi dòng kẻ trong vở).
 * Cánh hình giọt đậm hơn thân, tách bằng một khe trắng; ngực vàng trăng, cùng tông với theme tối.
 * Chữ "Cassin" viết tay (Patrick Hand), cùng kiểu chữ tiêu đề của app.
 *
 * variant "light": dùng trên nền tối (chân trang landing) → chữ trắng.
 * Logo vẽ bằng SVG ngay trong HTML: nét sắc ở mọi kích thước, đổi màu bằng CSS, không tải thêm file.
 */
@Component({
  selector: 'app-logo',
  templateUrl: './logo.html',
  styleUrl: './logo.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Logo {
  protected readonly maskId = `cassin-logo-cut-${nextMaskId++}`;

  /** Chiều cao biểu tượng (px). Chữ tự co theo. */
  readonly size = input(32);
  readonly showWordmark = input(true);
  readonly variant = input<'default' | 'light'>('default');
}
