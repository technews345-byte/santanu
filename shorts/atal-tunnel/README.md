# Atal Tunnel: a 3D-animated Hinglish Short

A 49-second vertical explainer (hook → problem → "raaz" → reveal → numbers → payoff), built entirely from code:
procedural 3D scenes in three.js, rendered frame by frame in headless Chromium, with synthesised music and effects.

| File | What it does |
|---|---|
| `script.md` | the script, voice-delivery marks for each line, sources, and the honesty note for the description |
| `vo-lines.json` | the eight lines: on-screen Hinglish caption and the Devanagari text the voice engine reads |
| `vo.py` | voiceover (Piper guide voice, or your own takes) and `build/timeline.json` that times everything |
| `scene.html`, `scene.js` | the 3D sets (mountain and pass, cutaway, tunnel interior, escape-passage cross-section, map, finale), captions and titles |
| `render.mjs` | renders `build/frames/*.jpg`; `--stills 3,12,20` for quick checks |
| `music.py` | music bed and sound effects, generated here (nothing to license) |
| `build.sh` | runs it all and mixes `build/atal-tunnel-short.mp4` at −14 LUFS |

```bash
npm install                                   # three.js
pip install piper-tts numpy
./build.sh /path/to/hi_IN-rohan-medium.onnx   # guide voice
./build.sh --recorded                         # your own voice: build/lines/01.wav … 08.wav, 22.05 kHz mono
```

**The guide voice is for timing only.** Piper's `hi_IN-rohan` voice is trained on IIT Madras IndicTTS data whose licence
does not clearly allow commercial use (`hi_IN-pratham` is CC BY-NC-SA, non-commercial). Before publishing on a
monetised channel, record the lines yourself (see the delivery marks in `script.md`) or use a voice you have a licence for.
