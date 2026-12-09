import { describe, expect, it } from 'vitest';

import { pickEnglishVoice, toSpeakable } from './speech';

const voice = (lang: string) => ({ lang }) as SpeechSynthesisVoice;

describe('speech', () => {
  it('bỏ dấu [ ] và khoảng trắng thừa trước khi đọc', () => {
    expect(toSpeakable('  Her English has [improved]   a lot. ')).toBe('Her English has improved a lot.');
  });

  it('ưu tiên en-US, rồi en-GB, rồi bất kỳ giọng tiếng Anh', () => {
    expect(pickEnglishVoice([voice('vi-VN'), voice('en-GB'), voice('en-US')])?.lang).toBe('en-US');
    expect(pickEnglishVoice([voice('vi-VN'), voice('en-GB')])?.lang).toBe('en-GB');
    expect(pickEnglishVoice([voice('en-AU')])?.lang).toBe('en-AU');
    expect(pickEnglishVoice([voice('vi-VN')])).toBeNull();
  });
});
