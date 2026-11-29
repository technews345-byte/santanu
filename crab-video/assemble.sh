#!/bin/bash
set -e
cd "$(dirname "$0")"
ffmpeg -v error -y -framerate 48 -i frames/f_%04d.jpg -i audio.wav \
  -filter_complex "[0:v]tmix=frames=2,select='eq(mod(n\,2)\,1)',setpts=N/24/TB,unsharp=5:5:0.4,ass=captions.ass[v]" \
  -map "[v]" -map 1:a -r 24 -c:v libx264 -preset slow -crf 17 -pix_fmt yuv420p -c:a aac -b:a 192k -shortest -movflags +faststart crab_tunnel_v2.mp4
