import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { map, of, switchMap } from 'rxjs';

import { LibraryApi } from '../../../core/api/library.api';
import { todayIso } from '../../../core/util/dates';
import { PART_OF_SPEECH } from '../../../core/util/part-of-speech';
import { wordOfDayIndex } from '../../../core/util/word-of-day';
import { Icon } from '../../../shared/ui/icon/icon';
import { SpeakButton } from '../../../shared/ui/speak-button/speak-button';

/**
 * [THÊM] Thẻ "Từ của ngày" trên trang Hôm nay.
 * 2 lần gọi GET /api/library (size = 1): lần 1 lấy tổng số từ, lần 2 lấy đúng từ thứ N của hôm nay.
 * Lỗi hoặc thư viện trống → thẻ tự ẩn, không làm hỏng trang Hôm nay.
 */
@Component({
  selector: 'app-word-of-day',
  imports: [RouterLink, Icon, SpeakButton],
  templateUrl: './word-of-day.html',
  styleUrl: './word-of-day.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class WordOfDay {
  private readonly libraryApi = inject(LibraryApi);

  protected readonly pos = PART_OF_SPEECH;
  protected readonly word = rxResource({
    params: () => todayIso(),
    stream: ({ params }) =>
      this.libraryApi.search('', false, 0, 1).pipe(
        switchMap((first) =>
          first.totalElements === 0
            ? of(null)
            : this.libraryApi
                .search('', false, wordOfDayIndex(params, first.totalElements), 1)
                .pipe(map((page) => page.content[0] ?? null)),
        ),
      ),
  });
}
