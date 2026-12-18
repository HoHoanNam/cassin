import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  effect,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';

import { formatSeconds } from '../../../core/models/listening.models';
import { Icon } from '../../ui/icon/icon';

const SPEEDS = [0.75, 1, 1.25] as const;

/**
 * [THÊM] Trình phát audio cho bài nghe: phát / dừng, tua bằng thanh trượt, lùi 5 giây, đổi tốc độ.
 *
 * Dùng thẻ <audio> ẩn của trình duyệt (tự tải dần, hỗ trợ tua) và vẽ nút điều khiển riêng để
 * giống giao diện Cassin ở cả giao diện sáng lẫn tối. Phím tắt khi đang ở trong khung: Space phát/dừng, ← lùi 5 giây.
 * Đổi src (sang bài tiếp theo) → tự dừng và quay về 0:00.
 */
@Component({
  selector: 'app-audio-player',
  imports: [Icon],
  templateUrl: './audio-player.html',
  styleUrl: './audio-player.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AudioPlayer {
  readonly src = input.required<string>();
  /** Độ dài backend đã tính, để hiện ngay khi audio chưa tải xong metadata. */
  readonly durationHint = input(0);
  /** Số lần đã nghe hết bài (trang cha có thể hiện "Đã nghe 2 lần"). */
  readonly ended = output<void>();

  private readonly audio = viewChild.required<ElementRef<HTMLAudioElement>>('audio');

  protected readonly speeds = SPEEDS;
  protected readonly playing = signal(false);
  protected readonly loading = signal(false);
  protected readonly failed = signal(false);
  protected readonly current = signal(0);
  protected readonly duration = signal(0);
  protected readonly speed = signal<number>(1);
  protected readonly plays = signal(0);

  protected readonly total = computed(() => this.duration() || this.durationHint());
  protected readonly progress = computed(() => (this.total() ? Math.min(100, (this.current() / this.total()) * 100) : 0));
  protected readonly timeLabel = computed(() => `${formatSeconds(this.current())} / ${formatSeconds(this.total())}`);

  constructor() {
    // Bài mới → reset trạng thái (thẻ <audio> tự tải src mới qua binding)
    effect(() => {
      this.src();
      this.playing.set(false);
      this.failed.set(false);
      this.current.set(0);
      this.duration.set(0);
      this.plays.set(0);
    });
  }

  protected toggle(): void {
    const el = this.audio().nativeElement;
    if (el.paused) {
      el.playbackRate = this.speed();
      this.loading.set(true);
      el.play().then(
        () => this.loading.set(false),
        () => {
          this.loading.set(false);
          this.failed.set(true);
        },
      );
    } else {
      el.pause();
    }
  }

  protected back(seconds = 5): void {
    const el = this.audio().nativeElement;
    el.currentTime = Math.max(0, el.currentTime - seconds);
    this.current.set(el.currentTime);
  }

  protected seek(event: Event): void {
    const el = this.audio().nativeElement;
    const percent = Number((event.target as HTMLInputElement).value);
    el.currentTime = (percent / 100) * this.total();
    this.current.set(el.currentTime);
  }

  protected setSpeed(value: number): void {
    this.speed.set(value);
    this.audio().nativeElement.playbackRate = value;
  }

  protected onKey(event: KeyboardEvent): void {
    // Thanh trượt tự xử lý phím mũi tên của nó
    if ((event.target as HTMLElement).tagName === 'INPUT') {
      return;
    }
    if (event.key === ' ') {
      event.preventDefault();
      this.toggle();
    } else if (event.key === 'ArrowLeft') {
      event.preventDefault();
      this.back();
    }
  }

  // ───── sự kiện của thẻ <audio> ─────

  protected onTime(): void {
    this.current.set(this.audio().nativeElement.currentTime);
  }

  protected onMeta(): void {
    const d = this.audio().nativeElement.duration;
    if (Number.isFinite(d)) {
      this.duration.set(d);
    }
  }

  protected onEnded(): void {
    this.playing.set(false);
    this.plays.update((n) => n + 1);
    this.ended.emit();
  }
}
