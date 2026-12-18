import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { ListeningApi } from '../api/listening.api';
import { ApiError } from '../models/common.models';
import { CefrLevel } from '../models/grammar.models';
import {
  AdminListening,
  AdminListeningSummary,
  LISTENING_LIMITS,
  ListeningKind,
  ListeningRequest,
  ListeningResult,
  ListeningStatus,
  ListeningSubmitRequest,
  ListeningSummary,
  ListeningView,
} from '../models/listening.models';
import { blankInstruction, checkBlankAnswer, normalizeAnswer } from '../util/passage-text';
import { MockSession } from './mock-session';
import { conflict, notFound, simulate } from './mock-utils';

/**
 * [THÊM] Giả lập ListeningService + AdminListeningService (npm run start:mock), cùng luật và mã lỗi.
 * Không có file MP3 thật: audio là đoạn tiếng "bíp" nhỏ tạo ngay trong trình duyệt (WAV), đủ để thử trình phát.
 */
@Injectable()
export class MockListeningApi extends ListeningApi {
  private readonly session = inject(MockSession);
  private readonly items: AdminListening[] = seed();
  private readonly attempts: { id: number; userId: number; result: ListeningResult }[] = [];
  private nextId = 100;

  list(level: CefrLevel | null, kind: ListeningKind | null): Observable<ListeningSummary[]> {
    return simulate(() => {
      const userId = this.session.userId();
      return this.published(level, kind).map((e) => {
        const mine = this.attempts.filter((a) => a.userId === userId && a.result.exerciseId === e.id);
        return {
          id: e.id, kind: e.kind, level: e.level, title: e.title, topic: e.topic, durationSeconds: e.durationSeconds,
          questionCount: e.questions.length, attempts: mine.length,
          bestScore: mine.length ? Math.max(...mine.map((a) => a.result.score)) : null,
        };
      });
    });
  }

  get(id: number): Observable<ListeningView> {
    return simulate(() => {
      this.session.userId();
      const e = this.findPublished(id);
      return {
        id: e.id, kind: e.kind, level: e.level, title: e.title, topic: e.topic, audioUrl: audioFor(e),
        durationSeconds: e.durationSeconds,
        questions: e.questions.map((q) => ({
          id: q.id, position: q.position, type: q.type, prompt: q.prompt, options: q.options.map((o) => o.content),
          instruction: q.type === 'BLANK' ? blankInstruction(q.answerKind!, q.maxWords) : null,
        })),
      };
    });
  }

  submit(id: number, request: ListeningSubmitRequest): Observable<ListeningResult> {
    return simulate(() => {
      const userId = this.session.userId();
      const e = this.findPublished(id);
      const byQuestion = new Map(request.answers.map((a) => [a.questionId, a]));
      for (const a of request.answers) {
        if (!e.questions.some((q) => q.id === a.questionId)) {
          throw new ApiError(400, 'INVALID_ANSWER', `Câu hỏi ${a.questionId} không thuộc bài nghe này`);
        }
      }
      const questions = e.questions.map((q) => {
        const a = byQuestion.get(q.id);
        const choice = q.type === 'MCQ' ? (a?.choice ?? null) : null;
        const text = q.type === 'BLANK' ? (a?.text ?? null) : null;
        let correct = false;
        let rejectedReason = null;
        if (q.type === 'MCQ') {
          correct = choice !== null && !!q.options[choice]?.correct;
        } else if (text && normalizeAnswer(text)) {
          rejectedReason = checkBlankAnswer(q.answerKind!, q.maxWords, text);
          correct = !rejectedReason && q.acceptedAnswers.some((x) => normalizeAnswer(x) === normalizeAnswer(text));
        }
        return {
          id: q.id, position: q.position, type: q.type, prompt: q.prompt, options: q.options.map((o) => o.content),
          instruction: q.type === 'BLANK' ? blankInstruction(q.answerKind!, q.maxWords) : null,
          yourChoice: choice, yourText: text, correct,
          correctOption: q.type === 'MCQ' ? q.options.findIndex((o) => o.correct) : null,
          acceptedAnswers: q.type === 'BLANK' ? q.acceptedAnswers : [],
          rejectedReason, evidence: q.evidence, explanation: q.explanation,
        };
      });
      const score = questions.filter((q) => q.correct).length;
      const previous = this.attempts.filter((a) => a.userId === userId && a.result.exerciseId === id);
      const same = this.published(e.level, e.kind);
      const index = same.findIndex((x) => x.id === id);
      const result: ListeningResult = {
        attemptId: ++this.nextId, exerciseId: id, score, total: questions.length,
        bestScore: Math.max(score, ...previous.map((a) => a.result.score)),
        transcript: e.script, questions, nextId: same[index + 1]?.id ?? null,
      };
      this.attempts.push({ id: result.attemptId, userId, result });
      return result;
    });
  }

