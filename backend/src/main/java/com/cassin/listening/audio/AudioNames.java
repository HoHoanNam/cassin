package com.cassin.listening.audio;

import java.util.Locale;
import java.util.UUID;

/** [THÊM] Tên file an toàn: chỉ a-z 0-9 và "-", thêm 8 ký tự ngẫu nhiên để không trùng. */
final class AudioNames {
  private AudioNames() {
  }

  static String unique(String hint) {
    String base = hint == null ? "" : hint.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
        .replaceAll("(^-+|-+$)", "");
    if (base.length() > 40) {
      base = base.substring(0, 40);
    }
    String random = UUID.randomUUID().toString().substring(0, 8);
    return base.isEmpty() ? random : base + "-" + random;
  }
}
