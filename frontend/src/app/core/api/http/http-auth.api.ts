import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { APP_ENV } from '../../config/app-env';
import {
  AuthConfig,
  LoginRequest,
  LoginResponse,
  RegisterRequest,
  User,
  VerifyEmailRequest,
} from '../../models/user.models';
import { AuthApi } from '../auth.api';

/** Bản gọi backend thật. Lỗi HTTP được errorInterceptor đổi thành ApiError. */
@Injectable()
export class HttpAuthApi extends AuthApi {
  private readonly http = inject(HttpClient);
  private readonly base = APP_ENV.apiBaseUrl;

  register(request: RegisterRequest): Observable<User> {
    return this.http.post<User>(`${this.base}/auth/register`, request);
  }

  login(request: LoginRequest): Observable<LoginResponse> {
    return this.http.post<LoginResponse>(`${this.base}/auth/login`, request);
  }

  // [THÊM]
  verifyEmail(request: VerifyEmailRequest): Observable<LoginResponse> {
    return this.http.post<LoginResponse>(`${this.base}/auth/verify-email`, request);
  }

  // [THÊM]
  resendCode(email: string): Observable<void> {
    return this.http.post<void>(`${this.base}/auth/resend-code`, { email });
  }

  // [THÊM]
  loginWithGoogle(credential: string): Observable<LoginResponse> {
    return this.http.post<LoginResponse>(`${this.base}/auth/google`, { credential });
  }

  // [THÊM]
  config(): Observable<AuthConfig> {
    return this.http.get<AuthConfig>(`${this.base}/auth/config`);
  }

  // [THÊM] Cùng origin (proxy.conf.json khi dev) nên trình duyệt tự gửi cookie, không cần withCredentials.
  // Deploy FE và API khác domain thì phải thêm { withCredentials: true } + CORS allowCredentials ở backend.
  refresh(): Observable<LoginResponse> {
    return this.http.post<LoginResponse>(`${this.base}/auth/refresh`, null);
  }

  // [THÊM]
  logout(): Observable<void> {
    return this.http.post<void>(`${this.base}/auth/logout`, null);
  }

  me(): Observable<User> {
    return this.http.get<User>(`${this.base}/me`);
  }
}
