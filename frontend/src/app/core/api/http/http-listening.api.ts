import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { APP_ENV } from '../../config/app-env';
import { CefrLevel } from '../../models/grammar.models';
import {
  AdminListening,
  AdminListeningSummary,
  ListeningKind,
  ListeningRequest,
  ListeningResult,
  ListeningStatus,
  ListeningSubmitRequest,
  ListeningSummary,
  ListeningView,
} from '../../models/listening.models';
import { ListeningApi } from '../listening.api';

/** [THÊM] */
@Injectable()
export class HttpListeningApi extends ListeningApi {
  private readonly http = inject(HttpClient);
  private readonly base = APP_ENV.apiBaseUrl;

  list(level: CefrLevel | null, kind: ListeningKind | null): Observable<ListeningSummary[]> {
    return this.http.get<ListeningSummary[]>(`${this.base}/listening`, { params: filters({ level, kind }) });
  }

  get(id: number): Observable<ListeningView> {
    return this.http.get<ListeningView>(`${this.base}/listening/${id}`);
  }

  submit(id: number, request: ListeningSubmitRequest): Observable<ListeningResult> {
    return this.http.post<ListeningResult>(`${this.base}/listening/${id}/submit`, request);
  }

  result(attemptId: number): Observable<ListeningResult> {
    return this.http.get<ListeningResult>(`${this.base}/listening/attempts/${attemptId}`);
  }

  adminList(status: ListeningStatus | null, level: CefrLevel | null, kind: ListeningKind | null): Observable<AdminListeningSummary[]> {
    return this.http.get<AdminListeningSummary[]>(`${this.base}/admin/listening`, { params: filters({ status, level, kind }) });
  }

  adminGet(id: number): Observable<AdminListening> {
    return this.http.get<AdminListening>(`${this.base}/admin/listening/${id}`);
  }

  /** Không tự đặt Content-Type: trình duyệt tự thêm "multipart/form-data; boundary=..." */
  adminCreate(request: ListeningRequest, audio: File): Observable<AdminListening> {
    const form = new FormData();
    form.append('data', new Blob([JSON.stringify(request)], { type: 'application/json' }));
    form.append('audio', audio, audio.name);
    return this.http.post<AdminListening>(`${this.base}/admin/listening`, form);
  }

  adminPublish(id: number): Observable<AdminListening> {
    return this.http.patch<AdminListening>(`${this.base}/admin/listening/${id}/publish`, null);
  }

  adminArchive(id: number): Observable<AdminListening> {
    return this.http.patch<AdminListening>(`${this.base}/admin/listening/${id}/archive`, null);
  }

  adminDelete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/admin/listening/${id}`);
  }
}

function filters(values: Record<string, string | null>): HttpParams {
  let params = new HttpParams();
  for (const [key, value] of Object.entries(values)) {
    if (value) {
      params = params.set(key, value);
    }
  }
  return params;
}
