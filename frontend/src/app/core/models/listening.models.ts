import { CefrLevel } from './grammar.models';
import { AnswerKind, PassageStatus, RejectedReason } from './passage.models';

/**
 * [THÊM] Luyện nghe. Khớp 1-1 với package com.cassin.listening.dto ở backend.
 *
 *   CLIP  (Nghe nhanh)     : ngữ cảnh riêng, 1 câu hỏi, audio ≤ 30 giây
 *   TOPIC (Nghe theo chủ đề): một chủ đề IELTS, 5 câu hỏi liên quan nhau, audio 1–2 phút
 *
 *   Học viên: nghe ─▶ trả lời ─▶ nộp ─▶ xem đáp án + kịch bản (câu bằng chứng tô sáng) ─▶ bài tiếp theo
 */
export type ListeningKind = 'CLIP' | 'TOPIC';
export type ListeningStatus = PassageStatus;
export type ListeningQuestionType = 'MCQ' | 'BLANK';

export const LISTENING_KIND_LABEL: Record<ListeningKind, string> = {
  CLIP: 'Nghe nhanh',
  TOPIC: 'Theo chủ đề',
};

/** Giới hạn audio, khớp ListeningRules ở backend. */
export const LISTENING_LIMITS = {
  CLIP: { questions: 1, minSeconds: 1, maxSeconds: 30, maxBytes: 256 * 1024 },
  TOPIC: { questions: 5, minSeconds: 60, maxSeconds: 120, maxBytes: 1024 * 1024 },
} as const;

/** Khớp ListeningSummary */
export interface ListeningSummary {
  id: number;
  kind: ListeningKind;
  level: CefrLevel;
  title: string;
  topic: string | null;
  durationSeconds: number;
  questionCount: number;
  /** null = chưa nộp lần nào */
  bestScore: number | null;
  attempts: number;
}

/** Khớp ListeningView.QuestionView: không có đáp án */
export interface ListeningQuestionView {
  id: number;
  position: number;
  type: ListeningQuestionType;
  prompt: string;
  /** MCQ: nội dung lựa chọn theo thứ tự; học viên gửi lại VỊ TRÍ */
  options: string[];
  /** BLANK: "NO MORE THAN TWO WORDS" */
  instruction: string | null;
}

/** Khớp ListeningView */
export interface ListeningView {
  id: number;
  kind: ListeningKind;
  level: CefrLevel;
  title: string;
  topic: string | null;
  audioUrl: string;
  durationSeconds: number;
  questions: ListeningQuestionView[];
}

export interface ListeningAnswer {
  questionId: number;
  choice?: number | null;
  text?: string | null;
}

export interface ListeningSubmitRequest {
  answers: ListeningAnswer[];
}

export interface ScriptLineView {
  speaker: string;
  text: string;
}

export interface ListeningQuestionResult {
  id: number;
  position: number;
  type: ListeningQuestionType;
  prompt: string;
  options: string[];
  instruction: string | null;
  yourChoice: number | null;
  yourText: string | null;
  correct: boolean;
  correctOption: number | null;
  acceptedAnswers: string[];
  rejectedReason: RejectedReason | null;
  evidence: string;
  explanation: string;
}

/** Khớp ListeningResult */
export interface ListeningResult {
  attemptId: number;
  exerciseId: number;
  score: number;
  total: number;
  bestScore: number | null;
  transcript: ScriptLineView[];
  questions: ListeningQuestionResult[];
  /** Bài kế tiếp cùng trình độ + cùng loại; null = bài cuối */
  nextId: number | null;
}

// ───────────── Quản trị ─────────────

export interface AdminListeningSummary {
  id: number;
  slug: string | null;
  kind: ListeningKind;
  level: CefrLevel;
  title: string;
  topic: string | null;
  status: ListeningStatus;
  durationSeconds: number;
  audioBytes: number;
  audioUrl: string;
  attempts: number;
  publishedAt: string | null;
}

export interface ListeningOptionRequest {
  content: string;
  correct: boolean;
}

export interface AdminListeningQuestion {
  id: number;
  position: number;
  type: ListeningQuestionType;
  prompt: string;
  evidence: string;
  explanation: string;
  options: ListeningOptionRequest[];
  answerKind: AnswerKind | null;
  maxWords: number | null;
  acceptedAnswers: string[];
}

export interface AdminListening {
  id: number;
  slug: string | null;
  kind: ListeningKind;
  level: CefrLevel;
  title: string;
  topic: string | null;
  status: ListeningStatus;
  audioUrl: string;
  durationSeconds: number;
  audioBytes: number;
  attempts: number;
  createdAt: string;
  publishedAt: string | null;
  script: ScriptLineView[];
  questions: AdminListeningQuestion[];
}

export interface ListeningQuestionRequest {
  type: ListeningQuestionType;
  prompt: string;
  evidence: string;
  explanation: string;
  options?: ListeningOptionRequest[];
  answerKind?: AnswerKind | null;
  maxWords?: number | null;
  acceptedAnswers?: string[];
}

/** Phần JSON "data" khi tạo bài (file MP3 gửi kèm ở phần "audio") */
export interface ListeningRequest {
  slug?: string | null;
  kind: ListeningKind;
  level: CefrLevel;
  title: string;
  topic?: string | null;
  script: ScriptLineView[];
  questions: ListeningQuestionRequest[];
  publish: boolean;
}

/** 75 → "1:15" */
export function formatSeconds(total: number): string {
  const s = Math.max(0, Math.round(total));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
}
