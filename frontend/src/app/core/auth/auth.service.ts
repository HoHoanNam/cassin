import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, switchMap, tap } from 'rxjs';

import { AuthApi } from '../api/auth.api';
import { LoginRequest, LoginResponse, RegisterRequest, User, VerifyEmailRequest } from '../models/user.models';
import { AuthStore } from './auth.store';

/** Các thao tác đăng nhập / đăng ký / đăng xuất. Component gọi service này, không gọi AuthApi trực tiếp. */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly api = inject(AuthApi);
  private readonly store = inject(AuthStore);
  private readonly router = inject(Router);

  login(request: LoginRequest): Observable<User> {
    return this.startSession(this.api.login(request));
  }

  /**
   * [SỬA] Đăng ký KHÔNG còn đăng nhập luôn: backend gửi mã 6 số qua email,
   * trang đăng ký chuyển sang /verify-email để người dùng nhập mã (verifyEmail bên dưới).
   */
  register(request: RegisterRequest): Observable<User> {
    return this.api.register(request);
  }

  /** [THÊM] Nhập đúng mã → tài khoản được kích hoạt và đăng nhập luôn. */
  verifyEmail(request: VerifyEmailRequest): Observable<User> {
    return this.startSession(this.api.verifyEmail(request));
  }

  /** [THÊM] */
  resendCode(email: string): Observable<void> {
    return this.api.resendCode(email);
  }

  /** [THÊM] Đăng nhập bằng ID token Google (tài khoản cùng email được liên kết, giữ nguyên dữ liệu). */
  loginWithGoogle(credential: string): Observable<User> {
    return this.startSession(this.api.loginWithGoogle(credential));
  }

  private startSession(response$: Observable<LoginResponse>): Observable<User> {
    return response$.pipe(
      tap((response) => this.store.setSession(response)),
      switchMap((response) => [response.user]),
    );
  }

  /**
   * [SỬA] Đăng xuất: xóa phiên ở trình duyệt NGAY (giao diện không phải chờ mạng),
   * đồng thời báo server thu hồi refresh token + xóa cookie. Gọi server lỗi (mất mạng) cũng không sao:
   * phiên ở trình duyệt đã xóa; refresh token còn lại sẽ tự hết hạn.
   */
  logout(): void {
    this.store.clear();
    void this.router.navigateByUrl('/');
    this.api.logout().subscribe({ error: () => undefined });
  }
}