  result(attemptId: number): Observable<ListeningResult> {
    return simulate(() => {
      const userId = this.session.userId();
      const found = this.attempts.find((a) => a.id === attemptId && a.userId === userId);
      if (!found) {
        throw notFound('ATTEMPT_NOT_FOUND', 'Không tìm thấy lượt nộp bài');
      }
      return found.result;
    });
  }

  adminList(status: ListeningStatus | null, level: CefrLevel | null, kind: ListeningKind | null): Observable<AdminListeningSummary[]> {
    return simulate(() =>
      this.items
        .filter((e) => (!status || e.status === status) && (!level || e.level === level) && (!kind || e.kind === kind))
        .map((e) => ({
          id: e.id, slug: e.slug, kind: e.kind, level: e.level, title: e.title, topic: e.topic, status: e.status,
          durationSeconds: e.durationSeconds, audioBytes: e.audioBytes, audioUrl: audioFor(e),
          attempts: this.attemptCount(e.id), publishedAt: e.publishedAt,
        })),
    );
  }

  adminGet(id: number): Observable<AdminListening> {
    return simulate(() => this.view(this.find(id)));
  }

  adminCreate(request: ListeningRequest, audio: File): Observable<AdminListening> {
    return simulate(() => {
      const limits = LISTENING_LIMITS[request.kind];
      if (audio.size > limits.maxBytes) {
        throw new ApiError(400, 'INVALID_LISTENING', `File audio tối đa ${limits.maxBytes / 1024} KB`);
      }
      if (request.questions.length !== limits.questions) {
        throw new ApiError(400, 'INVALID_LISTENING', `Bài cần đúng ${limits.questions} câu hỏi`);
      }
      if (request.slug && this.items.some((e) => e.slug === request.slug)) {
        throw conflict('LISTENING_SLUG_EXISTS', `Mã bài "${request.slug}" đã tồn tại`);
      }
      const now = new Date().toISOString();
      const id = ++this.nextId;
      const item: AdminListening = {
        id, slug: request.slug || null, kind: request.kind, level: request.level, title: request.title,
        topic: request.topic || null, status: request.publish ? 'PUBLISHED' : 'DRAFT', audioUrl: URL.createObjectURL(audio),
        durationSeconds: request.kind === 'CLIP' ? 20 : 90, audioBytes: audio.size, attempts: 0, createdAt: now,
        publishedAt: request.publish ? now : null, script: request.script,
        questions: request.questions.map((q, i) => ({
          id: id * 10 + i, position: i, type: q.type, prompt: q.prompt, evidence: q.evidence, explanation: q.explanation,
          options: q.options ?? [], answerKind: q.answerKind ?? null, maxWords: q.maxWords ?? null,
          acceptedAnswers: q.acceptedAnswers ?? [],
        })),
      };
      this.items.push(item);
      return this.view(item);
    });
  }

  adminPublish(id: number): Observable<AdminListening> {
    return simulate(() => {
      const e = this.find(id);
      e.status = 'PUBLISHED';
      e.publishedAt ??= new Date().toISOString();
      return this.view(e);
    });
  }

