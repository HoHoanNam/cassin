package com.cassin.listening;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.cassin.listening.audio.Mp3Info;

/** [THÊM] File mẫu trong src/test/resources/listening tạo bằng ffmpeg (ffprobe cho độ dài 2.064 / 40.104 / 65.088 giây). */
class Mp3InfoTest {

  static byte[] fixture(String name) throws IOException {
    try (InputStream in = Mp3InfoTest.class.getResourceAsStream("/listening/" + name)) {
      return in.readAllBytes();
    }
  }

  @Test
  @DisplayName("Đọc độ dài từ thẻ Info (MPEG-2, 24 kHz, 48 kbps — định dạng chuẩn của bài nghe)")
  void readsInfoTag() throws IOException {
    Mp3Info info = Mp3Info.parse(fixture("clip-2s.mp3"));
    assertThat(info.seconds()).isCloseTo(2.064, within(0.06));
    assertThat(info.sampleRate()).isEqualTo(24000);
    assertThat(info.bitrateKbps()).isBetween(46, 50);
  }

  @Test
  @DisplayName("Không có thẻ Info → ước lượng theo bitrate (CBR)")
  void estimatesCbrWithoutXing() throws IOException {
    assertThat(Mp3Info.parse(fixture("clip-2s-noxing.mp3")).seconds()).isCloseTo(2.06, within(0.1));
  }

  @Test
  @DisplayName("File dài, tần số 16 kHz")
  void longFiles() throws IOException {
    assertThat(Mp3Info.parse(fixture("long-40s.mp3")).seconds()).isCloseTo(40.1, within(0.1));
    assertThat(Mp3Info.parse(fixture("topic-65s.mp3")).seconds()).isCloseTo(65.1, within(0.1));
  }

  @Test
  @DisplayName("Không phải MP3 (PNG, chữ, rỗng) → lỗi")
  void rejectsOtherFiles() {
    byte[] png = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0 };
    assertThatThrownBy(() -> Mp3Info.parse(png)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Mp3Info.parse("hello world, not audio".getBytes()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Mp3Info.parse(new byte[0])).isInstanceOf(IllegalArgumentException.class);
  }
}
