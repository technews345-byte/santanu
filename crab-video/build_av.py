import json, subprocess, re
D = "tts/"
lines = json.load(open(D+"lines.json")); durs = json.load(open(D+"durs.json"))
starts = [0.3, 4.6, 7.0, 9.9, 13.0, 16.6]
TOTAL = 19.6
HL = {"millions","red","crabs","road","tunnel","waves","sea","cars"}

# ---- narration track ----
inputs, filt = [], []
for i, st in enumerate(starts):
    inputs += ["-i", f"{D}line_{i}.wav"]
    filt.append(f"[{i}:a]adelay={int(st*1000)}:all=1[a{i}]")
n = len(starts)
# soft ambient pad (Am - F - C - G) built from sines
pad = ("aevalsrc='0.05*(sin(2*PI*220*t)+sin(2*PI*261.6*t)+sin(2*PI*329.6*t))*lt(t,5)"
       "+0.05*(sin(2*PI*174.6*t)+sin(2*PI*220*t)+sin(2*PI*261.6*t))*between(t,5,10)"
       "+0.05*(sin(2*PI*130.8*t)+sin(2*PI*196*t)+sin(2*PI*329.6*t))*between(t,10,15)"
       f"+0.05*(sin(2*PI*196*t)+sin(2*PI*246.9*t)+sin(2*PI*293.7*t))*gte(t,15)':s=24000:d={TOTAL}")
filt.append(f"{pad},lowpass=f=900,afade=t=in:d=1.5,afade=t=out:st={TOTAL-2}:d=2,volume=0.55,aecho=0.8:0.7:120:0.35[pad]")
filt.append(f"anoisesrc=color=pink:sample_rate=24000:duration={TOTAL}:seed=7,highpass=f=1800,lowpass=f=7000,tremolo=f=11:d=0.7,volume=0.05,afade=t=in:d=1[rus]")
filt.append("".join(f"[a{i}]" for i in range(n)) + f"amix=inputs={n}:normalize=0,volume=1.6[vo]")
filt.append(f"[vo][pad][rus]amix=inputs=3:normalize=0,atrim=0:{TOTAL},alimiter=limit=0.9[out]")
subprocess.run(["ffmpeg","-v","error","-y",*inputs,"-filter_complex",";".join(filt),"-map","[out]","-ar","48000","-ac","2","audio.wav"], check=True)

# ---- captions (ASS): 2-4 word chunks, timed by characters, pop-in ----
def ts(t):
    h=int(t//3600); m=int(t%3600//60); s=t%60
    return f"{h}:{m:02d}:{s:05.2f}"
ev=[]
for line, st, du in zip(lines, starts, durs):
    words = line.split()
    chunks, cur = [], []
    for w in words:
        cur.append(w)
        if len(" ".join(cur)) >= 13 or w[-1] in ",.":
            chunks.append(cur); cur = []
    if cur: chunks.append(cur)
    total_c = sum(len(" ".join(c)) for c in chunks)
    t = st
    for c in chunks:
        d = du * len(" ".join(c)) / total_c
        txt = []
        for w in c:
            core = re.sub(r"[^a-z]", "", w.lower())
            txt.append("{\\c&H00D7FF&}" + w + "{\\c&HFFFFFF&}" if core in HL else w)
        ev.append(f"Dialogue: 0,{ts(t)},{ts(t+d)},Cap,,0,0,0,,{{\\pos(360,700)\\fscx80\\fscy80\\t(0,90,\\fscx105\\fscy105)\\t(90,160,\\fscx100\\fscy100)}}" + " ".join(txt))
        t += d
ass = f"""[Script Info]
ScriptType: v4.00+
PlayResX: 720
PlayResY: 1280
WrapStyle: 0

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Cap,Inter ExtraBold,58,&H00FFFFFF,&H00FFFFFF,&H00000000,&H64000000,0,0,0,0,100,100,0,0,1,4.5,2,5,60,60,0,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
""" + "\n".join(ev) + "\n"
open("captions.ass","w").write(ass)
print(len(ev), "caption chunks")
