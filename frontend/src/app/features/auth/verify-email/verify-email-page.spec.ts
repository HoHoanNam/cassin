import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Observable, of, throwError } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { AuthService } from '../../../core/auth/auth.service';
import { ApiError } from '../../../core/models/common.models';
import { User, VerifyEmailRequest } from '../../../core/models/user.models';
import { VerifyEmailPage } from './verify-email-page';

/** [THÊM] Trang nhập mã: lọc chữ số, tự gửi khi đủ 6 số, khóa khi mã hỏng, đếm ngược gửi lại. */
describe('VerifyEmailPage', () => {
  const user: User = { id: 1, email: 'nam@gmail.com', displayName: 'Nam', role: 'USER', bio: null, avatarUrl: null };
  let verify: ReturnType<typeof vi.fn<(r: VerifyEmailRequest) => Observable<User>>>;
  let resend: ReturnType<typeof vi.fn<(email: string) => Observable<void>>>;

  beforeEach(() => {
    vi.useFakeTimers();
    verify = vi.fn<(r: VerifyEmailRequest) => Observable<User>>(() => of(user));
    resend = vi.fn<(email: string) => Observable<void>>(() => of(undefined));
    TestBed.configureTestingModule({
      providers: [provideRouter([]), { provide: AuthService, useValue: { verifyEmail: verify, resendCode: resend } }],
    });
  });

  afterEach(() => {
    vi.useRealTimers();
    TestBed.resetTestingModule();
  });

  function render() {
    const fixture = TestBed.createComponent(VerifyEmailPage);
    fixture.componentRef.setInput('email', ' Nam@Gmail.com ');
    fixture.detectChanges();
    const input = fixture.nativeElement.querySelector('#code') as HTMLInputElement;
    const type = (value: string) => {
      input.value = value;
      input.dispatchEvent(new Event('input'));
      fixture.detectChanges();
    };
    const text = () => (fixture.nativeElement as HTMLElement).textContent ?? '';
    return { fixture, input, type, text };
  }

  it('dán "Mã: 123 456" → giữ 6 chữ số và tự gửi, email đã chuẩn hóa', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const { input, type } = render();
    type('Mã: 123 456');
    expect(input.value).toBe('123456');
    expect(verify).toHaveBeenCalledWith({ email: 'nam@gmail.com', code: '123456' });
    expect(navigate).toHaveBeenCalledWith('/today');
  });

  it('chưa đủ 6 số → chưa gửi', () => {
    const { type } = render();
    type('12345');
    expect(verify).not.toHaveBeenCalled();
  });

  it('sai mã → hiện lỗi của máy chủ, xóa ô để nhập lại', () => {
    verify.mockReturnValueOnce(throwError(() => new ApiError(400, 'CODE_INVALID', 'Mã không đúng. Bạn còn 4 lần thử.')));
    const { input, type, text } = render();
    type('000000');
    expect(text()).toContain('Bạn còn 4 lần thử');
    expect(input.value).toBe('');
    expect(input.disabled).toBe(false);
  });

  it('mã bị khóa → khóa ô nhập; gửi lại sau 60 giây thì mở lại', () => {
    verify.mockReturnValueOnce(throwError(() => new ApiError(400, 'CODE_LOCKED', 'Sai quá nhiều lần')));
    const { fixture, input, type, text } = render();
    type('000000');
    fixture.detectChanges();
    expect(input.disabled).toBe(true);
    expect(text()).toContain('Gửi lại mã sau 60 giây');

    vi.advanceTimersByTime(60_000);
    fixture.detectChanges();
    const button = [...fixture.nativeElement.querySelectorAll('button')].find((b: HTMLButtonElement) =>
      b.textContent?.includes('Gửi lại mã'),
    ) as HTMLButtonElement;
    button.click();
    fixture.detectChanges();

    expect(resend).toHaveBeenCalledWith('nam@gmail.com');
    expect(input.disabled).toBe(false);
    expect(text()).toContain('Gửi lại mã sau 60 giây'); // đếm lại từ đầu
  });
});
