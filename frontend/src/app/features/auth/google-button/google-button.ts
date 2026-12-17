import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  NgZone,
  afterNextRender,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { AuthApi } from '../../../core/api/auth.api';
import { AuthService } from '../../../core/auth/auth.service';
import { User } from '../../../core/models/user.models';
import { ThemeService } from '../../../core/theme/theme.service';
import { loadGoogleIdentity } from './google-identity';

/** Google chỉ cho nút rộng 200–400px. */
const MIN_WIDTH = 200;
const MAX_WIDTH = 400;

/**
 * [THÊM] Nút "Tiếp tục với Google" dùng chung cho trang đăng nhập và đăng ký.
 *
 *   1. Hỏi máy chủ GET /api/auth/config → không có googleClientId: KHÔNG hiện gì (kể cả dải "hoặc").
 *   2. Nạp thư viện Google, vẽ nút chính chủ của Google vào #slot.
 *   3. Người dùng chọn tài khoản trong popup Google → Google gọi callback với ID token (credential).
 *   4. Gửi credential lên POST /api/auth/google → nhận phiên đăng nhập → bắn (signedIn) cho trang cha.
 *
 * Nút do Google vẽ (iframe) nên không tự style được; chỉ chọn theme sáng/tối và độ rộng.
 */
@Component({
  selector: 'app-google-button',
  templateUrl: './google-button.html',
  styleUrl: './google-button.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoogleButton {
  /** Chữ trên nút: "Đăng nhập bằng Google" / "Đăng ký bằng Google" / "Tiếp tục với Google". */
  readonly text = input<'signin_with' | 'signup_with' | 'continue_with'>('continue_with');

  /** Đăng nhập Google thành công. */
  readonly signedIn = output<User>();
  /** Lỗi (mạng, token bị từ chối, ...): trang cha hiện thông báo. */
  readonly failed = output<unknown>();
  /** Đang gửi token lên máy chủ: trang cha có thể khóa form. */
  readonly busy = output<boolean>();

  private readonly api = inject(AuthApi);
  private readonly auth = inject(AuthService);
  private readonly theme = inject(ThemeService);
  private readonly zone = inject(NgZone);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly slot = viewChild.required<ElementRef<HTMLDivElement>>('slot');

  /** Chỉ hiện khối Google khi máy chủ đã bật và thư viện nạp xong. */
  protected readonly ready = signal(false);
  protected readonly pending = signal(false);

  private destroyed = false;

  constructor() {
    inject(DestroyRef).onDestroy(() => (this.destroyed = true));
    afterNextRender(() => void this.setUp());
  }

  private async setUp(): Promise<void> {
    try {
      const { googleClientId } = await firstValueFrom(this.api.config());
      if (!googleClientId || this.destroyed) {
        return;
      }
      const google = await loadGoogleIdentity();
      if (this.destroyed) {
        return;
      }
      google.initialize({
        client_id: googleClientId,
        ux_mode: 'popup',
        // Callback chạy NGOÀI Angular (do script Google gọi) → đưa về zone để giao diện cập nhật.
        callback: ({ credential }) => this.zone.run(() => this.submit(credential)),
      });
      this.ready.set(true);
      const width = Math.round(this.host.nativeElement.getBoundingClientRect().width);
      google.renderButton(this.slot().nativeElement, {
        type: 'standard',
        theme: this.theme.isDark() ? 'filled_black' : 'outline',
        size: 'large',
        text: this.text(),
        shape: 'rectangular',
        logo_alignment: 'center',
        locale: 'vi',
        width: Math.min(MAX_WIDTH, Math.max(MIN_WIDTH, width || MAX_WIDTH)),
      });
    } catch {
      // Không lấy được cấu hình / không tải được script Google: im lặng ẩn nút,
      // người dùng vẫn đăng nhập bằng email + mật khẩu như cũ.
      this.ready.set(false);
    }
  }

  private submit(credential: string): void {
    this.pending.set(true);
    this.busy.emit(true);
    this.auth.loginWithGoogle(credential).subscribe({
      next: (user) => {
        this.busy.emit(false);
        this.signedIn.emit(user);
      },
      error: (error: unknown) => {
        this.pending.set(false);
        this.busy.emit(false);
        this.failed.emit(error);
      },
    });
  }
}
