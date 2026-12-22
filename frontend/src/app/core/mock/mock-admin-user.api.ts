import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { AdminUserApi } from '../api/admin-user.api';
import { PageResponse } from '../models/common.models';
import { Role } from '../models/user.models';
import {
  AdminUserAction,
  AdminUserActionType,
  AdminUserDetail,
  AdminUserOverview,
  AdminUserQuery,
  AdminUserSummary,
  LOCK_REASON_MAX,
  LockInfo,
  UserStatus,
} from '../models/admin-user.models';
import { DbUser, MockDb } from './mock-db';
import { MockDevices } from './mock-devices';
import { MockSession } from './mock-session';
import { badRequest, conflict, forbidden, isBlank, notFound, simulate, slicePage, tooLong, validate } from './mock-utils';

/**
 * [THÊM] Giả lập AdminUserController: cùng luật, cùng mã lỗi.
 * Trạng thái khóa + nhật ký chỉ giữ trong bộ nhớ (tải lại trang là mất): đủ để bấm thử giao diện.
 */
@Injectable()
export class MockAdminUserApi extends AdminUserApi {
  private readonly db = inject(MockDb);
  private readonly session = inject(MockSession);
  private readonly devices = inject(MockDevices);

  private readonly locks = new Map<number, LockInfo>();
  private readonly actions = new Map<number, AdminUserAction[]>();
  private readonly created = new Map<number, string>();
  private seq = 1;

  list(query: AdminUserQuery): Observable<PageResponse<AdminUserSummary>> {
    return simulate(() => {
      this.requireAdmin();
      const q = query.q.trim().toLowerCase();
      const rows = this.db.users
        .map((u) => this.summary(u))
        .filter((u) => !q || u.email.toLowerCase().includes(q) || u.displayName.toLowerCase().includes(q))
        .filter((u) => !query.role || u.role === query.role)
        .filter((u) => !query.status || u.status === query.status)
        .filter((u) => !query.provider || (query.provider === 'GOOGLE' ? u.googleLinked : u.hasPassword));
      const [field, dir] = query.sort.split(',') as [keyof AdminUserSummary, string];
      rows.sort((a, b) => {
        const x = a[field] ?? '';
        const y = b[field] ?? '';
        const order = String(x).localeCompare(String(y));
        return dir === 'desc' ? -order : order;
      });
      return slicePage(rows, query.page, query.size, 100);
    });
  }

  overview(): Observable<AdminUserOverview> {
    return simulate(() => {
      this.requireAdmin();
      const all = this.db.users.map((u) => this.summary(u));
      return {
        total: all.length,
        admins: all.filter((u) => u.role === 'ADMIN').length,
        locked: all.filter((u) => u.status === 'LOCKED').length,
        unverified: all.filter((u) => u.status === 'UNVERIFIED').length,
        newLast7Days: all.length,
        activeLast7Days: all.filter((u) => u.activeSessions > 0).length,
      };
    });
  }

  get(id: number): Observable<AdminUserDetail> {
    return simulate(() => {
      this.requireAdmin();
      return this.detail(this.find(id));
    });
  }

  lock(id: number, reason: string): Observable<AdminUserDetail> {
    return simulate(() => {
      const user = this.guard(id);
      validate([
        ['reason', isBlank(reason), 'Vui lòng nhập lý do khóa'],
        ['reason', tooLong(reason, LOCK_REASON_MAX), 'Lý do tối đa 300 ký tự'],
      ]);
      this.requireLearner(user);
      if (!this.locks.has(id)) {
        this.locks.set(id, { lockedAt: new Date().toISOString(), reason: reason.trim(), lockedBy: this.me().email });
        this.devices.keep(id, () => false);
        this.log(id, 'LOCK', reason.trim());
      }
      return this.detail(user);
    });
  }

  unlock(id: number): Observable<AdminUserDetail> {
    return simulate(() => {
      const user = this.guard(id);
      if (this.locks.delete(id)) {
        this.log(id, 'UNLOCK', null);
      }
      return this.detail(user);
    });
  }

  logoutAll(id: number): Observable<AdminUserDetail> {
    return simulate(() => {
      const user = this.guard(id);
      const before = this.devices.of(id).length;
      this.devices.keep(id, () => false);
      this.log(id, 'LOGOUT_ALL', `${before} thiết bị`);
      return this.detail(user);
    });
  }

