import { describe, expect, it } from 'vitest';

import { wordOfDayIndex } from './word-of-day';

describe('wordOfDayIndex', () => {
  it('cùng ngày → cùng từ; luôn nằm trong [0, total)', () => {
    expect(wordOfDayIndex('2026-12-09', 1700)).toBe(wordOfDayIndex('2026-12-09', 1700));
    for (const day of ['2026-01-01', '2026-12-09', '2030-06-15']) {
      const i = wordOfDayIndex(day, 1700);
      expect(i).toBeGreaterThanOrEqual(0);
      expect(i).toBeLessThan(1700);
    }
  });

  it('hai ngày liền nhau không ra hai từ cạnh nhau', () => {
    const a = wordOfDayIndex('2026-12-09', 1700);
    const b = wordOfDayIndex('2026-12-10', 1700);
    expect(Math.abs(a - b)).toBeGreaterThan(1);
  });

  it('thư viện rỗng → 0, không chia cho 0', () => {
    expect(wordOfDayIndex('2026-12-09', 0)).toBe(0);
  });
});
