package com.cassin.user.avatar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import com.cassin.common.BusinessException;
import com.cassin.user.User;
import com.cassin.user.UserRepository;
import com.cassin.user.dto.UserResponse;

/** AvatarService + AvatarImage: kiểm tra ảnh, gọi nơi lưu ảnh, ghi link vào user. */
class AvatarServiceTest {
  private static final Long USER_ID = 1L;
  private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0 };
  private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0 };
  private static final byte[] WEBP = { 'R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E', 'B', 'P', 'V', 'P' };
  private static final String URL = "https://res.cloudinary.com/demo/image/upload/v1/cassin/avatars/user-1.png";

  private UserRepository userRepository;
  private AvatarStorage storage;
  private AvatarService service;
  private User user;

  @BeforeEach
  void setUp() {
    userRepository = mock(UserRepository.class);
    storage = mock(AvatarStorage.class);
    service = new AvatarService(userRepository, Optional.of(storage));
    user = new User("nam@gmail.com", "hash", "Nam");
    ReflectionTestUtils.setField(user, "id", USER_ID);
    when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
    when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
  }

  private static MockMultipartFile file(String name, byte[] content) {
    return new MockMultipartFile("file", name, "image/png", content);
  }

  @Test
  void upload_ok_savesCloudinaryUrl() {
    when(storage.upload(USER_ID, PNG)).thenReturn(URL);

    UserResponse response = service.upload(USER_ID, file("anh.png", PNG));

    assertThat(response.avatarUrl()).isEqualTo(URL);
    assertThat(user.getAvatarUrl()).isEqualTo(URL);
    verify(userRepository).save(user);
  }

  @Test
  void upload_acceptsJpegAndWebp() {
    when(storage.upload(any(), any())).thenReturn(URL);

    service.upload(USER_ID, file("anh.jpg", JPEG));
    service.upload(USER_ID, file("anh.webp", WEBP));

    verify(storage).upload(USER_ID, JPEG);
    verify(storage).upload(USER_ID, WEBP);
  }

  @Test
  void upload_fakeImage_rejectedBeforeUpload() {
    // Đổi đuôi thành .png nhưng nội dung là chữ → bị chặn theo byte đầu file, không tin tên file
    BusinessException ex = catchThrowableOfType(BusinessException.class,
        () -> service.upload(USER_ID, file("virus.png", "MZ not an image".getBytes())));

    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(ex.getCode()).isEqualTo("INVALID_IMAGE");
    verifyNoInteractions(storage);
  }

  @Test
  void upload_emptyFile_rejected() {
    BusinessException ex = catchThrowableOfType(BusinessException.class,
        () -> service.upload(USER_ID, file("anh.png", new byte[0])));

    assertThat(ex.getCode()).isEqualTo("EMPTY_FILE");
    verifyNoInteractions(storage);
  }

  @Test
  void upload_unknownUser_doesNotUpload() {
    when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

    BusinessException ex = catchThrowableOfType(BusinessException.class,
        () -> service.upload(USER_ID, file("anh.png", PNG)));

    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    verifyNoInteractions(storage); // không để lại ảnh mồ côi trên Cloudinary
  }

  @Test
  void upload_storageNotConfigured_returns503() {
    AvatarService disabled = new AvatarService(userRepository, Optional.empty());

    BusinessException ex = catchThrowableOfType(BusinessException.class,
        () -> disabled.upload(USER_ID, file("anh.png", PNG)));

    assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    assertThat(ex.getCode()).isEqualTo("AVATAR_DISABLED");
  }

  @Test
  void delete_removesImageAndClearsUrl() {
    user.changeAvatar(URL);

    UserResponse response = service.delete(USER_ID);

    verify(storage).delete(USER_ID);
    assertThat(response.avatarUrl()).isNull();
    assertThat(user.getAvatarUrl()).isNull();
  }

  @Test
  void delete_noAvatar_doesNothing() {
    service.delete(USER_ID);

    verifyNoInteractions(storage);
    verify(userRepository, never()).save(any());
  }

  @Test
  void delete_storageNotConfigured_stillClearsUrl() {
    user.changeAvatar(URL);
    AvatarService disabled = new AvatarService(userRepository, Optional.empty());

    assertThat(disabled.delete(USER_ID).avatarUrl()).isNull();
  }
}
