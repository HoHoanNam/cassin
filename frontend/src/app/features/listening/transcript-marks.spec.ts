import { describe, expect, it } from 'vitest';

import { markEvidence } from './transcript-marks';

describe('markEvidence', () => {
  it('không có bằng chứng trong câu → giữ nguyên', () => {
    expect(markEvidence('Hello there.', [{ position: 0, evidence: 'Friday' }])).toEqual([{ text: 'Hello there.', questions: [] }]);
  });

  it('tô đúng đoạn bằng chứng và ghi số câu', () => {
    expect(markEvidence("Four o'clock on Friday is fine.", [{ position: 1, evidence: 'on Friday' }])).toEqual([
      { text: "Four o'clock ", questions: [] },
      { text: 'on Friday', questions: [2] },
      { text: ' is fine.', questions: [] },
    ]);
  });

  it('hai bằng chứng chồng nhau', () => {
    const segments = markEvidence('a b c d', [
      { position: 0, evidence: 'a b c' },
      { position: 1, evidence: 'b c d' },
    ]);
    expect(segments.map((s) => [s.text, s.questions])).toEqual([
      ['a ', [1]],
      ['b c', [1, 2]],
      [' d', [2]],
    ]);
  });
});
