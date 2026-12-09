/** [THÊM] Phép tính cho thanh trượt tự vẽ (RangeSlider). Tách riêng để test không cần DOM. */

export function clampValue(value: number, min: number, max: number): number {
  if (max <= min) return min;
  return Math.min(max, Math.max(min, Math.round(value)));
}

/** Vị trí con trỏ trên thanh (0 → 1) đổi ra giá trị nguyên trong [min, max]. */
export function valueFromRatio(ratio: number, min: number, max: number): number {
  const r = Math.min(1, Math.max(0, ratio));
  return clampValue(min + r * (max - min), min, max);
}

/** Giá trị đổi ra phần trăm chiều dài thanh, dùng cho phần tô màu và vị trí nút kéo. */
export function percentOf(value: number, min: number, max: number): number {
  if (max <= min) return 0;
  return ((clampValue(value, min, max) - min) / (max - min)) * 100;
}

/** Phím bàn phím → giá trị mới (giống thanh trượt chuẩn ARIA). null = phím không dùng. */
export function valueForKey(key: string, value: number, min: number, max: number): number | null {
  const page = Math.max(1, Math.round((max - min) / 10));
  switch (key) {
    case 'ArrowRight':
    case 'ArrowUp':
      return clampValue(value + 1, min, max);
    case 'ArrowLeft':
    case 'ArrowDown':
      return clampValue(value - 1, min, max);
    case 'PageUp':
      return clampValue(value + page, min, max);
    case 'PageDown':
      return clampValue(value - page, min, max);
    case 'Home':
      return min;
    case 'End':
      return max;
    default:
      return null;
  }
}
