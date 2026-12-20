package com.cassin.listening.audio;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.cassin.common.BusinessException;
import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;

import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Lưu audio bài nghe trên Cloudinary.
 *
 * Cloudinary xếp audio vào resource_type "video" (cùng nhóm với video, có CDN + hỗ trợ tua/Range).
 * public_id = <folder>/<tên>-<chuỗi ngẫu nhiên>: thêm chuỗi ngẫu nhiên để nạp lại cùng slug không ghi đè file
 * của bài đang có người nghe (bài cũ chỉ bị xóa khi admin xóa bài).
 */
@Slf4j
@Component
@ConditionalOnExpression("'${cassin.cloudinary.url:}' != ''")
public class CloudinaryAudioStorage implements AudioStorage {
  private final Cloudinary cloudinary;
  private final String folder;

  public CloudinaryAudioStorage(
      @Value("${cassin.cloudinary.url}") String url,
      @Value("${cassin.cloudinary.listening-folder:cassin/listening}") String folder) {
    this.cloudinary = new Cloudinary(url);
    this.cloudinary.config.secure = true;
    this.folder = folder;
  }

  @Override
  public StoredAudio upload(String name, byte[] mp3) {
    String publicId = folder + "/" + AudioNames.unique(name);
    try {
      Map<?, ?> result = cloudinary.uploader().upload(mp3, ObjectUtils.asMap(
          "public_id", publicId,
          "asset_folder", folder, // [THÊM] dynamic folders: thư mục do asset_folder quyết định, không phải "/" trong public_id
          "resource_type", "video",
          "overwrite", false));
      return new StoredAudio((String) result.get("secure_url"), (String) result.get("public_id"));
    } catch (Exception ex) {
      log.warn("Upload audio {} lên Cloudinary thất bại", publicId, ex);
      throw new BusinessException(HttpStatus.BAD_GATEWAY, "AUDIO_UPLOAD_FAILED",
          "Không tải được audio lên, vui lòng thử lại sau");
    }
  }

  @Override
  public void delete(String key) {
    try {
      cloudinary.uploader().destroy(key, ObjectUtils.asMap("resource_type", "video", "invalidate", true));
    } catch (Exception ex) {
      log.warn("Xóa audio {} trên Cloudinary thất bại", key, ex);
    }
  }
}
