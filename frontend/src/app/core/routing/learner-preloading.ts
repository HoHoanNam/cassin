import { Injectable } from '@angular/core';
import { PreloadingStrategy, Route } from '@angular/router';
import { Observable, of, switchMap, timer } from 'rxjs';

/** [THÊM] Đánh dấu route nên tải trước: `data: PRELOAD`. */
export const PRELOAD = { preload: true } as const;

/**
 * [THÊM] Tải trước CÓ CHỌN LỌC các trang học viên dùng hằng ngày (Ôn thẻ, Bộ từ, Luyện tập...).
 *
 * Mặc định Angular chỉ tải code của một trang khi người dùng bấm vào → lần đầu mở trang phải chờ
 * tải file JS. Tải trước TẤT CẢ (PreloadAllModules) thì phí mạng cho trang admin, trang hiếm dùng.
 * Ở đây: chỉ route có data.preload, và đợi 2 giây sau khi app chạy để không tranh băng thông
 * với lần tải trang đầu tiên.
 */
@Injectable({ providedIn: 'root' })
export class LearnerPreloading implements PreloadingStrategy {
  static readonly DELAY_MS = 2000;

  preload(route: Route, load: () => Observable<unknown>): Observable<unknown> {
    return route.data?.['preload'] ? timer(LearnerPreloading.DELAY_MS).pipe(switchMap(() => load())) : of(null);
  }
}
