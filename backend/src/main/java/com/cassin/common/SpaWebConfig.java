package com.cassin.common;

import java.io.IOException;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * [THÊM] Khi deploy, Dockerfile chép bản build Angular vào classpath:/static → backend phục vụ luôn frontend,
 * frontend và API chung một địa chỉ (cookie refresh SameSite=Strict, /api, /ws chạy y như lúc dev qua proxy).
 *
 *   /assets/main-ABC.js  → file thật trong static/
 *   /listening/12        → không có file → trả index.html, Angular router tự mở đúng trang (tải lại trang không bị 404)
 *   /api/..., /ws, /media, file có đuôi không tồn tại → KHÔNG trả index.html (phải ra 404 / 401 thật)
 *
 * Máy dev không có static/index.html (frontend chạy riêng bằng ng serve) → handler này không trả gì, không ảnh hưởng.
 */
@Configuration
public class SpaWebConfig implements WebMvcConfigurer {
  private static final String[] NOT_SPA = { "api/", "ws", "media/" };

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry.addResourceHandler("/**")
        .addResourceLocations("classpath:/static/")
        // Hỏi lại server mỗi lần (ETag/Last-Modified → 304 nếu không đổi): deploy bản mới là người dùng thấy ngay
        .setCacheControl(CacheControl.noCache())
        .resourceChain(true)
        .addResolver(new PathResourceResolver() {
          @Override
          protected Resource getResource(String path, Resource location) throws IOException {
            Resource file = location.createRelative(path);
            if (file.exists() && file.isReadable()) {
              return file;
            }
            // Thiếu file có đuôi (main-OLD.js của bản cũ, ảnh sai tên) → 404 thật, không trả trang HTML thay cho JS
            if (path.substring(path.lastIndexOf('/') + 1).contains(".")) {
              return null;
            }
            for (String prefix : NOT_SPA) {
              if (path.startsWith(prefix)) {
                return null;
              }
            }
            Resource index = new ClassPathResource("static/index.html");
            return index.exists() ? index : null;
          }
        });
  }
}
