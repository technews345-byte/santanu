import sys, json, soundfile as sf
from kokoro_onnx import Kokoro
k = Kokoro("kokoro-v1.0.onnx", "voices-v1.0.bin")
lines = json.load(open(sys.argv[1]))
out = []
for i, t in enumerate(lines):
    a, sr = k.create(t, voice="am_michael", speed=1.12, lang="en-us")
    sf.write(f"line_{i}.wav", a, sr); out.append(len(a)/sr); print(i, round(len(a)/sr,2), t)
json.dump(out, open("durs.json","w"))
