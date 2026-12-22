import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { AdminInboxStore } from '../../../core/chat/admin-inbox.store';
import { OpenReportsStore } from '../../../core/state/open-reports.store';
import { Icon, IconName } from '../../../shared/ui/icon/icon';

interface AdminTab {
  label: string;
  icon: IconName;
  link: string;
  /** Nhãn ngắn cho điện thoại. [SỬA] 5 tab: thanh tab cuộn ngang được (overflow-x: auto) nếu màn quá hẹp */
  short: string;
  /** Tab "Tổng quan" (/admin) chỉ sáng khi đúng /admin, không sáng khi đang ở /admin/decks */
  exact: boolean;
  /** [THÊM] Hiện số báo lỗi đang chờ cạnh tab */
  showOpenReports?: boolean;
  /** [THÊM] Hiện số tin nhắn học viên chưa đọc cạnh tab */
  showInboxUnread?: boolean;
}

/**
 * Khung chung của khu vực quản trị: tiêu đề + thanh tab + nội dung trang con.
 * Nằm TRONG AppShell (vẫn có sidebar), chỉ thêm một tầng điều hướng riêng cho admin.
 */
@Component({
  selector: 'app-admin-layout',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Icon],
  templateUrl: './admin-layout.html',
  styleUrl: './admin-layout.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminLayout {
  protected readonly tabs: AdminTab[] = [
    { label: 'Tổng quan', short: 'Tổng quan', icon: 'chart', link: '/admin', exact: true },
    { label: 'Bộ từ hệ thống', short: 'Bộ từ', icon: 'decks', link: '/admin/decks', exact: false },
    { label: 'Ngữ pháp', short: 'Ngữ pháp', icon: 'grammar', link: '/admin/grammar', exact: false },
    { label: 'Bài đọc', short: 'Bài đọc', icon: 'book', link: '/admin/passages', exact: false }, // [THÊM]
    { label: 'Bài nghe', short: 'Nghe', icon: 'headphones', link: '/admin/listening', exact: false }, // [THÊM]
    // [THÊM]
    { label: 'Báo lỗi', short: 'Báo lỗi', icon: 'flag', link: '/admin/reports', exact: false, showOpenReports: true },
    // [THÊM] Chat tư vấn
    { label: 'Hộp thư', short: 'Hộp thư', icon: 'inbox', link: '/admin/inbox', exact: false, showInboxUnread: true },
    // [THÊM] Quản lý người dùng
    { label: 'Người dùng', short: 'Người dùng', icon: 'users', link: '/admin/users', exact: false },
  ];

  protected readonly openReports = inject(OpenReportsStore);
  protected readonly inbox = inject(AdminInboxStore);

  constructor() {
    this.inbox.init(); // [THÊM] lấy số tin chưa đọc cho badge tab Hộp thư
  }
}
