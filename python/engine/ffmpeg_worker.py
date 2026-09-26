#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
G134 media engine (Python).
Общается с JVM через JSON-строки в stdout.
Команды:
  probe  --input VIDEO
  extract --input VIDEO --output DIR [--format jpg] [--max-frames N] [--quality 2]
"""
import argparse
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path


def emit(payload):
    sys.stdout.write(json.dumps(payload, ensure_ascii=False) + "\n")
    sys.stdout.flush()


def which_tool(name):
    found = shutil.which(name)
    if found:
        return found
    project = Path(os.getcwd())
    candidates = [
        project / "ffmpeg" / "bin" / f"{name}.exe",
        project / "ffmpeg" / f"{name}.exe",
        project / f"{name}.exe",
        Path(r"C:\ffmpeg\bin") / f"{name}.exe",
    ]
    for c in candidates:
        if c.exists():
            return str(c)
    return None


def run_ffprobe(video: str) -> dict:
    ffprobe = which_tool("ffprobe")
    if not ffprobe:
        raise RuntimeError("ffprobe не найден. Положи ffmpeg в PATH или в ./ffmpeg/bin/")

    cmd = [
        ffprobe, "-v", "error",
        "-show_entries", "format=duration,size,bit_rate,format_name",
        "-show_entries", "stream=width,height,codec_name,r_frame_rate,nb_frames,codec_type",
        "-of", "json",
        video,
    ]
    raw = subprocess.check_output(cmd, stderr=subprocess.STDOUT)
    data = json.loads(raw.decode("utf-8", errors="replace"))

    fmt = data.get("format") or {}
    video_stream = {}
    for s in data.get("streams") or []:
        if s.get("codec_type") == "video":
            video_stream = s
            break

    fps = 0.0
    rate = video_stream.get("r_frame_rate") or "0/1"
    if "/" in str(rate):
        num, den = rate.split("/", 1)
        try:
            den_f = float(den)
            fps = float(num) / den_f if den_f else 0.0
        except ValueError:
            fps = 0.0

    duration = float(fmt.get("duration") or 0)
    nb = video_stream.get("nb_frames")
    try:
        total_frames = int(nb) if nb and str(nb).isdigit() else int(duration * fps) if fps else 0
    except Exception:
        total_frames = 0

    return {
        "type": "info",
        "fileName": Path(video).name,
        "fileSize": int(fmt.get("size") or Path(video).stat().st_size),
        "duration": duration,
        "width": int(video_stream.get("width") or 0),
        "height": int(video_stream.get("height") or 0),
        "fps": fps,
        "codec": video_stream.get("codec_name") or "",
        "bitrate": int(fmt.get("bit_rate") or 0),
        "format": fmt.get("format_name") or "",
        "totalFrames": total_frames,
    }


def extract_frames(video, output, fmt, quality, max_frames):
    ffmpeg = which_tool("ffmpeg")
    if not ffmpeg:
        raise RuntimeError("ffmpeg не найден. Положи ffmpeg в PATH или в ./ffmpeg/bin/")

    out_dir = Path(output)
    out_dir.mkdir(parents=True, exist_ok=True)
    pattern = str(out_dir / f"frame_%08d.{fmt}")

    info = run_ffprobe(video)
    emit(info)
    total = int(info.get("totalFrames") or 0)

    cmd = [
        ffmpeg, "-hide_banner", "-i", video,
        "-vsync", "0",
        "-q:v", str(quality),
        "-start_number", "0",
        "-y",
    ]
    if max_frames and max_frames > 0:
        cmd.extend(["-frames:v", str(max_frames)])
        total = min(total, max_frames) if total else max_frames
    cmd.append(pattern)

    proc = subprocess.Popen(
        cmd,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    frame_re = re.compile(r"frame=\s*(\d+)")
    last_emit = -1
    assert proc.stdout is not None
    for line in proc.stdout:
        m = frame_re.search(line)
        if not m:
            continue
        current = int(m.group(1))
        if current == last_emit:
            continue
        last_emit = current
        percent = int(current * 100 / total) if total > 0 else min(99, current // 10)
        if current % 10 == 0 or (total and current == total):
            emit({
                "type": "progress",
                "frame": current,
                "total": total,
                "percent": min(99, percent),
            })
    code = proc.wait()
    if code != 0:
        raise RuntimeError(f"ffmpeg сдох с кодом {code}")

    frames = list(out_dir.glob(f"frame_*.{fmt}"))
    emit({"type": "progress", "frame": len(frames), "total": len(frames), "percent": 100})
    return len(frames)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cmd", required=True, choices=["probe", "extract"])
    parser.add_argument("--input")
    parser.add_argument("--output")
    parser.add_argument("--format", default="jpg")
    parser.add_argument("--quality", type=int, default=2)
    parser.add_argument("--max-frames", type=int, default=0)
    args = parser.parse_args()

    try:
        if args.cmd == "probe":
            if not args.input:
                raise RuntimeError("--input обязателен")
            emit(run_ffprobe(args.input))
            return 0

        if not args.input or not args.output:
            raise RuntimeError("--input и --output обязательны")
        count = extract_frames(
            args.input,
            args.output,
            args.format,
            args.quality,
            args.max_frames if args.max_frames > 0 else None,
        )
        emit({"type": "done", "frames": count, "message": "ok"})
        return 0
    except Exception as exc:
        emit({"type": "error", "message": str(exc)})
        return 1


if __name__ == "__main__":
    sys.exit(main())
