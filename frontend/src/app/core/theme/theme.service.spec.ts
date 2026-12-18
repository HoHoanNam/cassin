import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { THEME_STORAGE_KEY, ThemeService } from './theme.service';

describe('ThemeService', () => {
  beforeEach(() => {
    localStorage.clear();
    delete document.documentElement.dataset['theme'];
  });

  afterEach(() => {
    delete (document as unknown as Record<string, unknown>)['startViewTransition'];
  });

  function create(): ThemeService {
    TestBed.resetTestingModule();
    return TestBed.inject(ThemeService);
  }

  it('chưa chọn → theo máy (test chạy ở chế độ sáng); đặt data-theme lên <html>', () => {
    const theme = create();
    expect(theme.theme()).toBe('light');
    expect(document.documentElement.dataset['theme']).toBe('light');
  });

  it('bấm → đổi theme, vẽ ra <html> và lưu lựa chọn', () => {
    const theme = create();
    theme.toggle();
    expect(theme.theme()).toBe('dark');
    expect(document.documentElement.dataset['theme']).toBe('dark');
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');
  });

  it('mở lại app → giữ lựa chọn đã lưu', () => {
    localStorage.setItem(THEME_STORAGE_KEY, 'dark');
    expect(create().theme()).toBe('dark');
  });

  it('bấm 100 lần → về theme ban đầu; 101 lần → theme còn lại', () => {
    const theme = create();
    for (let i = 0; i < 100; i++) theme.toggle();
    expect(theme.theme()).toBe('light');
    expect(document.documentElement.dataset['theme']).toBe('light');
    theme.toggle();
    expect(theme.theme()).toBe('dark');
  });

  it('có hiệu ứng (vẽ DOM trễ, hiệu ứng cũ bị bỏ khi bấm dồn): bấm 100 lần vẫn ra đúng, không lỗi', async () => {
    // Giả lập trình duyệt: callback vẽ chạy SAU (microtask), lần gọi mới làm hiệu ứng cũ bị từ chối
    const pending: { reject: () => void }[] = [];
    (document as unknown as Record<string, unknown>)['startViewTransition'] = (cb: () => void) => {
      pending.forEach((p) => p.reject());
      pending.length = 0;
      let rejectReady!: () => void;
      const ready = new Promise<void>((resolve, reject) => {
        rejectReady = () => reject(new DOMException('skipped', 'AbortError'));
        queueMicrotask(() => {
          cb();
          resolve();
        });
      });
      const entry = { reject: rejectReady };
      pending.push(entry);
      const finished = ready.then(() => undefined);
      return { ready, finished };
    };
    // jsdom không có element.animate
    const animate = Element.prototype.animate;
    Element.prototype.animate = (() => ({})) as unknown as typeof Element.prototype.animate;

    const theme = create();
    for (let i = 0; i < 100; i++) theme.toggle({ x: 10, y: 10 });
    expect(theme.theme()).toBe('light'); // trạng thái mong muốn đúng ngay
    await new Promise((r) => setTimeout(r, 0)); // chờ các callback vẽ chạy hết
    expect(document.documentElement.dataset['theme']).toBe('light');
    expect(document.documentElement.classList.contains('circle-reveal')).toBe(false);

    Element.prototype.animate = animate;
  });

  it('không dùng được localStorage → vẫn đổi theme bình thường', () => {
    const original = Storage.prototype.setItem;
    Storage.prototype.setItem = () => {
      throw new Error('blocked');
    };
    const theme = create();
    expect(() => theme.toggle()).not.toThrow();
    expect(theme.theme()).toBe('dark');
    Storage.prototype.setItem = original;
  });
});
