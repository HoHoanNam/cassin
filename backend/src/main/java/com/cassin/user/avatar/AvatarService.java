package com.cassin.user.avatar;

import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.cassin.common.BusinessException;
import com.cassin.user.User;
import com.cassin.user.UserRepository;
import com.cassin.user.dto.UserResponse;

import lombok.RequiredArgsConstructor;

/**
 * [THÊM] Đổi / xóa ảnh đại diện.
 *
 * KHÔNG đặt @Transactional cho cả method: upload lên Cloudinary mất cả giây, giữ transaction (và kết nối DB)
 * suốt lúc đó thì vài người upload cùng lúc là cạn pool kết nối. Thay vào đó: đọc user → upload → save().
 * save() tự mở transaction ngắn của riêng nó.
 */
@Service
@RequiredArgsConstructor
public class AvatarService {
  private final UserRepository userRepository;
  // Optional: chưa đặt CLOUDINARY_URL thì không có bean CloudinaryAvatarStorage (xem class đó)
  private final Optional<AvatarStorage> storage;

  public UserResponse upload(Long userId, MultipartFile file) {
    AvatarStorage store = storage.orElseThrow(AvatarService::disabled);
    byte[] image = AvatarImage.read(file);
    // Tìm user TRƯỚC khi upload: tài khoản đã bị xóa thì không để lại ảnh mồ côi trên Cloudinary
    User user = findUser(userId);

    user.changeAvatar(store.upload(userId, image));
    return UserResponse.from(userRepository.save(user));
  }

  public UserResponse delete(Long userId) {
    User user = findUser(userId);
    if (user.getAvatarUrl() == null) {
      return UserResponse.from(user);
    }
    // Chưa cấu hình Cloudinary (vd. máy dev) vẫn cho xóa link trong DB
    storage.ifPresent(store -> store.delete(userId));
    user.changeAvatar(null);
    return UserResponse.from(userRepository.save(user));
  }

  private User findUser(Long userId) {
    return userRepository.findById(userId)
        .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Không tìm thấy tài khoản"));
  }

  private static BusinessException disabled() {
    return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AVATAR_DISABLED",
        "Máy chủ chưa bật chức năng ảnh đại diện");
  }
}
