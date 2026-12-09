import { describe, expect, it, vi } from 'vitest';
import { of } from 'rxjs';

import { LearnerPreloading, PRELOAD } from './learner-preloading';

describe('LearnerPreloading', () => {
  it('chỉ tải trước route có data.preload, và đợi trước khi tải', () => {
    vi.useFakeTimers();
    const strategy = new LearnerPreloading();
    const load = vi.fn(() => of('loaded'));

    let marked: unknown;
    strategy.preload({ path: 'review', data: PRELOAD }, load).subscribe((v) => (marked = v));
    strategy.preload({ path: 'admin' }, load).subscribe();

    expect(load).not.toHaveBeenCalled();
    vi.advanceTimersByTime(LearnerPreloading.DELAY_MS);
    expect(load).toHaveBeenCalledTimes(1);
    expect(marked).toBe('loaded');
    vi.useRealTimers();
  });
});
