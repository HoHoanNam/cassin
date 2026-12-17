import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, inject, provideAppInitializer, provideBrowserGlobalErrorListeners } from '@angular/core';
import {
  provideRouter,
  withComponentInputBinding,
  withPreloading,
  withInMemoryScrolling,
  withViewTransitions,
} from '@angular/router';

import { routes } from './app.routes';
import { authInterceptor, errorInterceptor } from './core/auth/http.interceptors';
import { provideApi } from './core/api/provide-api';
import { APP_ENV } from './core/config/app-env';

import { LearnerPreloading } from './core/routing/learner-preloading';
import { ThemeService } from './core/theme/theme.service';
export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(
      routes,
      // Tham số trên URL (:deckId...) được truyền thẳng vào input() cùng tên của component trang.
      withComponentInputBinding(),
      // Chuyển trang thì cuộn lên đầu; bấm link #id thì cuộn tới đúng mục.
      withInMemoryScrolling({ scrollPositionRestoration: 'top', anchorScrolling: 'enabled' }),
      // Hiệu ứng chuyển trang mượt (trình duyệt không hỗ trợ thì bỏ qua, không lỗi).
      withViewTransitions(),
      // [THÊM] Tải trước code các trang học viên hay dùng khi trình duyệt rảnh (xem LearnerPreloading).
      withPreloading(LearnerPreloading),
    ),
    provideHttpClient(withInterceptors([authInterceptor, errorInterceptor])),
    // Mock hay API thật: chọn bằng lệnh chạy (npm start / npm run start:mock), xem src/environments/
    provideApi(APP_ENV.useMockApi),
    // [THÊM] Khởi tạo theme ngay khi app chạy (kể cả trang đăng nhập) và theo dõi cài đặt sáng/tối của máy
    provideAppInitializer(() => void inject(ThemeService)),
  ],
};
