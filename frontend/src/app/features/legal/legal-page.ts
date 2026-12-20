import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Logo } from '../../shared/ui/logo/logo';

export type LegalKind = 'privacy' | 'terms';

/**
 * [THÊM] Chính sách quyền riêng tư (/privacy) và Điều khoản sử dụng (/terms).
 * Google bắt buộc có 2 trang này (trên domain đã khai báo) trước khi cho "Publish app" đăng nhập bằng Google.
 * Trang công khai: không cần đăng nhập, ai cũng đọc được.
 */
@Component({
  selector: 'app-legal-page',
  imports: [RouterLink, Logo],
  templateUrl: './legal-page.html',
  styleUrl: './legal-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LegalPage {
  /** Lấy từ data của route (withComponentInputBinding) */
  readonly kind = input.required<LegalKind>();

  protected readonly contactEmail = 'appchsgame@gmail.com';
  protected readonly updatedAt = '20/12/2026';
}
