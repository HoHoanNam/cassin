import { ChangeDetectionStrategy, Component, input } from '@angular/core';

export type IconName =
  | 'today' | 'cards' | 'decks' | 'grammar' | 'history'
  | 'plus' | 'search' | 'close' | 'chevron-down' | 'chevron-left' | 'chevron-right'
  | 'check' | 'alert' | 'info' | 'edit' | 'trash' | 'logout' | 'refresh' | 'arrow-left' | 'flame' | 'reset'
  | 'shield' | 'user' | 'eye' | 'users' | 'chart' | 'library' | 'scan' | 'upload' | 'download' | 'file'
  | 'flag' | 'target' | 'shuffle' | 'type'
  | 'monitor' | 'phone' // [THÊM] thiết bị đang đăng nhập
  | 'book' | 'bulb' // [THÊM] bài đọc hiểu, nút gợi ý
  | 'trophy' | 'lock' // [THÊM] huy hiệu
  | 'volume' | 'sun' // [THÊM] phát âm, từ của ngày
  | 'moon' // [THÊM] nút đổi sang giao diện tối
  | 'chat' | 'send' | 'inbox' // [THÊM] chat tư vấn
  | 'sidebar' // [THÊM] nút đóng / mở sidebar
  | 'headphones' | 'play' | 'pause' | 'replay' // [THÊM] luyện nghe
  | 'mail' | 'google' | 'unlock'; // [THÊM] quản lý người dùng

/**
 * Icon nét mảnh (stroke) vẽ bằng SVG, dùng chung cả app.
 * Luôn có aria-hidden: icon chỉ để trang trí, chữ bên cạnh mới mang nghĩa.
 * Nút CHỈ có icon (không chữ) thì phải tự ghi aria-label trên nút.
 */
@Component({
  selector: 'app-icon',
  templateUrl: './icon.html',
  styleUrl: './icon.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { 'aria-hidden': 'true' },
})
export class Icon {
  readonly name = input.required<IconName>();
  readonly size = input(20);
  readonly strokeWidth = input(1.8);
}
