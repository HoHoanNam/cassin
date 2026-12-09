import { Injectable, signal } from '@angular/core';

/**
 * [THÊM] Phát âm tiếng Anh bằng Web Speech API có sẵn trong trình duyệt.
 * Không cần backend, không tốn tiền, hoạt động offline với giọng có sẵn của hệ điều hành.
 * Trình duyệt không hỗ trợ (hiếm: một số WebView) → supported = false, nút phát âm tự ẩn.
 */
@Injectable({ providedIn: 'root' })
export class Speech {
  private readonly synth: SpeechSynthesis | null =
    typeof window !== 'undefined' && 'speechSynthesis' in window ? window.speechSynthesis : null;

  readonly supported = this.synth !== null;
  /** Câu đang đọc (để nút hiện trạng thái "đang phát"). */
  readonly speaking = signal<string | null>(null);

  /** Đọc to văn bản. Bấm lại khi đang đọc cùng câu thì dừng; đang đọc câu khác thì chuyển sang câu mới. */
  speak(text: string, rate = 0.9): void {
    const clean = toSpeakable(text);
    if (!this.synth || !clean) {
      return;
    }
    const wasSame = this.speaking() === clean;
    this.synth.cancel();
    if (wasSame) {
      this.speaking.set(null);
      return;
    }
    const utterance = new SpeechSynthesisUtterance(clean);
    utterance.lang = 'en-US';
    utterance.rate = rate;
    const voice = pickEnglishVoice(this.synth.getVoices());
    if (voice) {
      utterance.voice = voice;
    }
    utterance.onend = () => this.speaking.set(null);
    utterance.onerror = () => this.speaking.set(null);
    this.speaking.set(clean);
    this.synth.speak(utterance);
  }
}

/** Bỏ đánh dấu [từ đích] và khoảng trắng thừa trước khi đọc. */
export function toSpeakable(text: string): string {
  return text.replace(/[[\]]/g, '').replace(/\s+/g, ' ').trim();
}

/** Ưu tiên giọng en-US, rồi en-GB, rồi bất kỳ giọng tiếng Anh nào; không có thì để trình duyệt tự chọn. */
export function pickEnglishVoice(voices: readonly SpeechSynthesisVoice[]): SpeechSynthesisVoice | null {
  return (
    voices.find((v) => v.lang === 'en-US') ??
    voices.find((v) => v.lang === 'en-GB') ??
    voices.find((v) => v.lang.toLowerCase().startsWith('en')) ??
    null
  );
}
