package com.cassin.listening;

/**
 * [THÊM] Quy định cho bài nghe, Java thuần → test bằng JUnit thường.
 *
 * Định dạng audio chuẩn: MP3 mono, 24 kHz, 48 kbps (≈ 6 KB mỗi giây). Giới hạn file có dư so với mức đó
 * để admin tải file tự thu (bitrate cao hơn một chút) vẫn qua:
 *
 *   loại   | số câu | độ dài       | file tối đa | thường gặp
 *   CLIP   | 1      | ≤ 30 giây    | 256 KB      | ~180 KB
 *   TOPIC  | 5      | 60–120 giây  | 1 MB        | ~720 KB
 */
public final class ListeningRules {
  public static final int CLIP_MAX_SECONDS = 30;
  public static final int TOPIC_MIN_SECONDS = 60;
  public static final int TOPIC_MAX_SECONDS = 120;
  public static final int CLIP_MAX_BYTES = 256 * 1024;
  public static final int TOPIC_MAX_BYTES = 1024 * 1024;
  public static final int MIN_OPTIONS = 3;
  public static final int MAX_OPTIONS = 4;
  public static final int MAX_SCRIPT_LINES = 80;

  private ListeningRules() {
  }

  public static int questionCount(ListeningKind kind) {
    return kind == ListeningKind.CLIP ? 1 : 5;
  }

  public static int maxBytes(ListeningKind kind) {
    return kind == ListeningKind.CLIP ? CLIP_MAX_BYTES : TOPIC_MAX_BYTES;
  }

  /** Hợp lệ → null; không → câu báo lỗi tiếng Việt. */
  public static String checkAudio(ListeningKind kind, double seconds, int bytes) {
    if (bytes > maxBytes(kind)) {
      return "File audio " + (bytes / 1024) + " KB, tối đa " + (maxBytes(kind) / 1024) + " KB cho bài "
          + label(kind);
    }
    if (kind == ListeningKind.CLIP && seconds > CLIP_MAX_SECONDS) {
      return "Bài nghe nhanh dài tối đa " + CLIP_MAX_SECONDS + " giây (file dài " + format(seconds) + " giây)";
    }
    if (kind == ListeningKind.TOPIC && (seconds < TOPIC_MIN_SECONDS || seconds > TOPIC_MAX_SECONDS)) {
      return "Bài nghe theo chủ đề dài " + TOPIC_MIN_SECONDS + "–" + TOPIC_MAX_SECONDS + " giây (file dài "
          + format(seconds) + " giây)";
    }
    return null;
  }

  static String label(ListeningKind kind) {
    return kind == ListeningKind.CLIP ? "nghe nhanh" : "nghe theo chủ đề";
  }

  private static String format(double seconds) {
    return String.format(java.util.Locale.ROOT, "%.1f", seconds);
  }
}