  adminArchive(id: number): Observable<AdminListening> {
    return simulate(() => {
      const e = this.find(id);
      if (e.status === 'DRAFT') {
        throw conflict('LISTENING_DRAFT', 'Bài nháp chưa publish, hãy xóa thay vì lưu trữ');
      }
      e.status = 'ARCHIVED';
      return this.view(e);
    });
  }

  adminDelete(id: number): Observable<void> {
    return simulate(() => {
      this.find(id);
      if (this.attemptCount(id) > 0) {
        throw conflict('LISTENING_LOCKED', 'Bài đã có người làm, không xóa được. Hãy lưu trữ để ẩn bài.');
      }
      this.items.splice(this.items.findIndex((e) => e.id === id), 1);
    });
  }

  private published(level: CefrLevel | null, kind: ListeningKind | null): AdminListening[] {
    return this.items.filter((e) => e.status === 'PUBLISHED' && (!level || e.level === level) && (!kind || e.kind === kind));
  }

  private findPublished(id: number): AdminListening {
    const e = this.items.find((x) => x.id === id && x.status === 'PUBLISHED');
    if (!e) {
      throw notFound('LISTENING_NOT_FOUND', 'Không tìm thấy bài nghe');
    }
    return e;
  }

  private find(id: number): AdminListening {
    const e = this.items.find((x) => x.id === id);
    if (!e) {
      throw notFound('LISTENING_NOT_FOUND', 'Không tìm thấy bài nghe');
    }
    return e;
  }

  private attemptCount(id: number): number {
    return this.attempts.filter((a) => a.result.exerciseId === id).length;
  }

  private view(e: AdminListening): AdminListening {
    return { ...e, audioUrl: audioFor(e), attempts: this.attemptCount(e.id) };
  }
}

// ───────── Audio giả: tiếng bíp nhỏ dạng WAV 8 kHz, tạo một lần cho mỗi độ dài ─────────

const audioCache = new Map<number, string>();

function audioFor(e: AdminListening): string {
  if (!e.audioUrl.startsWith('mock:')) {
    return e.audioUrl;
  }
  const seconds = Math.round(e.durationSeconds);
  let url = audioCache.get(seconds);
  if (!url) {
    url = URL.createObjectURL(beepWav(seconds));
    audioCache.set(seconds, url);
  }
  return url;
}

function beepWav(seconds: number): Blob {
  const rate = 8000;
  const samples = rate * seconds;
  const buffer = new ArrayBuffer(44 + samples);
  const view = new DataView(buffer);
  const text = (offset: number, s: string) => [...s].forEach((c, i) => view.setUint8(offset + i, c.charCodeAt(0)));
  text(0, 'RIFF');
  view.setUint32(4, 36 + samples, true);
  text(8, 'WAVEfmt ');
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true); // PCM
  view.setUint16(22, 1, true); // mono
  view.setUint32(24, rate, true);
  view.setUint32(28, rate, true);
  view.setUint16(32, 1, true);
  view.setUint16(34, 8, true); // 8 bit
  text(36, 'data');
  view.setUint32(40, samples, true);
  for (let i = 0; i < samples; i++) {
    // 0.15 giây bíp ở đầu mỗi giây, còn lại im lặng
    const beep = i % rate < rate * 0.15;
    view.setUint8(44 + i, beep ? 128 + Math.round(20 * Math.sin((2 * Math.PI * 440 * i) / rate)) : 128);
  }
  return new Blob([buffer], { type: 'audio/wav' });
}

// ───────── Dữ liệu mẫu ─────────

