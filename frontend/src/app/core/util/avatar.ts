/**
 * [THÊM] Link ảnh đại diện vừa khung `size` px.
 *
 * Backend lưu link ảnh GỐC trên Cloudinary. Chèn tham số biến đổi ngay sau "/upload/" để Cloudinary tự:
 *   c_fill,g_face : cắt vuông, lấy khuôn mặt làm tâm
 *   w_, h_        : thu nhỏ đúng cỡ hiển thị, nhân 2 cho màn hình retina
 *   f_auto,q_auto : chọn định dạng (WebP/AVIF) và mức nén hợp với trình duyệt
 * Ảnh gốc vài trăm KB → avatar vài KB. Link không phải Cloudinary (vd. data URL ở chế độ mock) giữ nguyên.
 */
export function avatarSrc(url: string | null | undefined, size: number): string | null {
  if (!url) {
    return null;
  }
  const marker = '/image/upload/';
  if (!url.startsWith('https://res.cloudinary.com/') || !url.includes(marker)) {
    return url;
  }
  const px = size * 2;
  return url.replace(marker, `${marker}c_fill,g_face,w_${px},h_${px},f_auto,q_auto/`);
}
