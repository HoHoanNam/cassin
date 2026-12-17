import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  NgZone,
  afterNextRender,
  computed,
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
import { loadGoogleIdentity } from './google-identity';

/** Google chỉ cho nút rộng 200–400px. */
const MIN_WIDTH = 200;
const MAX_WIDTH = 400;

const LABELS = {
  signin_with: 'Đăng nhập bằng Google',
  signup_with: 'Đăng ký bằng Google',
  continue_with: 'Tiếp tục với Google',
} as const;

/**
 * [THÊM] Nút "Tiếp tục với Google" dùng chung cho trang đăng nhập và đăng ký.
 *
 *   1. Hỏi máy chủ GET /api/auth/config → không có googleClientId: KHÔNG hiện gì (kể cả dải "hoặc").
 *   2. Nạp thư viện Google, vẽ nút chính chủ của Google vào #slot.
 *   3. Người dùng chọn tài khoản trong popup Google → Google gọi callback với ID token (credential).
 *   4. Gửi credential lên POST /api/auth/google → nhận phiên đăng nhập → bắn (signedIn) cho trang cha.
 *
 * [SỬA] Nút Google tự vẽ (iframe) thì không style được và không đổi màu khi đổi theme, nên dùng 2 lớp:
 *
 *   ┌───────────── .button (52px, cao bằng ô nhập) ─────────────┐
 *   │  .face  : nút vẽ bằng CSS của Cassin → đổi theme tức thì   │  ← người dùng NHÌN thấy
 *   │  .slot  : nút thật của Google, trong suốt, phóng phủ kín  │  ← người dùng BẤM trúng
 *   └────────────────────────────────────────────────────────────┘
 *
 * Bấm vẫn đi qua thư viện của Google (popup chọn tài khoản, ID token) nên luồng đăng nhập không đổi.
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
  private readonly zone = inject(NgZone);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly slot = viewChild.required<ElementRef<HTMLDivElement>>('slot');

  protected readonly label = computed(() => LABELS[this.text()]);

  /** Chỉ hiện khối Google khi máy chủ đã bật và thư viện nạp xong. */
  protected readonly ready = signal(false);
  protected readonly pending = signal(false);

  private destroyed = false;

  private resizeObserver: ResizeObserver | null = null;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.destroyed = true;
      this.resizeObserver?.disconnect();
    });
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
      const slot = this.slot().nativeElement;
      const width = Math.round(this.host.nativeElement.getBoundingClientRect().width);
      google.renderButton(slot, {
        type: 'standard',
        theme: 'outline', // không nhìn thấy (trong suốt), chỉ để nhận click
        size: 'large',
        text: this.text(),
        shape: 'rectangular',
        logo_alignment: 'center',
        locale: 'vi',
        width: Math.min(MAX_WIDTH, Math.max(MIN_WIDTH, width || MAX_WIDTH)),
      });
      this.coverFace(slot);
    } catch {
      // Không lấy được cấu hình / không tải được script Google: im lặng ẩn nút,
      // người dùng vẫn đăng nhập bằng email + mật khẩu như cũ.
      this.ready.set(false);
    }
  }

  /**
   * Phóng nút Google (tối đa 400×44px) cho phủ kín khung .button (rộng bằng form, cao 52px).
   * Theo dõi cả 2: iframe Google nạp xong mới có kích thước thật; khung đổi rộng khi xoay màn hình.
   */
  private coverFace(slot: HTMLDivElement): void {
    const frame = slot.parentElement;
    if (!frame || typeof ResizeObserver === 'undefined') {
      return;
    }
    const fit = () => {
      // offsetWidth/Height: kích thước TRƯỚC transform, nên tính lại nhiều lần vẫn ra cùng kết quả.
      const w = slot.offsetWidth;
      const h = slot.offsetHeight;
      if (w > 0 && h > 0) {
        slot.style.transform = `scale(${frame.clientWidth / w}, ${frame.clientHeight / h})`;
      }
    };
    this.resizeObserver = new ResizeObserver(fit);
    this.resizeObserver.observe(slot);
    this.resizeObserver.observe(frame);
    fit();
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
