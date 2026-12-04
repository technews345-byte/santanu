#!/usr/bin/env bash
# Build the Atal Tunnel short end to end.
#   ./build.sh /path/to/hi_IN-rohan-medium.onnx     guide voice from Piper
#   ./build.sh --recorded                           your own takes in build/lines/01.wav ... 08.wav (22.05 kHz mono)
# Needs: python3 + numpy + piper-tts, node + playwright (Chromium), ffmpeg, and `npm install` here (three.js).
set -euo pipefail
cd "$(dirname "$0")"

if [[ "${1:-}" == "--recorded" ]]; then
  python3 vo.py --use-recorded
else
  python3 vo.py --voice "${1:?give the Piper voice model, or --recorded}" --length-scale 0.85
fi
python3 music.py
rm -rf build/frames
node render.mjs --fps 30

ffmpeg -v error -y -framerate 30 -i build/frames/%05d.jpg \
  -i build/vo.wav -i build/music.wav -i build/sfx.wav \
  -filter_complex "
    [1:a]aresample=48000,pan=stereo|c0=c0|c1=c0,highpass=f=80,acompressor=threshold=-20dB:ratio=3:attack=5:release=120,volume=1.0,asplit=2[vo][key];
    [2:a]volume=0.55[mus];
    [mus][key]sidechaincompress=threshold=0.03:ratio=8:attack=20:release=350[duck];
    [3:a]volume=0.7[fx];
    [vo][duck][fx]amix=inputs=3:normalize=0,loudnorm=I=-14:TP=-1.0:LRA=9[aout]" \
  -map 0:v -map "[aout]" -c:v libx264 -preset slow -crf 18 -pix_fmt yuv420p -r 30 \
  -c:a aac -b:a 192k -ar 48000 -shortest -movflags +faststart build/atal-tunnel-short.mp4

echo "done: build/atal-tunnel-short.mp4"
