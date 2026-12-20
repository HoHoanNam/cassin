package com.cassin.user.avatar;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.cassin.common.BusinessException;
import com.cloudinary.Cloudinary;
import com.cloudinary.Transformation;
import com.cloudinary.utils.ObjectUtils;

import lombok.extern.slf4j.Slf4j;

/**
 * [THÊM] Lưu ảnh đại diện trên Cloudinary.
 *
 * Mỗi người đúng MỘT ảnh, public_id cố định <folder>/user-<id>:
 *   - upload lần sau GHI ĐÈ ảnh cũ (overwrite) → không để lại ảnh rác, không cần cột lưu public_id
 *   - invalidate: xóa bản cũ trong CDN của Cloudinary
 *   - secure_url trả về có số version (/v1734...), đổi ảnh là đổi link → trình duyệt không dính ảnh cũ trong cache
 *
 * [SỬA] Thêm asset_folder: tài khoản Cloudinary mới dùng "dynamic folders", ở chế độ này dấu "/" trong
 * public_id KHÔNG tạo thư mục (ảnh nằm lẫn ở Home). asset_folder mới quyết định ảnh nằm trong thư mục nào.
 *
 * Chỉ tạo bean khi có CLOUDINARY_URL. Không có thì AvatarService trả 503 AVATAR_DISABLED.
 */
@Slf4j
@Component
@ConditionalOnExpression("'${cassin.cloudinary.url:}' != ''")
public class CloudinaryAvatarStorage implements AvatarStorage {
  /** Ảnh lớn hơn thì Cloudinary thu nhỏ lúc lưu (giữ tỉ lệ). Avatar hiển thị tối đa vài trăm px là đủ. */
  private static final int MAX_SIDE = 512;

  private final Cloudinary cloudinary;
  private final String folder;

  public CloudinaryAvatarStorage(
      @Value("${cassin.cloudinary.url}") String url,
      @Value("${cassin.cloudinary.avatar-folder:cassin/avatars}") String folder) {
    this.cloudinary = new Cloudinary(url);
    this.cloudinary.config.secure = true; // link https://
    this.folder = folder;
  }

  @Override
  public String upload(Long userId, byte[] image) {
    try {
      Map<?, ?> result = cloudinary.uploader().upload(image, ObjectUtils.asMap(
          "public_id", publicId(userId),
          "asset_folder", folder, // [THÊM] xếp vào thư mục cassin/avatars
          "overwrite", true, // ảnh mới THAY CHỖ ảnh cũ (cùng public_id) → mỗi người chỉ có 1 file
          "invalidate", true,
          "resource_type", "image",
          "transformation", new Transformation<>().width(MAX_SIDE).height(MAX_SIDE).crop("limit")));
      return (String) result.get("secure_url");
    } catch (Exception ex) { // IOException (mạng) hoặc RuntimeException (Cloudinary từ chối: sai key, ảnh hỏng...)
      log.warn("Upload avatar user {} lên Cloudinary thất bại", userId, ex);
      throw new BusinessException(HttpStatus.BAD_GATEWAY, "AVATAR_UPLOAD_FAILED",
          "Không tải được ảnh lên, vui lòng thử lại sau");
    }
  }

  @Override
  public void delete(Long userId) {
    try {
      cloudinary.uploader().destroy(publicId(userId), ObjectUtils.asMap("invalidate", true));
    } catch (Exception ex) {
      // Không chặn người dùng: link trong DB vẫn được xóa, chỉ còn một file mồ côi trên Cloudinary.
      log.warn("Xóa avatar user {} trên Cloudinary thất bại", userId, ex);
    }
  }

  private String publicId(Long userId) {
    return folder + "/user-" + userId;
  }
}
