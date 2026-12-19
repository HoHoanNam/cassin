#!/usr/bin/env python3
"""
Sinh audio cho dataset Luyện nghe bằng Kokoro TTS (Kokoro-82M, Apache-2.0), chạy offline trên CPU.

    pip install kokoro-onnx lameenc
    python scripts/generate-listening-audio.py                 # sinh bài nào chưa có audio
    python scripts/generate-listening-audio.py --only a1-c01,b2-t01 --force
    python scripts/generate-listening-audio.py --check         # chỉ kiểm tra audio đã sinh

Đọc dataset/listening/<LEVEL>.json, với mỗi bài:
  1. đọc từng câu của kịch bản bằng giọng theo vai (W1, W2 = nữ; M1, M2 = nam; N = người dẫn)
  2. ghép lại, chèn khoảng lặng giữa các lượt lời
  3. mã hóa MP3 mono 24 kHz 48 kbps → dataset/listening/audio/<LEVEL>/<id>.mp3
  4. ghi "audio": {file, seconds, bytes, accent, voices} vào lại file JSON (script nạp dùng để biết bài nào đã có audio)

Quy định audio (khớp ListeningRules ở backend):
  bài nghe nhanh  (clip) : ≤ 30 giây,   file ≤ 256 KB
  bài theo chủ đề (set)  : 60–120 giây, file ≤ 1 MB
Bài vượt giới hạn: tự chỉnh tốc độ đọc (0.8–1.15) rồi đọc lại; vẫn không được thì báo lỗi để sửa kịch bản.

Model + giọng tải một lần từ Hugging Face (onnx-community/Kokoro-82M-v1.0-ONNX) vào --cache
(mặc định ~/.cache/cassin-kokoro). Máy không vào được huggingface.co: tải tay 2 thứ sau rồi đặt vào thư mục cache:
  onnx/model.onnx  và  voices/<tên giọng>.bin  (danh sách giọng ở VOICES bên dưới)
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import urllib.request
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parent.parent
HF = "https://huggingface.co/onnx-community/Kokoro-82M-v1.0-ONNX/resolve/main"
SAMPLE_RATE = 24000
LEVELS = ["A1", "A2", "B1", "B2", "C1", "C2"]

# Giọng theo giọng (accent) → vai. Bài chẵn giọng Mỹ, bài lẻ giọng Anh (IELTS dùng cả hai).
VOICES = {
    "US": {"W1": "af_heart", "W2": "af_bella", "M1": "am_michael", "M2": "am_fenrir", "N": "af_sarah"},
    "GB": {"W1": "bf_emma", "W2": "bf_isabella", "M1": "bm_george", "M2": "bm_fable", "N": "bf_alice"},
}
LANG = {"US": "en-us", "GB": "en-gb"}
# Trình độ thấp đọc chậm hơn một chút
SPEED = {"A1": 0.85, "A2": 0.9, "B1": 0.95, "B2": 1.0, "C1": 1.0, "C2": 1.0}
LIMITS = {
    "CLIP": {"min": 1.0, "max": 30.0, "bytes": 256 * 1024},
    "TOPIC": {"min": 60.0, "max": 120.0, "bytes": 1024 * 1024},
}
LEAD_IN, TAIL = 0.35, 0.6           # giây lặng ở đầu / cuối file
TURN_GAP, SAME_SPEAKER_GAP = 0.5, 0.3  # giữa hai người nói / hai câu cùng người
BITRATE = 48


def download(url: str, dest: Path) -> None:
    if dest.exists() and dest.stat().st_size > 0:
        return
    dest.parent.mkdir(parents=True, exist_ok=True)
    print(f"  ↓ {url}")
    tmp = dest.with_suffix(dest.suffix + ".part")
    with urllib.request.urlopen(url, timeout=120) as res, open(tmp, "wb") as out:
        shutil.copyfileobj(res, out)
    tmp.replace(dest)


def load_tts(cache: Path, model_file: str):
    from kokoro_onnx import Kokoro

    model = cache / "onnx" / model_file
    download(f"{HF}/onnx/{model_file}", model)
    names = sorted({v for accent in VOICES.values() for v in accent.values()})
    styles = {}
    for name in names:
        path = cache / "voices" / f"{name}.bin"
        download(f"{HF}/voices/{name}.bin", path)
        # File .bin của onnx-community = float32 thô, mỗi độ dài câu một vector style 256 chiều
        styles[name] = np.fromfile(path, dtype=np.float32).reshape(-1, 1, 256)
    voices_npz = cache / "voices.npz"
    np.savez(voices_npz, **styles)
    return Kokoro(str(model), str(voices_npz))


def accent_of(item: dict, index: int) -> str:
    return item.get("accent") or ("US" if index % 2 == 0 else "GB")


# Đánh vần "D-A-L-T-O-N": Kokoro đọc dính liền và đọc "A" thành "ơ" → đổi thành "D, A, L, T, O, N" để đọc từng chữ, có ngắt.
# Chỉ đổi chữ đưa vào TTS; kịch bản hiển thị cho học viên giữ nguyên.
SPELLED = re.compile(r"\b[A-Z](?:-[A-Z]){2,}\b")


def tts_text(text: str) -> str:
    return SPELLED.sub(lambda m: ", ".join(m.group(0).split("-")), text)


def synthesize(tts, item: dict, accent: str, speed: float) -> np.ndarray:
    voices = VOICES[accent]
    parts = [np.zeros(int(LEAD_IN * SAMPLE_RATE), dtype=np.float32)]
    previous = None
    for line in item["script"]:
        if previous is not None:
            gap = SAME_SPEAKER_GAP if line["speaker"] == previous else TURN_GAP
            parts.append(np.zeros(int(gap * SAMPLE_RATE), dtype=np.float32))
        audio, rate = tts.create(tts_text(line["text"]), voice=voices[line["speaker"]], speed=speed, lang=LANG[accent])
        assert rate == SAMPLE_RATE
        parts.append(audio.astype(np.float32))
        previous = line["speaker"]
    parts.append(np.zeros(int(TAIL * SAMPLE_RATE), dtype=np.float32))
    audio = np.concatenate(parts)
    peak = float(np.max(np.abs(audio))) or 1.0
    return audio * (0.89 / peak)  # chuẩn hóa âm lượng (≈ -1 dBFS) để các bài nghe to đều nhau


def to_mp3(audio: np.ndarray) -> bytes:
    pcm = (np.clip(audio, -1, 1) * 32767).astype("<i2").tobytes()
    try:
        import lameenc

        enc = lameenc.Encoder()
        enc.set_bit_rate(BITRATE)
        enc.set_in_sample_rate(SAMPLE_RATE)
        enc.set_channels(1)
        enc.set_quality(2)
        return bytes(enc.encode(pcm) + enc.flush())
    except ImportError:
        ffmpeg = shutil.which("ffmpeg")
        if not ffmpeg:
            sys.exit("Cần 'pip install lameenc' hoặc cài ffmpeg để mã hóa MP3")
        res = subprocess.run(
            [ffmpeg, "-loglevel", "error", "-f", "s16le", "-ar", str(SAMPLE_RATE), "-ac", "1", "-i", "pipe:0",
             "-ac", "1", "-ar", str(SAMPLE_RATE), "-b:a", f"{BITRATE}k", "-f", "mp3", "pipe:1"],
            input=pcm, capture_output=True, check=True)
        return res.stdout


def fits(kind: str, seconds: float, size: int) -> str | None:
    lim = LIMITS[kind]
    if size > lim["bytes"]:
        return f"{size // 1024} KB > {lim['bytes'] // 1024} KB"
    if seconds > lim["max"]:
        return f"{seconds:.1f}s > {lim['max']:.0f}s"
    if seconds < lim["min"]:
        return f"{seconds:.1f}s < {lim['min']:.0f}s"
    return None


def render(tts, item: dict, kind: str, level: str, accent: str) -> tuple[np.ndarray, float, float]:
    """Đọc với tốc độ chuẩn của trình độ; quá dài / quá ngắn thì chỉnh tốc độ và đọc lại (tối đa 3 lần)."""
    speed = SPEED[level]
    lim = LIMITS[kind]
    for _ in range(4):
        audio = synthesize(tts, item, accent, speed)
        seconds = len(audio) / SAMPLE_RATE
        if lim["min"] <= seconds <= lim["max"]:
            return audio, seconds, speed
        target = (lim["max"] - 1.5) if seconds > lim["max"] else (lim["min"] + 1.5)
        new_speed = round(min(1.15, max(0.8, speed * seconds / target)), 2)
        if new_speed == speed:
            break
        speed = new_speed
    return audio, seconds, speed


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--dir", default=str(ROOT / "dataset" / "listening"))
    ap.add_argument("--cache", default=str(Path.home() / ".cache" / "cassin-kokoro"))
    ap.add_argument("--model", default="model.onnx", help="file trong onnx/ của repo HF (model.onnx = chất lượng cao nhất)")
    ap.add_argument("--only", help="danh sách id, cách nhau dấu phẩy")
    ap.add_argument("--force", action="store_true", help="sinh lại cả bài đã có audio")
    ap.add_argument("--check", action="store_true", help="chỉ kiểm tra audio đã sinh, không đọc gì")
    args = ap.parse_args()

    base = Path(args.dir)
    only = set(args.only.split(",")) if args.only else None
    tts = None
    problems, done = [], 0

    for level in LEVELS:
        path = base / f"{level}.json"
        if not path.exists():
            continue
        data = json.loads(path.read_text(encoding="utf-8"))
        changed = False
        items = [(i, "CLIP", c) for i, c in enumerate(data.get("clips", []))] + \
                [(i, "TOPIC", s) for i, s in enumerate(data.get("sets", []))]
        for index, kind, item in items:
            if only and item["id"] not in only:
                continue
            audio_info = item.get("audio")
            if args.check:
                if audio_info:
                    f = base / audio_info["file"]
                    problem = "thiếu file" if not f.exists() else fits(kind, audio_info["seconds"], f.stat().st_size)
                    if problem:
                        problems.append(f"{item['id']}: {problem}")
                continue
            if audio_info and not args.force and (base / audio_info["file"]).exists():
                continue
            if tts is None:
                print("Nạp Kokoro…")
                tts = load_tts(Path(args.cache), args.model)
            accent = accent_of(item, index)
            audio, seconds, speed = render(tts, item, kind, level, accent)
            mp3 = to_mp3(audio)
            problem = fits(kind, seconds, len(mp3))
            if problem:
                problems.append(f"{item['id']}: {problem} (đã thử tốc độ {speed}) → rút gọn / thêm kịch bản")
                print(f"  ✗ {item['id']} {problem}")
                continue
            rel = f"audio/{level}/{item['id']}.mp3"
            out = base / rel
            out.parent.mkdir(parents=True, exist_ok=True)
            out.write_bytes(mp3)
            item["audio"] = {
                "file": rel,
                "seconds": round(seconds, 1),
                "bytes": len(mp3),
                "sha256": hashlib.sha256(mp3).hexdigest()[:16],
                "accent": accent,
                "speed": speed,
                "voices": {k: VOICES[accent][k] for k in sorted({l["speaker"] for l in item["script"]})},
            }
            changed = True
            done += 1
            print(f"  ✓ {item['id']:8} {seconds:5.1f}s {len(mp3) // 1024:4d} KB  {accent} ×{speed}")
            # Ghi sau MỖI bài: dừng giữa chừng (Ctrl+C) không mất các bài đã sinh
            path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        if changed:
            path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    print(f"\nĐã sinh {done} bài." if not args.check else "\nKiểm tra xong.")
    if problems:
        print("Cần xử lý:")
        for p in problems:
            print("  -", p)
        sys.exit(1)


if __name__ == "__main__":
    main()
