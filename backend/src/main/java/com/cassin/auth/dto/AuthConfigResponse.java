package com.cassin.auth.dto;

/**
 * [THÊM] Cấu hình công khai cho trang đăng nhập.
 * googleClientId = null: máy chủ chưa bật đăng nhập Google → frontend ẩn nút.
 * Client ID không phải bí mật (Google cũng in nó vào trang web), đặt một chỗ ở backend để không phải build lại frontend.
 */
public record AuthConfigResponse(String googleClientId) {}