  changeRole(id: number, role: Role): Observable<AdminUserDetail> {
    return simulate(() => {
      const user = this.guard(id);
      if (user.role !== role) {
        if (role === 'ADMIN' && this.locks.has(id)) {
          throw conflict('TARGET_LOCKED', 'Mở khóa tài khoản trước khi cấp quyền quản trị');
        }
        this.log(id, 'CHANGE_ROLE', `${user.role} → ${role}`);
        user.role = role;
        this.devices.keep(id, () => false);
        this.db.save();
      }
      return this.detail(user);
    });
  }

  delete(id: number, confirmEmail: string): Observable<void> {
    return simulate(() => {
      const user = this.guard(id);
      this.requireLearner(user);
      if (confirmEmail.trim().toLowerCase() !== user.email.toLowerCase()) {
        throw badRequest('Email xác nhận không khớp với tài khoản');
      }
      this.db.users.splice(this.db.users.indexOf(user), 1);
      this.db.save();
      this.locks.delete(id);
    });
  }

  // ─────────────── nội bộ ───────────────

  private summary(u: DbUser): AdminUserSummary {
    return {
      id: u.id,
      email: u.email,
      displayName: u.displayName,
      avatarUrl: u.avatarUrl ?? null,
      role: u.role,
      status: this.status(u),
      hasPassword: true,
      googleLinked: false,
      activeSessions: this.devices.of(u.id).length,
      createdAt: this.createdAt(u.id),
      lastLoginAt: this.devices.of(u.id)[0]?.signedInAt ?? null,
    };
  }

  private detail(u: DbUser): AdminUserDetail {
    const s = this.summary(u);
    const days = this.db.studyDays(u.id);
    return {
      ...s,
      bio: u.bio,
      emailVerified: u.emailVerified !== false,
      lock: this.locks.get(u.id) ?? null,
      stats: {
        decks: this.db.decks.filter((d) => d.ownerId === u.id).length,
        words: 0,
        learningCards: this.db.progresses.filter((p) => p.userId === u.id).length,
        reviews: this.db.reviewEvents.filter((e) => e.userId === u.id).length,
        quizAttempts: this.db.attempts.filter((a) => a.userId === u.id).length,
        readingSubmitted: this.db.readingAttempts.filter((a) => a.userId === u.id).length,
        listeningAttempts: 0,
        badges: new Set(this.db.userBadges.filter((b) => b.userId === u.id).map((b) => b.code)).size,
        studyDays: days.length,
        lastStudyDay: days.length ? [...days].sort().at(-1)! : null,
        reports: this.db.reports.filter((r) => r.reporterId === u.id).length,
      },
      sessions: this.devices.of(u.id).map((d) => ({ ...d, current: false })),
      actions: this.actions.get(u.id) ?? [],
      self: u.id === this.session.userId(),
    };
  }

  private status(u: DbUser): UserStatus {
    if (this.locks.has(u.id)) return 'LOCKED';
    return u.emailVerified === false ? 'UNVERIFIED' : 'ACTIVE';
  }

  /** Mock không lưu ngày tạo: lấy cố định một mốc lùi theo id để sắp xếp có ý nghĩa */
  private createdAt(id: number): string {
    if (!this.created.has(id)) {
      this.created.set(id, new Date(Date.now() - (1000 - id) * 3_600_000).toISOString());
    }
    return this.created.get(id)!;
  }

  private log(id: number, action: AdminUserActionType, detail: string | null): void {
    const list = this.actions.get(id) ?? [];
    list.unshift({ id: this.seq++, action, detail, adminEmail: this.me().email, createdAt: new Date().toISOString() });
    this.actions.set(id, list.slice(0, 20));
  }

  private guard(id: number): DbUser {
    this.requireAdmin();
    if (id === this.session.userId()) {
      throw conflict('CANNOT_MODIFY_SELF', 'Không thể tự thao tác lên tài khoản của chính mình');
    }
    return this.find(id);
  }

  private requireLearner(user: DbUser): void {
    if (user.role === 'ADMIN') {
      throw conflict('TARGET_IS_ADMIN', 'Đây là tài khoản quản trị: hạ xuống Học viên trước rồi mới khóa hoặc xóa');
    }
  }

  private find(id: number): DbUser {
    const user = this.db.users.find((u) => u.id === id);
    if (!user) throw notFound('USER_NOT_FOUND', 'Không tìm thấy người dùng');
    return user;
  }

  private me(): DbUser {
    return this.db.users.find((u) => u.id === this.session.userId())!;
  }

  private requireAdmin(): void {
    if (this.me()?.role !== 'ADMIN') {
      throw forbidden('FORBIDDEN', 'Bạn không có quyền thực hiện thao tác này');
    }
  }
}
