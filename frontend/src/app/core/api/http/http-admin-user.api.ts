import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { APP_ENV } from '../../config/app-env';
import { PageResponse } from '../../models/common.models';
import { Role } from '../../models/user.models';
import { AdminUserDetail, AdminUserOverview, AdminUserQuery, AdminUserSummary } from '../../models/admin-user.models';
import { AdminUserApi } from '../admin-user.api';

/** [THÊM] */
@Injectable()
export class HttpAdminUserApi extends AdminUserApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${APP_ENV.apiBaseUrl}/admin/users`;

  list(query: AdminUserQuery): Observable<PageResponse<AdminUserSummary>> {
    let params = new HttpParams().set('sort', query.sort).set('page', query.page).set('size', query.size);
    if (query.q.trim()) params = params.set('q', query.q.trim());
    if (query.role) params = params.set('role', query.role);
    if (query.status) params = params.set('status', query.status);
    if (query.provider) params = params.set('provider', query.provider);
    return this.http.get<PageResponse<AdminUserSummary>>(this.base, { params });
  }

  overview(): Observable<AdminUserOverview> {
    return this.http.get<AdminUserOverview>(`${this.base}/overview`);
  }

  get(id: number): Observable<AdminUserDetail> {
    return this.http.get<AdminUserDetail>(`${this.base}/${id}`);
  }

  lock(id: number, reason: string): Observable<AdminUserDetail> {
    return this.http.patch<AdminUserDetail>(`${this.base}/${id}/lock`, { reason });
  }

  unlock(id: number): Observable<AdminUserDetail> {
    return this.http.patch<AdminUserDetail>(`${this.base}/${id}/unlock`, null);
  }

  logoutAll(id: number): Observable<AdminUserDetail> {
    return this.http.post<AdminUserDetail>(`${this.base}/${id}/logout-all`, null);
  }

  changeRole(id: number, role: Role): Observable<AdminUserDetail> {
    return this.http.patch<AdminUserDetail>(`${this.base}/${id}/role`, { role });
  }

  delete(id: number, confirmEmail: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`, { params: { confirmEmail } });
  }
}