function seed(): AdminListening[] {
  const now = new Date().toISOString();
  const base = { status: 'PUBLISHED' as const, attempts: 0, createdAt: now, publishedAt: now, audioUrl: 'mock:' };
  return [
    {
      ...base, id: 1, slug: 'a1-c01', kind: 'CLIP', level: 'A1', title: 'Ordering drinks at a café', topic: null,
      durationSeconds: 14, audioBytes: 84_000,
      script: [
        { speaker: 'Waiter', text: 'Hello! What would you like to drink?' },
        { speaker: 'Customer', text: 'Two coffees, please. Oh, and one orange juice for my son.' },
      ],
      questions: [{
        id: 11, position: 0, type: 'MCQ', prompt: 'How many coffees does the woman order?', evidence: 'Two coffees, please.',
        explanation: 'Cô ấy gọi "Two coffees" (2 cà phê); nước cam là cho con trai.',
        options: [{ content: 'One', correct: false }, { content: 'Two', correct: true }, { content: 'Three', correct: false }],
        answerKind: null, maxWords: null, acceptedAnswers: [],
      }],
    },
    {
      ...base, id: 2, slug: 'a1-c02', kind: 'CLIP', level: 'A1', title: 'A new classmate', topic: null,
      durationSeconds: 16, audioBytes: 96_000,
      script: [
        { speaker: 'Teacher', text: 'This is our new student. Her name is Lina, L-I-N-A.' },
        { speaker: 'Lina', text: 'Hi everyone. I am from Canada.' },
      ],
      questions: [{
        id: 21, position: 0, type: 'BLANK', prompt: 'The new student is called ____.', evidence: 'Her name is Lina, L-I-N-A.',
        explanation: 'Cô giáo đánh vần L-I-N-A.', options: [], answerKind: 'WORDS', maxWords: 1, acceptedAnswers: ['Lina'],
      }],
    },
    {
      ...base, id: 3, slug: 'b1-t01', kind: 'TOPIC', level: 'B1', title: 'Volunteering at a city farm', topic: 'Environment',
      durationSeconds: 75, audioBytes: 450_000,
      script: [
        { speaker: 'Guide', text: 'Welcome to Green Lane Farm. We started in 2015 with just four volunteers.' },
        { speaker: 'Guide', text: 'Today we have about sixty. Most of them come on Saturday mornings.' },
        { speaker: 'Guide', text: 'Please wear strong boots, because the paths get very muddy.' },
        { speaker: 'Guide', text: 'Our biggest project this year is a new pond for frogs and insects.' },
        { speaker: 'Guide', text: 'Lunch is free for volunteers, but please bring your own water bottle.' },
      ],
      questions: [
        { id: 31, position: 0, type: 'BLANK', prompt: 'The farm opened in ____.', evidence: 'We started in 2015', explanation: 'Năm 2015.', options: [], answerKind: 'NUMBER', maxWords: null, acceptedAnswers: ['2015'] },
        { id: 32, position: 1, type: 'MCQ', prompt: 'When do most volunteers come?', evidence: 'Most of them come on Saturday mornings.', explanation: 'Sáng thứ Bảy.', options: [{ content: 'Weekday evenings', correct: false }, { content: 'Saturday mornings', correct: true }, { content: 'Sunday afternoons', correct: false }], answerKind: null, maxWords: null, acceptedAnswers: [] },
        { id: 33, position: 2, type: 'BLANK', prompt: 'Volunteers should wear strong ____.', evidence: 'Please wear strong boots', explanation: 'Ủng chắc chắn.', options: [], answerKind: 'WORDS', maxWords: 1, acceptedAnswers: ['boots'] },
        { id: 34, position: 3, type: 'MCQ', prompt: 'What is the main project this year?', evidence: 'Our biggest project this year is a new pond for frogs and insects.', explanation: 'Một cái ao mới.', options: [{ content: 'A new pond', correct: true }, { content: 'A vegetable garden', correct: false }, { content: 'A café', correct: false }], answerKind: null, maxWords: null, acceptedAnswers: [] },
        { id: 35, position: 4, type: 'MCQ', prompt: 'What must volunteers bring?', evidence: 'please bring your own water bottle', explanation: 'Bữa trưa miễn phí, nhưng phải mang chai nước.', options: [{ content: 'Lunch', correct: false }, { content: 'Gloves', correct: false }, { content: 'A water bottle', correct: true }], answerKind: null, maxWords: null, acceptedAnswers: [] },
      ],
    },
  ];
}
