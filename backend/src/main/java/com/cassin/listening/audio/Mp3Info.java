package com.cassin.listening.audio;

/**
 * [THÊM] Đọc độ dài của file MP3 từ chính các byte của nó (không cần thư viện, không tin số client gửi).
 *
 * File MP3 = [thẻ ID3v2 tùy chọn] + chuỗi "frame". Mỗi frame mở đầu bằng 4 byte header cho biết
 * bitrate và tần số lấy mẫu. Cách tính:
 *   1. bỏ qua thẻ ID3v2 (kích thước ghi ở byte 6–9, dạng "synchsafe" 7 bit mỗi byte)
 *   2. đọc header của frame đầu tiên
 *   3. nếu frame đầu là frame "Xing"/"Info" (LAME, ffmpeg luôn ghi) → có SỐ FRAME chính xác
 *      → độ dài = số frame × số mẫu mỗi frame / tần số lấy mẫu
 *   4. không có → coi là CBR: độ dài = số byte audio × 8 / bitrate
 *
 * Chỉ nhận MPEG Layer III (MP3). File khác (WAV, M4A, ảnh đổi đuôi...) → IllegalArgumentException.
 */
public final class Mp3Info {
  // bitrate (kbps) theo [MPEG-1 = 0 | MPEG-2/2.5 = 1][chỉ số 1..14], Layer III
  private static final int[][] BITRATES = {
      { 0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320 },
      { 0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160 } };
  // tần số lấy mẫu theo [MPEG-1 | MPEG-2 | MPEG-2.5][chỉ số 0..2]
  private static final int[][] SAMPLE_RATES = { { 44100, 48000, 32000 }, { 22050, 24000, 16000 }, { 11025, 12000, 8000 } };

  private final double seconds;
  private final int sampleRate;
  private final int bitrateKbps;

  private Mp3Info(double seconds, int sampleRate, int bitrateKbps) {
    this.seconds = seconds;
    this.sampleRate = sampleRate;
    this.bitrateKbps = bitrateKbps;
  }

  public double seconds() {
    return seconds;
  }

  public int sampleRate() {
    return sampleRate;
  }

  public int bitrateKbps() {
    return bitrateKbps;
  }

  public static Mp3Info parse(byte[] b) {
    if (b == null || b.length < 10) {
      throw notMp3();
    }
    int start = 0;
    if (b[0] == 'I' && b[1] == 'D' && b[2] == '3') {
      int size = ((b[6] & 0x7F) << 21) | ((b[7] & 0x7F) << 14) | ((b[8] & 0x7F) << 7) | (b[9] & 0x7F);
      boolean footer = (b[5] & 0x10) != 0;
      start = 10 + size + (footer ? 10 : 0);
    }
    int pos = findFrame(b, start);
    if (pos < 0) {
      throw notMp3();
    }
    int h1 = b[pos + 1] & 0xFF;
    int h2 = b[pos + 2] & 0xFF;
    int h3 = b[pos + 3] & 0xFF;
    int versionBits = (h1 >> 3) & 0x03; // 00 = 2.5, 10 = 2, 11 = 1
    int version = versionBits == 3 ? 0 : versionBits == 2 ? 1 : 2;
    int bitrate = BITRATES[version == 0 ? 0 : 1][(h2 >> 4) & 0x0F];
    int sampleRate = SAMPLE_RATES[version][(h2 >> 2) & 0x03];
    boolean mono = ((h3 >> 6) & 0x03) == 3;
    int samplesPerFrame = version == 0 ? 1152 : 576;

    // Vị trí thẻ Xing/Info nằm sau "side information", độ dài phụ thuộc phiên bản + mono/stereo
    int sideInfo = version == 0 ? (mono ? 17 : 32) : (mono ? 9 : 17);
    int tag = pos + 4 + sideInfo;
    if (tag + 12 <= b.length && (matches(b, tag, "Xing") || matches(b, tag, "Info"))) {
      int flags = readInt(b, tag + 4);
      if ((flags & 0x01) != 0) {
        long frames = readInt(b, tag + 8) & 0xFFFFFFFFL;
        if (frames > 0) {
          double seconds = frames * (double) samplesPerFrame / sampleRate;
          // Frame Info tự chọn bitrate đủ chứa thẻ (thường cao hơn) → bitrate thật = trung bình của cả file
          int average = (int) Math.round((b.length - pos) * 8 / seconds / 1000);
          return new Mp3Info(seconds, sampleRate, average);
        }
      }
    }
    int audioBytes = b.length - pos;
    if (b.length >= 128 && matches(b, b.length - 128, "TAG")) {
      audioBytes -= 128; // thẻ ID3v1 ở cuối file
    }
    return new Mp3Info(audioBytes * 8.0 / (bitrate * 1000.0), sampleRate, bitrate);
  }

  /** Frame hợp lệ: 11 bit đồng bộ, Layer III, bitrate và tần số không phải giá trị cấm. */
  private static int findFrame(byte[] b, int from) {
    // Chỉ tìm trong 64 KB đầu: file thật thì frame đầu nằm ngay sau ID3; tìm cả file thì ảnh/zip có thể khớp nhầm
    int limit = Math.min(b.length - 4, from + 64 * 1024);
    for (int i = Math.max(from, 0); i < limit; i++) {
      if ((b[i] & 0xFF) == 0xFF && (b[i + 1] & 0xE0) == 0xE0) {
        int h1 = b[i + 1] & 0xFF;
        int h2 = b[i + 2] & 0xFF;
        boolean layer3 = ((h1 >> 1) & 0x03) == 1;
        boolean versionOk = ((h1 >> 3) & 0x03) != 1;
        int bitrateIndex = (h2 >> 4) & 0x0F;
        int rateIndex = (h2 >> 2) & 0x03;
        if (layer3 && versionOk && bitrateIndex != 0 && bitrateIndex != 15 && rateIndex != 3) {
          return i;
        }
      }
    }
    return -1;
  }

  private static boolean matches(byte[] b, int at, String text) {
    for (int i = 0; i < text.length(); i++) {
      if (b[at + i] != text.charAt(i)) {
        return false;
      }
    }
    return true;
  }

  private static int readInt(byte[] b, int at) {
    return ((b[at] & 0xFF) << 24) | ((b[at + 1] & 0xFF) << 16) | ((b[at + 2] & 0xFF) << 8) | (b[at + 3] & 0xFF);
  }

  private static IllegalArgumentException notMp3() {
    return new IllegalArgumentException("File audio phải là MP3");
  }
}
