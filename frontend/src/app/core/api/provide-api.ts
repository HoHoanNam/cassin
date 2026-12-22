import { EnvironmentProviders, Provider, makeEnvironmentProviders } from '@angular/core';

import { MockAccountApi } from '../mock/mock-account.api';
import { MockAdminUserApi } from '../mock/mock-admin-user.api';
import { MockBadgeApi } from '../mock/mock-badge.api';
import { MockAdminApi } from '../mock/mock-admin.api';
import { MockAuthApi } from '../mock/mock-auth.api';
import { MockDeckApi } from '../mock/mock-deck.api';
import { MockGrammarApi } from '../mock/mock-grammar.api';
import { MockLibraryApi } from '../mock/mock-library.api';
import { MockListeningApi } from '../mock/mock-listening.api';
import { MockPassageApi } from '../mock/mock-passage.api';
import { MockPracticeApi } from '../mock/mock-practice.api';
import { MockQuizApi } from '../mock/mock-quiz.api';
import { MockReportApi } from '../mock/mock-report.api';
import { MockReviewApi } from '../mock/mock-review.api';
import { MockScanApi } from '../mock/mock-scan.api';
import { MockSessionApi } from '../mock/mock-session.api';
import { MockWordApi } from '../mock/mock-word.api';
import { AccountApi } from './account.api';
import { AdminApi } from './admin.api';
import { AdminUserApi } from './admin-user.api';
import { AuthApi } from './auth.api';
import { BadgeApi } from './badge.api';
import { DeckApi } from './deck.api';
import { GrammarApi } from './grammar.api';
import { LibraryApi } from './library.api';
import { ListeningApi } from './listening.api';
import { HttpAccountApi } from './http/http-account.api';
import { HttpAdminApi } from './http/http-admin.api';
import { HttpAdminUserApi } from './http/http-admin-user.api';
import { HttpAuthApi } from './http/http-auth.api';
import { HttpBadgeApi } from './http/http-badge.api';
import { HttpDeckApi } from './http/http-deck.api';
import { HttpGrammarApi } from './http/http-grammar.api';
import { HttpLibraryApi } from './http/http-library.api';
import { HttpListeningApi } from './http/http-listening.api';
import { HttpPassageApi } from './http/http-passage.api';
import { HttpPracticeApi } from './http/http-practice.api';
import { HttpQuizApi } from './http/http-quiz.api';
import { HttpReportApi } from './http/http-report.api';
import { HttpReviewApi } from './http/http-review.api';
import { HttpScanApi } from './http/http-scan.api';
import { HttpSessionApi } from './http/http-session.api';
import { HttpWordApi } from './http/http-word.api';
import { PassageApi } from './passage.api';
import { PracticeApi } from './practice.api';
import { QuizApi } from './quiz.api';
import { ReportApi } from './report.api';
import { ReviewApi } from './review.api';
import { ScanApi } from './scan.api';
import { SessionApi } from './session.api';
import { WordApi } from './word.api';

/**
 * Chọn bản cài đặt cho từng "hợp đồng" API.
 * { provide: DeckApi, useClass: MockDeckApi } nghĩa là: ai inject(DeckApi) sẽ nhận một MockDeckApi.
 */
export function provideApi(useMock: boolean): EnvironmentProviders {
  const providers: Provider[] = useMock
    ? [
        { provide: AuthApi, useClass: MockAuthApi },
        { provide: DeckApi, useClass: MockDeckApi },
        { provide: WordApi, useClass: MockWordApi },
        { provide: LibraryApi, useClass: MockLibraryApi },
        { provide: ReviewApi, useClass: MockReviewApi },
        { provide: GrammarApi, useClass: MockGrammarApi },
        { provide: QuizApi, useClass: MockQuizApi },
        { provide: AccountApi, useClass: MockAccountApi },
        { provide: AdminApi, useClass: MockAdminApi },
        { provide: ScanApi, useClass: MockScanApi },
        { provide: ReportApi, useClass: MockReportApi }, // [THÊM]
        { provide: PracticeApi, useClass: MockPracticeApi }, // [THÊM]
        { provide: SessionApi, useClass: MockSessionApi }, // [THÊM]
        { provide: PassageApi, useClass: MockPassageApi }, // [THÊM] bài đọc hiểu
        { provide: BadgeApi, useClass: MockBadgeApi }, // [THÊM] huy hiệu
        { provide: ListeningApi, useClass: MockListeningApi }, // [THÊM] luyện nghe
        { provide: AdminUserApi, useClass: MockAdminUserApi }, // [THÊM] quản lý người dùng
      ]
    : [
        { provide: AuthApi, useClass: HttpAuthApi },
        { provide: DeckApi, useClass: HttpDeckApi },
        { provide: WordApi, useClass: HttpWordApi },
        { provide: LibraryApi, useClass: HttpLibraryApi },
        { provide: ReviewApi, useClass: HttpReviewApi },
        { provide: GrammarApi, useClass: HttpGrammarApi },
        { provide: QuizApi, useClass: HttpQuizApi },
        { provide: AccountApi, useClass: HttpAccountApi },
        { provide: AdminApi, useClass: HttpAdminApi },
        { provide: ScanApi, useClass: HttpScanApi },
        { provide: ReportApi, useClass: HttpReportApi }, // [THÊM]
        { provide: PracticeApi, useClass: HttpPracticeApi }, // [THÊM]
        { provide: SessionApi, useClass: HttpSessionApi }, // [THÊM]
        { provide: PassageApi, useClass: HttpPassageApi }, // [THÊM] bài đọc hiểu
        { provide: BadgeApi, useClass: HttpBadgeApi }, // [THÊM] huy hiệu
        { provide: ListeningApi, useClass: HttpListeningApi }, // [THÊM] luyện nghe
        { provide: AdminUserApi, useClass: HttpAdminUserApi }, // [THÊM] quản lý người dùng
      ];
  return makeEnvironmentProviders(providers);
}
