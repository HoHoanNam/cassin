package com.cassin.user.avatar;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import com.cassin.common.BusinessException;

/**
 * [THÊM] Kiểm tra file ảnh đại diện trước khi gửi lên Cloudinary.
 *
 * Xem BYTE ĐẦU FILE ("magic number"), không tin đuôi file hay Content-Type: hai cái đó do client tự đặt,
 * đổi tên virus.exe thành anh.jpg là qua. Chỉ nhận JPEG, PNG, WebP. Giới hạn 1MB do spring.servlet.multipart lo.
 */
final class AvatarImage {
  private AvatarImage() {
  }

  static byte[] read(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw invalid("EMPTY_FILE", "Vui lòng chọn một ảnh");
    }
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException ex) {
      throw invalid("INVALID_IMAGE", "Không đọc được file ảnh");
    }
    if (!isJpeg(bytes) && !isPng(bytes) && !isWebp(bytes)) {
      throw invalid("INVALID_IMAGE", "Chỉ nhận ảnh JPG, PNG hoặc WebP");
    }
    return bytes;
  }

  // JPEG: FF D8 FF
  static boolean isJpeg(byte[] b) {
    return startsWith(b, 0, 0xFF, 0xD8, 0xFF);
  }

  // PNG: 89 'P' 'N' 'G' 0D 0A 1A 0A
  static boolean isPng(byte[] b) {
    return startsWith(b, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A);
  }

  // WebP: "RIFF" <4 byte kích thước> "WEBP"
  static boolean isWebp(byte[] b) {
    return startsWith(b, 0, 'R', 'I', 'F', 'F') && startsWith(b, 8, 'W', 'E', 'B', 'P');
  }

  private static boolean startsWith(byte[] bytes, int offset, int... expected) {
    if (bytes.length < offset + expected.length) {
      return false;
    }
    for (int i = 0; i < expected.length; i++) {
      if ((bytes[offset + i] & 0xFF) != expected[i]) {
        return false;
      }
    }
    return true;
  }

  private static BusinessException invalid(String code, String message) {
    return new BusinessException(HttpStatus.BAD_REQUEST, code, message);
  }
}
