import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { AuthService } from '../../../core/auth/auth.service';
import { ApiError, errorMessage } from '../../../core/models/common.models';
import { RESEND_COOLDOWN_SECONDS } from '../../../core/models/user.models';
import { ToastService } from '../../../core/ui/toast.service';
import { Icon } from '../../../shared/ui/icon/icon';
import { AuthLayout } from '../auth-layout/auth-layout';

const CODE_LENGTH = 6;

/**
 * [THÊM] Trang nhập mã 6 số sau khi đăng ký: /verify-email?email=ban@gmail.com
 *
 *   Đăng ký ─▶ backend gửi mã qua email ─▶ trang này ─▶ nhập đúng ─▶ đăng nhập luôn ─▶ /today
 *   Đăng nhập (403 EMAIL_NOT_VERIFIED) ─▶ gửi lại mã ─┘
 *
 * Ô nhập: MỘT input thật (dán cả mã, bàn phím số trên điện thoại, iOS/Android tự điền mã từ email nhờ
 * autocomplete="one-time-code") nằm trong suốt phía trên 6 ô hiển thị.
 */
@Component({
  selector: 'app-verify-email-page',
  imports: [RouterLink, AuthLayout, Icon],
  templateUrl: './verify-email-page.html',
  styleUrl: './verify-email-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class VerifyEmailPage {
  /** Từ query string (withComponentInputBinding). */
  readonly email = input<string>('');

  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  private readonly codeInput = viewChild.required<ElementRef<HTMLInputElement>>('codeInput');

  protected readonly cells = Array.from({ length: CODE_LENGTH }, (_, i) => i);
  protected readonly code = signal('');
  protected readonly focused = signal(false);
  protected readonly submitting = signal(false);
  protected readonly resending = signal(false);
  protected readonly error = signal<string | null>(null);
  /** Mã cũ không dùng được nữa (hết hạn / sai quá 5 lần): chỉ còn cách gửi lại. */
  protected readonly needsNewCode = signal(false);
  protected readonly secondsLeft = signal(RESEND_COOLDOWN_SECONDS);

  protected readonly normalizedEmail = computed(() => this.email().trim().toLowerCase());
  protected readonly canResend = computed(() => this.secondsLeft() === 0 && !this.resending());
  protected readonly activeCell = computed(() => Math.min(this.code().length, CODE_LENGTH - 1));

  private timer: ReturnType<typeof setInterval> | null = null;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.stopTimer());
    // Không có email trên URL (gõ tay /verify-email): không biết xác minh cho ai → về trang đăng ký.
    effect(() => {
      if (!this.normalizedEmail()) {
        void this.router.navigateByUrl('/register');
      }
    });
    this.startCountdown();
  }

  protected onInput(event: Event): void {
    const target = event.target as HTMLInputElement;
    // Chỉ giữ chữ số: dán "123 456" hay "Mã: 123456" đều ra 123456.
    const digits = target.value.replace(/\D/g, '').slice(0, CODE_LENGTH);
    target.value = digits;
    this.code.set(digits);
    if (this.error() && !this.needsNewCode()) {
      this.error.set(null);
    }
    if (digits.length === CODE_LENGTH) {
      this.submit();
    }
  }

  protected focusInput(): void {
    this.codeInput().nativeElement.focus();
  }

  protected submit(): void {
    if (this.submitting() || this.code().length !== CODE_LENGTH || this.needsNewCode()) {
      return;
    }
    this.submitting.set(true);
    this.error.set(null);
    this.auth.verifyEmail({ email: this.normalizedEmail(), code: this.code() }).subscribe({
      next: (user) => {
        this.toast.success(`Chào ${user.displayName}, tài khoản đã sẵn sàng.`);
        void this.router.navigateByUrl('/today');
      },
      error: (error: unknown) => {
        this.submitting.set(false);
        if (error instanceof ApiError && (error.code === 'CODE_EXPIRED' || error.code === 'CODE_LOCKED')) {
          this.needsNewCode.set(true);
        }
        this.error.set(errorMessage(error));
        this.clearCode();
      },
    });
  }

  protected resend(): void {
    if (!this.canResend()) {
      return;
    }
    this.resending.set(true);
    this.auth.resendCode(this.normalizedEmail()).subscribe({
      next: () => {
        this.resending.set(false);
        this.needsNewCode.set(false);
        this.error.set(null);
        this.clearCode();
        this.toast.success('Đã gửi mã mới. Kiểm tra cả thư mục Spam nếu chưa thấy.');
        this.startCountdown();
      },
      error: (error: unknown) => {
        this.resending.set(false);
        this.error.set(errorMessage(error));
      },
    });
  }

  private clearCode(): void {
    this.code.set('');
    const element = this.codeInput().nativeElement;
    element.value = '';
    element.focus();
  }

  private startCountdown(): void {
    this.stopTimer();
    this.secondsLeft.set(RESEND_COOLDOWN_SECONDS);
    this.timer = setInterval(() => {
      const next = this.secondsLeft() - 1;
      this.secondsLeft.set(Math.max(0, next));
      if (next <= 0) {
        this.stopTimer();
      }
    }, 1000);
  }

  private stopTimer(): void {
    if (this.timer !== null) {
      clearInterval(this.timer);
      this.timer = null;
    }
  }
}
