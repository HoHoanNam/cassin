import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { AuthApi } from '../api/auth.api';
import { ApiError } from '../models/common.models';
import {
  AuthConfig,
  LoginRequest,
  LoginResponse,
  RegisterRequest,
  User,
  VerifyEmailRequest,
} from '../models/user.models';
import { MockDb, DbUser } from './mock-db';
import { MockSession } from './mock-session';
import { conflict, isBlank, simulate, tooLong, validate } from './mock-utils';

const TOKEN_TTL_SECONDS = 60 * 60;
/** [THÊM] Mock không gửi email: mã xác minh luôn là 123456. */
export const MOCK_VERIFICATION_CODE = '123456';
const MAX_CODE_ATTEMPTS = 5;

/** Giả lập AuthController + AuthService của backend, cùng luật và cùng mã lỗi. */
@Injectable()
export class MockAuthApi extends AuthApi {
  private readonly db = inject(MockDb);
  private readonly session = inject(MockSession);

  register(request: RegisterRequest): Observable<User> {
    return simulate(() => {
      validate([
        ['email', isBlank(request.email), 'Vui lòng nhập email'],
        ['email', !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(request.email ?? ''), 'Email không hợp lệ'],
        ['password', (request.password ?? '').length < 8, 'Mật khẩu tối thiểu 8 ký tự'],
        ['displayName', isBlank(request.displayName), 'Vui lòng nhập tên hiển thị'],
        ['displayName', tooLong(request.displayName, 100), 'Tên hiển thị tối đa 100 ký tự'],
      ]);
      const email = normalizeEmail(request.email);
      const existing = this.db.users.find((u) => u.email === email);
      if (existing && existing.emailVerified !== false) {
        throw conflict('EMAIL_TAKEN', 'Email này đã được đăng ký');
      }
      // [SỬA] Giống backend: email đang chờ xác minh thì ghi đè mật khẩu/tên rồi gửi mã mới.
      const user: DbUser = existing ?? {
        id: this.db.nextId(),
        email,
        password: '',
        displayName: '',
        role: 'USER',
        bio: null,
      };
      user.password = request.password;
      user.displayName = request.displayName.trim();
      user.emailVerified = false;
      user.codeAttempts = 0;
      if (!existing) {
        this.db.users.push(user);
      }
      this.db.save();
      console.info(`[mock] Mã xác minh cho ${email}: ${MOCK_VERIFICATION_CODE}`);
      return toUser(user);
    });
  }

  login(request: LoginRequest): Observable<LoginResponse> {
    return simulate(() => {
      validate([
        ['email', isBlank(request.email), 'Vui lòng nhập email'],
        ['password', isBlank(request.password), 'Vui lòng nhập mật khẩu'],
      ]);
      const email = normalizeEmail(request.email);
      const user = this.db.users.find((u) => u.email === email && u.password === request.password);
      // Sai email hay sai mật khẩu đều CÙNG một lỗi, giống backend.
      if (!user) {
        throw new ApiError(401, 'INVALID_CREDENTIALS', 'Email hoặc mật khẩu không đúng');
      }
      // [THÊM] Kiểm SAU mật khẩu, giống backend: người không biết mật khẩu không dò được trạng thái email.
      if (user.emailVerified === false) {
        throw new ApiError(403, 'EMAIL_NOT_VERIFIED', 'Bạn cần nhập mã xác minh đã gửi tới email trước khi đăng nhập');
      }
      return tokensFor(user);
    });
  }

  /** [THÊM] */
  verifyEmail(request: VerifyEmailRequest): Observable<LoginResponse> {
    return simulate(() => {
      const user = this.db.users.find((u) => u.email === normalizeEmail(request.email) && u.emailVerified === false);
      if (!user) {
        throw new ApiError(400, 'CODE_INVALID', 'Mã không đúng hoặc đã hết hạn');
      }
      if ((user.codeAttempts ?? 0) >= MAX_CODE_ATTEMPTS) {
        throw new ApiError(400, 'CODE_LOCKED', 'Bạn đã nhập sai quá nhiều lần. Hãy gửi lại mã mới.');
      }
      if (request.code.trim() !== MOCK_VERIFICATION_CODE) {
        user.codeAttempts = (user.codeAttempts ?? 0) + 1;
        this.db.save();
        const left = MAX_CODE_ATTEMPTS - user.codeAttempts;
        throw left > 0
          ? new ApiError(400, 'CODE_INVALID', `Mã không đúng. Bạn còn ${left} lần thử.`)
          : new ApiError(400, 'CODE_LOCKED', 'Bạn đã nhập sai quá nhiều lần. Hãy gửi lại mã mới.');
      }
      user.emailVerified = true;
      user.codeAttempts = 0;
      this.db.save();
      return tokensFor(user);
    });
  }

  /** [THÊM] Luôn thành công như backend; mã mock không đổi nên chỉ reset số lần sai. */
  resendCode(email: string): Observable<void> {
    return simulate(() => {
      const user = this.db.users.find((u) => u.email === normalizeEmail(email) && u.emailVerified === false);
      if (user) {
        user.codeAttempts = 0;
        this.db.save();
        console.info(`[mock] Mã xác minh cho ${user.email}: ${MOCK_VERIFICATION_CODE}`);
      }
    });
  }

  /** [THÊM] Mock không có Google: nút Google bị ẩn vì config() trả null. */
  loginWithGoogle(): Observable<LoginResponse> {
    return simulate(() => {
      throw new ApiError(503, 'GOOGLE_DISABLED', 'Máy chủ chưa bật đăng nhập bằng Google');
    });
  }

  /** [THÊM] */
  config(): Observable<AuthConfig> {
    return simulate(() => ({ googleClientId: null }));
  }

  /**
   * [THÊM] Mock không có cookie: "refresh token" là chính phiên đang lưu ở AuthStore.
   * Còn phiên → cấp access token mới; không còn → 401 như backend.
   */
  refresh(): Observable<LoginResponse> {
    return simulate(() => {
      const user = this.db.users.find((u) => u.id === this.session.userId());
      if (!user) {
        throw new ApiError(401, 'REFRESH_INVALID', 'Phiên đăng nhập không hợp lệ, vui lòng đăng nhập lại');
      }
      return {
        accessToken: `mock.${user.id}.${Date.now()}`,
        tokenType: 'Bearer',
        expiresIn: TOKEN_TTL_SECONDS,
        user: toUser(user),
      };
    });
  }

  /** [THÊM] Mock không có phiên phía server để thu hồi. */
  logout(): Observable<void> {
    return simulate(() => undefined);
  }

  me(): Observable<User> {
    return simulate(() => {
      const user = this.db.users.find((u) => u.id === this.session.userId());
      if (!user) {
        throw new ApiError(404, 'USER_NOT_FOUND', 'Không tìm thấy tài khoản');
      }
      return toUser(user);
    });
  }
}

function tokensFor(user: DbUser): LoginResponse {
  return {
    accessToken: `mock.${user.id}.${Date.now()}`,
    tokenType: 'Bearer',
    expiresIn: TOKEN_TTL_SECONDS,
    user: toUser(user),
  };
}

export function normalizeEmail(email: string): string {
  return (email ?? '').trim().toLowerCase();
}

export function toUser(user: DbUser): User {
  return {
    id: user.id,
    email: user.email,
    displayName: user.displayName,
    role: user.role,
    bio: user.bio,
    avatarUrl: user.avatarUrl ?? null,
  };
}
