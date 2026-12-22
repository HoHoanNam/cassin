import { Observable } from 'rxjs';

import { PageResponse } from '../models/common.models';
import { Role } from '../models/user.models';
import { AdminUserDetail, AdminUserOverview, AdminUserQuery, AdminUserSummary } from '../models/admin-user.models';

/**
 * [THÊM] Quản lý người dùng: /api/admin/users. Chỉ ADMIN (403 với học viên).
 * Mọi thao tác trả về chi tiết MỚI của tài khoản để trang cập nhật một lần, không phải gọi lại.
 * Lỗi chung: 404 USER_NOT_FOUND · 409 CANNOT_MODIFY_SELF (thao tác lên chính mình).
 */
export abstract class AdminUserApi {
  /** GET ?q=&role=&status=&provider=&sort=field,dir&page=&size= */
  abstract list(query: AdminUserQuery): Observable<PageResponse<AdminUserSummary>>;
  /** GET /overview */
  abstract overview(): Observable<AdminUserOverview>;
  /** GET /{id}: hồ sơ + thống kê học + thiết bị + nhật ký */
  abstract get(id: number): Observable<AdminUserDetail>;
  /** PATCH /{id}/lock · 409 TARGET_IS_ADMIN (hạ quyền trước) · 400 lý do trống / quá 300 ký tự */
  abstract lock(id: number, reason: string): Observable<AdminUserDetail>;
  /** PATCH /{id}/unlock */
  abstract unlock(id: number): Observable<AdminUserDetail>;
  /** POST /{id}/logout-all */
  abstract logoutAll(id: number): Observable<AdminUserDetail>;
  /** PATCH /{id}/role · 409 TARGET_LOCKED (không nâng quyền tài khoản đang khóa) */
  abstract changeRole(id: number, role: Role): Observable<AdminUserDetail>;
  /** DELETE /{id}?confirmEmail= → 204 · 400 CONFIRM_EMAIL_MISMATCH · 409 TARGET_IS_ADMIN */
  abstract delete(id: number, confirmEmail: string): Observable<void>;
}
