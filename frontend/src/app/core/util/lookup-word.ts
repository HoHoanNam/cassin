/**
 * [THÊM] Chuẩn hóa chữ người học bấm đúp trong bài đọc thành từ khóa tra Thư viện.
 *
 * Bài đọc chứa dạng đã chia ("decided", "cities", "running"), còn Thư viện lưu dạng gốc
 * ("decide", "city", "run"). lemmaCandidates đoán vài dạng gốc theo quy tắc chính tả
 * thường gặp. Không cần chính xác 100%: gặp từ đầu tiên có trong Thư viện là dừng.
 */

/** "Decided," → "decided". Trả null nếu không giống một từ/cụm ngắn (số, ký hiệu, > 3 từ). */
export function normalizeLookup(selection: string): string | null {
  const text = selection
    .trim()
    .replace(/^[^A-Za-z]+|[^A-Za-z]+$/g, '')
    .replace(/[’]/g, "'")
    .replace(/\s+/g, ' ')
    .toLowerCase();
  if (!text || text.split(' ').length > 3 || !/^[a-z][a-z' -]*$/.test(text)) {
    return null;
  }
  return text;
}

/** Các dạng gốc có thể có, theo thứ tự ưu tiên; luôn bắt đầu bằng chính từ đó. */
export function lemmaCandidates(word: string): string[] {
  const out = [word];
  const add = (w: string) => {
    if (w.length >= 2 && !out.includes(w)) {
      out.push(w);
    }
  };
  if (word.includes(' ')) {
    return out; // cụm từ: tra nguyên cụm
  }
  if (word.endsWith('ies')) add(word.slice(0, -3) + 'y'); // cities → city
  if (word.endsWith('ied')) add(word.slice(0, -3) + 'y'); // studied → study
  if (word.endsWith('es')) add(word.slice(0, -2)); // watches → watch
  if (word.endsWith('s') && !word.endsWith('ss')) add(word.slice(0, -1)); // books → book
  if (word.endsWith('ed')) {
    add(word.slice(0, -1)); // decided → decide
    add(word.slice(0, -2)); // worked → work
    if (/([b-df-hj-np-tv-z])\1ed$/.test(word)) add(word.slice(0, -3)); // stopped → stop
  }
  if (word.endsWith('ing')) {
    add(word.slice(0, -3)); // working → work
    add(word.slice(0, -3) + 'e'); // making → make
    if (/([b-df-hj-np-tv-z])\1ing$/.test(word)) add(word.slice(0, -4)); // running → run
  }
  if (word.endsWith("'s")) add(word.slice(0, -2)); // city's → city
  return out;
}
