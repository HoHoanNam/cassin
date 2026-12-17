import { Observable } from 'rxjs';

import {
  AuthConfig,
  LoginRequest,
  LoginResponse,
  RegisterRequest,
  User,
  VerifyEmailRequest,
} from '../models/user.models';

/**
 * "Hợp đồng" của nhóm API đăng nhập.
 *
 * Mọi API đều viết theo cùng một kiểu: abstract class (chỉ khai báo method) + 2 bản cài đặt:
 *   - Mock...Api : dữ liệu giả trong trình duyệt, chạy được khi chưa có backend
 *   - Http...Api : gọi backend thật bằng HttpClient
 * Component chỉ inject(AuthApi), không biết đang dùng bản nào.
 * Đổi giữa mock và thật: chọn lệnh chạy, `npm start` (thật) hoặc `npm run start:mock` (mock).
 *
 * Dùng abstract class (không dùng interface) vì Angular cần một thứ CÒN TỒN TẠI lúc chạy
 * để làm khóa inject; interface của TypeScript biến mất sau khi biên dịch.
 */
export abstract class AuthApi {
  /**
   * [SỬA] POST /api/auth/register → 201. Tài khoản CHƯA dùng được: backend gửi mã 6 số qua email,
   * phải gọi verifyEmail mới đăng nhập được.
   */
  abstract register(request: RegisterRequest): Observable<User>;
  /**
   * POST /api/auth/login → 200. Refresh token đi kèm trong cookie HttpOnly (JavaScript không thấy).
   * [THÊM] 403 EMAIL_NOT_VERIFIED: đúng mật khẩu nhưng chưa nhập mã xác minh.
   */
  abstract login(request: LoginRequest): Observable<LoginResponse>;
  /**
   * [THÊM] POST /api/auth/verify-email → 200 (đăng nhập luôn, giống login).
   * Lỗi 400: CODE_INVALID (sai, còn N lần) / CODE_EXPIRED (quá 10 phút) / CODE_LOCKED (sai 5 lần).
   */
  abstract verifyEmail(request: VerifyEmailRequest): Observable<LoginResponse>;
  /** [THÊM] POST /api/auth/resend-code → luôn 204 (không tiết lộ email có tồn tại hay không). */
  abstract resendCode(email: string): Observable<void>;
  /** [THÊM] POST /api/auth/google → 200. credential = ID token do nút "Đăng nhập với Google" trả về. */
  abstract loginWithGoogle(credential: string): Observable<LoginResponse>;
  /** [THÊM] GET /api/auth/config: Client ID Google (null nếu máy chủ chưa bật). */
  abstract config(): Observable<AuthConfig>;
  /**
   * [THÊM] POST /api/auth/refresh → 200: đổi refresh token (cookie, trình duyệt tự gửi) lấy access token mới.
   * Lỗi: 401 REFRESH_INVALID / REFRESH_EXPIRED / REFRESH_REUSED (phải đăng nhập lại),
   *      409 REFRESH_RACE (tab khác vừa refresh, thử lại là được).
   */
  abstract refresh(): Observable<LoginResponse>;
  /** [THÊM] POST /api/auth/logout → 204: thu hồi phiên phía server + xóa cookie. */
  abstract logout(): Observable<void>;
  /** GET /api/me */
  abstract me(): Observable<User>;
}
