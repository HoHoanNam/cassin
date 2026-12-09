import { ChangeDetectionStrategy, Component, inject, input, output } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, map, of } from 'rxjs';

import { LibraryApi } from '../../../core/api/library.api';
import { LibraryWord } from '../../../core/models/deck.models';
import { lemmaCandidates } from '../../../core/util/lookup-word';
import { PART_OF_SPEECH } from '../../../core/util/part-of-speech';
import { Icon } from '../../../shared/ui/icon/icon';
import { SpeakButton } from '../../../shared/ui/speak-button/speak-button';

/**
 * [THÊM] Khung tra nghĩa nhanh ở góc màn hình khi bấm đúp một từ trong bài đọc.
 * Tra song song các dạng gốc có thể có ("decided" → decided / decide / decid),
 * lấy từ đầu tiên KHỚP CHÍNH XÁC theo thứ tự ưu tiên. Không có thì vẫn cho nghe phát âm.
 */
@Component({
  selector: 'app-word-lookup',
  imports: [RouterLink, Icon, SpeakButton],
  templateUrl: './word-lookup.html',
  styleUrl: './word-lookup.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class WordLookup {
  private readonly libraryApi = inject(LibraryApi);

  /** Từ đã chuẩn hóa; null = đóng. */
  readonly query = input<string | null>(null);
  readonly closed = output<void>();

  protected readonly pos = PART_OF_SPEECH;
  protected readonly result = rxResource({
    params: () => this.query() ?? undefined,
    stream: ({ params }) => {
      const candidates = lemmaCandidates(params);
      return forkJoin(
        candidates.map((c) =>
          this.libraryApi.search(c, false, 0, 10).pipe(
            map((page) => page.content),
            catchError(() => of<LibraryWord[]>([])),
          ),
        ),
      ).pipe(
        map((lists) => {
          for (const candidate of candidates) {
            const hit = lists.flat().find((w) => w.term.toLowerCase() === candidate);
            if (hit) {
              return hit;
            }
          }
          return null;
        }),
      );
    },
  });
}
