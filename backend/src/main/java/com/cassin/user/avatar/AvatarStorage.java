package com.cassin.user.avatar;

/**
 * [THÊM] Nơi lưu ảnh đại diện. Bản thật: CloudinaryAvatarStorage.
 * Tách interface để AvatarService không phụ thuộc thẳng vào SDK Cloudinary (test chỉ cần mock interface này).
 */
public interface AvatarStorage {
  /** Lưu ảnh của user (ghi đè ảnh cũ nếu có), trả về link HTTPS để hiển thị. */
  String upload(Long userId, byte[] image);

  /** Xóa ảnh của user. Không có ảnh thì thôi, không báo lỗi. */
  void delete(Long userId);
}
