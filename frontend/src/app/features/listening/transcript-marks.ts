/**
 * [THÊM] Tách một câu kịch bản thành các đoạn để tô sáng câu bằng chứng.
 *   "Four o'clock on Friday is fine." + ["on Friday"] → ["Four o'clock ", <on Friday>, " is fine."]
 * questions: số câu (1, 2…) mà đoạn đó là bằng chứng.
 */
export interface Segment {
  text: string;
  questions: number[];
}

export function markEvidence(text: string, evidences: { position: number; evidence: string }[]): Segment[] {
  const ranges = evidences
    .map((e) => ({ start: text.indexOf(e.evidence), length: e.evidence.length, q: e.position + 1 }))
    .filter((r) => r.start >= 0 && r.length > 0);
  if (ranges.length === 0) {
    return [{ text, questions: [] }];
  }
  // Chia theo mọi điểm đầu / cuối; mỗi mảnh biết nó thuộc bằng chứng của những câu nào (có thể chồng nhau)
  const cuts = [...new Set([0, text.length, ...ranges.flatMap((r) => [r.start, r.start + r.length])])].sort((a, b) => a - b);
  const segments: Segment[] = [];
  for (let i = 0; i < cuts.length - 1; i++) {
    const [from, to] = [cuts[i], cuts[i + 1]];
    const questions = ranges.filter((r) => r.start <= from && to <= r.start + r.length).map((r) => r.q);
    const last = segments.at(-1);
    if (last && sameNumbers(last.questions, questions)) {
      last.text += text.slice(from, to);
    } else {
      segments.push({ text: text.slice(from, to), questions });
    }
  }
  return segments;
}

function sameNumbers(a: number[], b: number[]): boolean {
  return a.length === b.length && a.every((x, i) => x === b[i]);
}
