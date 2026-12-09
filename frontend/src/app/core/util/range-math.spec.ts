import { describe, expect, it } from 'vitest';

import { clampValue, percentOf, valueForKey, valueFromRatio } from './range-math';

describe('range-math', () => {
  it('clamps and rounds into [min, max]', () => {
    expect(clampValue(0, 1, 50)).toBe(1);
    expect(clampValue(60, 1, 50)).toBe(50);
    expect(clampValue(7.6, 1, 50)).toBe(8);
    expect(clampValue(5, 1, 1)).toBe(1);
  });

  it('maps pointer ratio to a whole value', () => {
    expect(valueFromRatio(0, 1, 200)).toBe(1);
    expect(valueFromRatio(1, 1, 200)).toBe(200);
    expect(valueFromRatio(0.5, 1, 201)).toBe(101);
    expect(valueFromRatio(-0.3, 1, 200)).toBe(1);
    expect(valueFromRatio(1.4, 1, 200)).toBe(200);
  });

  it('gives the fill percentage', () => {
    expect(percentOf(1, 1, 101)).toBe(0);
    expect(percentOf(51, 1, 101)).toBe(50);
    expect(percentOf(500, 1, 101)).toBe(100);
    expect(percentOf(3, 1, 1)).toBe(0);
  });

  it('handles keyboard like a standard slider', () => {
    expect(valueForKey('ArrowRight', 10, 1, 200)).toBe(11);
    expect(valueForKey('ArrowLeft', 1, 1, 200)).toBe(1);
    expect(valueForKey('PageUp', 10, 1, 201)).toBe(30);
    expect(valueForKey('Home', 10, 1, 200)).toBe(1);
    expect(valueForKey('End', 10, 1, 200)).toBe(200);
    expect(valueForKey('a', 10, 1, 200)).toBeNull();
  });
});
