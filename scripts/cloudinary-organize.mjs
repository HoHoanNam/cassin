#!/usr/bin/env node
/**
 * [THÊM] Xếp lại file đã có trên Cloudinary vào đúng thư mục (chạy MỘT lần).
 *
 * Vì sao cần: tài khoản Cloudinary mới dùng "dynamic folders" → dấu "/" trong public_id
 * (cassin/avatars/user-2, cassin/listening/b1-c07-xxxx) KHÔNG tạo thư mục, mọi file nằm lẫn ở Home.
 * Backend từ nay gửi kèm asset_folder khi upload; script này chuyển các file CŨ vào thư mục:
 *
 *   public_id bắt đầu bằng      loại     →  thư mục
 *   cassin/avatars/             image    →  cassin/avatars
 *   cassin/listening/           video    →  cassin/listening   (Cloudinary xếp audio vào loại "video")
 *
 * Chỉ đổi thư mục hiển thị (asset_folder): public_id và link ảnh/audio GIỮ NGUYÊN → app không bị ảnh hưởng.
 *
 * Chạy (Node 18+), lấy CLOUDINARY_URL từ backend/.env hoặc biến môi trường:
 *   node scripts/cloudinary-organize.mjs --dry-run   # chỉ liệt kê
 *   node scripts/cloudinary-organize.mjs
 */
import { existsSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..');
const DRY = process.argv.includes('--dry-run');

const GROUPS = [
  { prefix: 'cassin/avatars/', type: 'image', folder: 'cassin/avatars' },
  { prefix: 'cassin/listening/', type: 'video', folder: 'cassin/listening' },
];

function cloudinaryUrl() {
  if (process.env.CLOUDINARY_URL) return process.env.CLOUDINARY_URL;
  const env = join(ROOT, 'backend', '.env');
  if (existsSync(env)) {
    const line = readFileSync(env, 'utf8').split(/\r?\n/).find((l) => l.startsWith('CLOUDINARY_URL='));
    if (line) return line.slice('CLOUDINARY_URL='.length).trim();
  }
  console.error('Không thấy CLOUDINARY_URL (biến môi trường hoặc backend/.env)');
  process.exit(1);
}

// cloudinary://API_KEY:API_SECRET@CLOUD_NAME
const url = new URL(cloudinaryUrl());
const cloud = url.hostname;
const auth = 'Basic ' + Buffer.from(`${decodeURIComponent(url.username)}:${decodeURIComponent(url.password)}`).toString('base64');
const API = `https://api.cloudinary.com/v1_1/${cloud}`;

async function call(method, path, params) {
  const body = params ? new URLSearchParams(params) : undefined;
  const res = await fetch(API + path, { method, headers: { Authorization: auth }, body });
  const json = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(`${method} ${path} → ${res.status} ${json?.error?.message ?? ''}`);
  return json;
}

async function list(group) {
  const all = [];
  let cursor;
  do {
    const q = new URLSearchParams({ prefix: group.prefix, max_results: '500', ...(cursor ? { next_cursor: cursor } : {}) });
    const page = await call('GET', `/resources/${group.type}/upload?${q}`);
    all.push(...page.resources);
    cursor = page.next_cursor;
  } while (cursor);
  return all;
}

let moved = 0;
for (const group of GROUPS) {
  const resources = await list(group);
  const todo = resources.filter((r) => r.asset_folder !== group.folder);
  console.log(`${group.folder}: ${resources.length} file, cần chuyển ${todo.length}`);
  for (const r of todo) {
    if (DRY) {
      console.log(`  · ${r.public_id}  (đang ở "${r.asset_folder ?? ''}")`);
      continue;
    }
    await call('POST', `/resources/${group.type}/upload/${encodeURIComponent(r.public_id).replace(/%2F/g, '/')}`, {
      asset_folder: group.folder,
    });
    moved++;
    process.stdout.write(`\r  đã chuyển ${moved}`);
  }
  if (!DRY && todo.length) process.stdout.write('\n');
}
console.log(DRY ? 'Chạy thử xong, chưa đổi gì.' : `Xong: chuyển ${moved} file.`);
