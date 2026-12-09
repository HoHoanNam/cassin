import { ChangeDetectionStrategy, Component, computed, ElementRef, input, output, signal, viewChild } from '@angular/core';

import { clampValue, percentOf, valueForKey, valueFromRatio } from '../../../core/util/range-math';

/**
 * [THÊM] Thanh trượt tự vẽ thay cho <input type="range"> mặc định của trình duyệt (mỗi trình duyệt một kiểu,
 * không theo màu của app). Vẫn đủ chuẩn truy cập: role="slider", aria-value*, phím mũi tên / PageUp / Home / End.
 *
 * Dùng: <app-range-slider [min]="1" [max]="200" [value]="count()" (valueChange)="count.set($event)" label="Số câu" />
 */
@Component({
  selector: 'app-range-slider',
  templateUrl: './range-slider.html',
  styleUrl: './range-slider.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'range-slider', '[class.is-disabled]': 'disabled()', '[class.is-dragging]': 'dragging()' },
})
export class RangeSlider {
  readonly min = input(1);
  readonly max = input(100);
  /** null = chưa chọn (vd ô số đang để trống) → nút kéo đứng ở min. */
  readonly value = input<number | null>(null);
  readonly disabled = input(false);
  readonly label = input('Chọn giá trị');
  readonly valueChange = output<number>();

  private readonly track = viewChild.required<ElementRef<HTMLElement>>('track');

  protected readonly dragging = signal(false);
  protected readonly current = computed(() => clampValue(this.value() ?? this.min(), this.min(), this.max()));
  protected readonly percent = computed(() => percentOf(this.current(), this.min(), this.max()));

  protected onPointerDown(event: PointerEvent): void {
    if (this.disabled() || event.button !== 0) return;
    event.preventDefault();
    (event.currentTarget as HTMLElement).setPointerCapture(event.pointerId);
    this.dragging.set(true);
    this.thumbEl()?.focus();
    this.emitFromPointer(event);
  }

  protected onPointerMove(event: PointerEvent): void {
    if (this.dragging()) this.emitFromPointer(event);
  }

  protected onPointerUp(): void {
    this.dragging.set(false);
  }

  protected onKeyDown(event: KeyboardEvent): void {
    if (this.disabled()) return;
    const next = valueForKey(event.key, this.current(), this.min(), this.max());
    if (next === null) return;
    event.preventDefault();
    this.emit(next);
  }

  private emitFromPointer(event: PointerEvent): void {
    const rect = this.track().nativeElement.getBoundingClientRect();
    if (rect.width === 0) return;
    this.emit(valueFromRatio((event.clientX - rect.left) / rect.width, this.min(), this.max()));
  }

  private emit(next: number): void {
    if (next !== this.value()) this.valueChange.emit(next);
  }

  private thumbEl(): HTMLElement | null {
    return this.track().nativeElement.querySelector<HTMLElement>('.thumb');
  }
}
