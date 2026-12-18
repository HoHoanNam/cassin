package com.cassin.listening.audio;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.cassin.common.BusinessException;

import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Bản dự phòng khi CHƯA đặt CLOUDINARY_URL (máy dev, test): ghi audio ra thư mục
 * cassin.listening.local-dir và phát qua đường dẫn công khai /media/listening/<file>.mp3.
 *
 * Vì sao công khai? Thẻ <audio src> của trình duyệt KHÔNG gắn được header Authorization.
 * Audio không phải dữ liệu riêng tư (link Cloudinary cũng công khai), tên file có chuỗi ngẫu nhiên nên không dò được.
 * Production nên dùng Cloudinary (CDN, không tốn ổ đĩa máy chủ).
 */
@Slf4j
@Configuration
@ConditionalOnExpression("'${cassin.cloudinary.url:}' == ''")
public class LocalAudioStorage implements AudioStorage, WebMvcConfigurer {
  public static final String URL_PREFIX = "/media/listening/";

  private final Path dir;

  public LocalAudioStorage(@Value("${cassin.listening.local-dir:data/listening-audio}") String dir) {
    this.dir = Path.of(dir).toAbsolutePath().normalize();
  }

  @Override
  public StoredAudio upload(String name, byte[] mp3) {
    String file = AudioNames.unique(name) + ".mp3";
    try {
      Files.createDirectories(dir);
      Files.write(dir.resolve(file), mp3);
    } catch (IOException ex) {
      log.warn("Ghi audio {} vào {} thất bại", file, dir, ex);
      throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "AUDIO_UPLOAD_FAILED", "Không lưu được audio");
    }
    return new StoredAudio(URL_PREFIX + file, file);
  }

  @Override
  public void delete(String key) {
    // key do chính class này sinh ra (AudioNames), vẫn chặn "../" cho chắc
    Path target = dir.resolve(key).normalize();
    if (!target.startsWith(dir)) {
      return;
    }
    try {
      Files.deleteIfExists(target);
    } catch (IOException ex) {
      log.warn("Xóa audio {} thất bại", target, ex);
    }
  }

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry.addResourceHandler(URL_PREFIX + "**").addResourceLocations(dir.toUri().toString() + "/");
  }
}
