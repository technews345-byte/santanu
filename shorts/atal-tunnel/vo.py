#!/usr/bin/env python3
"""Synthesise the guide voiceover line by line and write the timeline the animation follows.

    python3 vo.py --voice /path/to/hi_IN-rohan-medium.onnx [--out build]

Writes build/vo.wav (mono 22.05 kHz) and build/timeline.json:
{"duration": s, "lines": [{"id", "scene", "caption", "start", "end"}, ...]}

Swap in your own recording later: keep the line order, re-time timeline.json to it
(or record each line as build/lines/NN.wav and run with --use-recorded).
"""
import argparse
import json
import subprocess
import sys
import wave
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
LEAD_IN = 0.35  # seconds of room tone before the first word


def read_wav(path: Path) -> tuple[np.ndarray, int]:
    with wave.open(str(path)) as w:
        sr = w.getframerate()
        data = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(np.float32) / 32768
    return data, sr


def trim(x: np.ndarray, sr: int, thresh: float = 0.01) -> np.ndarray:
    idx = np.where(np.abs(x) > thresh)[0]
    if len(idx) == 0:
        return x
    pad = int(0.04 * sr)
    return x[max(0, idx[0] - pad): idx[-1] + pad]


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--voice", help="Piper .onnx voice model")
    ap.add_argument("--out", default=str(HERE / "build"))
    ap.add_argument("--length-scale", type=float, default=0.92, help="<1 is faster")
    ap.add_argument("--use-recorded", action="store_true", help="use build/lines/NN.wav instead of Piper")
    args = ap.parse_args()

    out = Path(args.out)
    (out / "lines").mkdir(parents=True, exist_ok=True)
    lines = json.loads((HERE / "vo-lines.json").read_text(encoding="utf-8"))

    pieces, timeline, t, sr = [], [], LEAD_IN, None
    for line in lines:
        wav = out / "lines" / f"{line['id']:02d}.wav"
        if not args.use_recorded:
            if not args.voice:
                sys.exit("--voice is required unless --use-recorded")
            subprocess.run(
                [sys.executable, "-m", "piper", "-m", args.voice, "-f", str(wav),
                 "--length-scale", str(args.length_scale), "--noise-scale", "0.5", "--noise-w-scale", "0.4"],
                input=line["tts"].encode("utf-8"), check=True, capture_output=True,
            )
        audio, this_sr = read_wav(wav)
        sr = sr or this_sr
        if this_sr != sr:
            sys.exit(f"{wav} is {this_sr} Hz, expected {sr} Hz")
        audio = trim(audio, sr)
        start = t
        t += len(audio) / sr
        timeline.append({"id": line["id"], "scene": line["scene"], "caption": line["caption"],
                         "start": round(start, 3), "end": round(t, 3)})
        pieces.append(audio)
        gap = line.get("pause_after", 0.2)
        pieces.append(np.zeros(int(gap * sr), dtype=np.float32))
        t += gap

    full = np.concatenate([np.zeros(int(LEAD_IN * sr), dtype=np.float32)] + pieces)
    full = full / max(1e-6, np.abs(full).max()) * 0.89
    with wave.open(str(out / "vo.wav"), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes((full * 32767).astype(np.int16).tobytes())
    duration = round(len(full) / sr, 3)
    (out / "timeline.json").write_text(json.dumps({"duration": duration, "lines": timeline}, ensure_ascii=False, indent=1),
                                       encoding="utf-8")
    for line in timeline:
        print(f"{line['id']}  {line['start']:6.2f}–{line['end']:6.2f}  {line['scene']}")
    print(f"total {duration:.2f} s")
    return 0


if __name__ == "__main__":
    sys.exit(main())
