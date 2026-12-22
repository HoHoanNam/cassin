import { Role } from './user.models';
import { Session } from './session.models';

/**
 * [THÊM] Quản lý người dùng (admin). Khớp package com.cassin.user.admin.dto ở backend.
 * Trạng thái TÀI KHOẢN suy ra theo thứ tự ưu tiên: bị khóa > chưa xác minh email > bình thường.
 * Không phải trạng thái online: ai đang đăng nhập xem ở cột "Thiết bị".
 */
export type UserStatus = 'ACTIVE' | 'LOCKED' | 'UNVERIFIED';
export type SignInProvider = 'PASSWORD' | 'GOOGLE';
export type AdminUserActionType = 'LOCK' | 'UNLOCK' | 'LOGOUT_ALL' | 'CHANGE_ROLE' | 'DELETE';

/** Một dòng trong bảng người dùng */
export interface AdminUserSummary {
  id: number;
  email: string;
  displayName: string;
  avatarUrl: string | null;
  role: Role;
  status: UserStatus;
  hasPassword: boolean;
  googleLinked: boolean;
  /** Số thiết bị còn phiên đăng nhập */
  activeSessions: number;
  createdAt: string;
  /** null = chưa đăng nhập lần nào kể từ khi có cột này (V22) */
  lastLoginAt: string | null;
}

/** 6 ô số liệu đầu trang */
export interface AdminUserOverview {
  total: number;
  admins: number;
  locked: number;
  unverified: number;
  newLast7Days: number;
  activeLast7Days: number;
}

export interface LearningStats {
  decks: number;
  words: number;
  learningCards: number;
  reviews: number;
  quizAttempts: number;
  readingSubmitted: number;
  listeningAttempts: number;
  badges: number;
  studyDays: number;
  lastStudyDay: string | null;
  reports: number;
}

export interface AdminUserAction {
  id: number;
  action: AdminUserActionType;
  detail: string | null;
  adminEmail: string | null;
  createdAt: string;
}

export interface LockInfo {
  lockedAt: string;
  reason: string;
  lockedBy: string | null;
}

export interface AdminUserDetail {
  id: number;
  email: string;
  displayName: string;
  avatarUrl: string | null;
  bio: string | null;
  role: Role;
  status: UserStatus;
  emailVerified: boolean;
  hasPassword: boolean;
  googleLinked: boolean;
  createdAt: string;
  lastLoginAt: string | null;
  lock: LockInfo | null;
  stats: LearningStats;
  sessions: Session[];
  /** 20 thao tác gần nhất của admin lên tài khoản này */
  actions: AdminUserAction[];
  /** Admin đang xem chính mình → ẩn hết nút thao tác */
  self: boolean;
}

export type AdminUserSort = 'createdAt,desc' | 'createdAt,asc' | 'lastLoginAt,desc' | 'displayName,asc' | 'email,asc';

export interface AdminUserQuery {
  q: string;
  role: Role | null;
  status: UserStatus | null;
  provider: SignInProvider | null;
  sort: AdminUserSort;
  page: number;
  size: number;
}

export const USER_STATUS_LABEL: Record<UserStatus, string> = {
  ACTIVE: 'Bình thường', // [SỬA] trạng thái TÀI KHOẢN (không khóa), không phải "đang online"
  LOCKED: 'Đã khóa',
  UNVERIFIED: 'Chưa xác minh',
};

export const ROLE_LABEL: Record<Role, string> = { USER: 'Học viên', ADMIN: 'Quản trị' };

export const PROVIDER_LABEL: Record<SignInProvider, string> = { PASSWORD: 'Email + mật khẩu', GOOGLE: 'Google' };

export const USER_SORT_LABEL: Record<AdminUserSort, string> = {
  'createdAt,desc': 'Mới đăng ký',
  'createdAt,asc': 'Đăng ký lâu nhất',
  'lastLoginAt,desc': 'Đăng nhập gần đây',
  'displayName,asc': 'Tên A → Z',
  'email,asc': 'Email A → Z',
};

export const ACTION_LABEL: Record<AdminUserActionType, string> = {
  LOCK: 'Khóa tài khoản',
  UNLOCK: 'Mở khóa',
  LOGOUT_ALL: 'Đăng xuất mọi thiết bị',
  CHANGE_ROLE: 'Đổi vai trò',
  DELETE: 'Xóa tài khoản',
};

/** Lý do gợi ý trong hộp thoại khóa: bấm để điền nhanh, vẫn sửa được */
export const LOCK_REASON_PRESETS = [
  'Spam hoặc quảng cáo trong chat',
  'Ngôn từ xúc phạm',
  'Nghi tài khoản bị chiếm quyền',
  'Theo yêu cầu của chủ tài khoản',
];

export const LOCK_REASON_MAX = 300;
