package com.cassin.listening.audio;

/**
 * [THÊM] Nơi lưu file audio của bài nghe. Bản thật: CloudinaryAudioStorage. Máy dev chưa có CLOUDINARY_URL:
 * LocalAudioStorage (ghi ra ổ đĩa). Tách interface để service không phụ thuộc SDK, test chỉ cần mock.
 */
public interface AudioStorage {
  /**
   * @param name tên gợi ý (slug của bài, vd. "b1-c07"), chỉ gồm a-z 0-9 và dấu gạch
   * @return link công khai để thẻ audio phát + khóa để xóa về sau
   */
  StoredAudio upload(String name, byte[] mp3);

  /** Xóa file. Không có thì thôi, không báo lỗi. */
  void delete(String key);

  record StoredAudio(String url, String key) {
  }
}
