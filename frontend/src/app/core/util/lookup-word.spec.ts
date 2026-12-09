import { describe, expect, it } from 'vitest';

import { lemmaCandidates, normalizeLookup } from './lookup-word';

describe('normalizeLookup', () => {
  it('bỏ dấu câu, viết thường', () => {
    expect(normalizeLookup(' Decided, ')).toBe('decided');
    expect(normalizeLookup('“Hello!”')).toBe('hello');
    expect(normalizeLookup('point  out')).toBe('point out');
  });

  it('từ chối số, ký hiệu và đoạn quá dài', () => {
    expect(normalizeLookup('1,100')).toBeNull();
    expect(normalizeLookup('   ')).toBeNull();
    expect(normalizeLookup('this is far too long')).toBeNull();
  });
});

describe('lemmaCandidates', () => {
  it.each([
    ['cities', 'city'],
    ['studied', 'study'],
    ['watches', 'watch'],
    ['books', 'book'],
    ['decided', 'decide'],
    ['worked', 'work'],
    ['stopped', 'stop'],
    ['making', 'make'],
    ['running', 'run'],
  ])('%s → có %s', (word, lemma) => {
    const candidates = lemmaCandidates(word);
    expect(candidates[0]).toBe(word);
    expect(candidates).toContain(lemma);
  });

  it('cụm từ giữ nguyên', () => {
    expect(lemmaCandidates('point out')).toEqual(['point out']);
  });
});
