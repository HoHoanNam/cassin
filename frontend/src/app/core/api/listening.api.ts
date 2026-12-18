import { Observable } from 'rxjs';

import { CefrLevel } from '../models/grammar.models';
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
} from '../models/listening.models';

/** [THÊM] Luyện nghe. Gom cả hai phía như module com.cassin.listening ở backend. */
export abstract class ListeningApi {
  // ---------- Học viên ----------
  /** GET /api/listening?level=&kind= (chỉ bài PUBLISHED, không phân trang) */
  abstract list(level: CefrLevel | null, kind: ListeningKind | null): Observable<ListeningSummary[]>;
  /** GET /api/listening/{id} · 404 LISTENING_NOT_FOUND */
  abstract get(id: number): Observable<ListeningView>;
  /** POST /api/listening/{id}/submit · 400 INVALID_ANSWER */
  abstract submit(id: number, request: ListeningSubmitRequest): Observable<ListeningResult>;
  /** GET /api/listening/attempts/{attemptId} */
  abstract result(attemptId: number): Observable<ListeningResult>;

  // ---------- Quản trị: /api/admin/listening ----------
  abstract adminList(status: ListeningStatus | null, level: CefrLevel | null, kind: ListeningKind | null): Observable<AdminListeningSummary[]>;
  abstract adminGet(id: number): Observable<AdminListening>;
  /** multipart: data (JSON) + audio (MP3) · 400 INVALID_LISTENING · 409 LISTENING_SLUG_EXISTS · 413 file quá lớn */
  abstract adminCreate(request: ListeningRequest, audio: File): Observable<AdminListening>;
  abstract adminPublish(id: number): Observable<AdminListening>;
  abstract adminArchive(id: number): Observable<AdminListening>;
  /** → 204 · 409 LISTENING_LOCKED (đã có người làm) */
  abstract adminDelete(id: number): Observable<void>;
}
