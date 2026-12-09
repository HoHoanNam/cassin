/**
 * [THÊM] Chọn "Từ của ngày": cùng một ngày thì mọi người thấy cùng một từ, sang ngày mới đổi từ.
 * Không cần bảng mới ở backend: lấy từ thứ N trong Thư viện, với N tính từ ngày (yyyy-MM-dd).
 *
 * Nhân với số nguyên tố lớn (7919) để hai ngày liền nhau không ra hai từ đứng cạnh nhau
 * theo thứ tự chữ cái (hôm nay "apple", mai "apply" thì chán).
 */
export function wordOfDayIndex(isoDate: string, total: number): number {
  if (total <= 0) {
    return 0;
  }
  const [y, m, d] = isoDate.split('-').map(Number);
  const dayNumber = Math.floor(Date.UTC(y, m - 1, d) / 86_400_000);
  return (dayNumber * 7919) % total;
}
