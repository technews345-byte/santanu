#!/usr/bin/env python3
"""Synthesise the music bed and sound effects for the short, timed to build/timeline.json.

Writes build/music.wav and build/sfx.wav (stereo 48 kHz). Everything is generated here,
so there is nothing to license.
"""
import json
import wave
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
SR = 48000
rng = np.random.default_rng(7)


def note(freq, dur, amp=0.2, attack=0.6, release=1.2, detune=0.003):
    t = np.arange(int(dur * SR)) / SR
    sig = sum(np.sin(2 * np.pi * freq * (1 + d) * t + ph) for d, ph in ((0, 0), (detune, 1.3), (-detune, 2.1))) / 3
    sig += 0.25 * np.sin(2 * np.pi * freq * 2 * t)               # a little brightness
    env = np.minimum(1, t / attack) * np.minimum(1, (dur - t) / release).clip(0)
    return amp * sig * env


def lowpass(x, cutoff):
    a = np.exp(-2 * np.pi * cutoff / SR)
    y = np.empty_like(x); acc = 0.0
    for i, v in enumerate(x):
        acc = (1 - a) * v + a * acc; y[i] = acc
    return y


def place(buf, sig, at):
    i = int(at * SR)
    if i >= len(buf): return
    n = min(len(sig), len(buf) - i)
    buf[i:i + n] += sig[:n]


def whoosh(dur=0.7, amp=0.35):
    n = int(dur * SR); t = np.arange(n) / SR
    noise = rng.standard_normal(n)
    sweep = np.cumsum(np.linspace(400, 3500, n) / SR)            # rising band
    band = noise * (0.5 + 0.5 * np.sin(2 * np.pi * sweep))
    env = np.sin(np.pi * t / dur) ** 2
    return amp * lowpass(band, 2500) * env


def impact(amp=0.9):
    n = int(1.6 * SR); t = np.arange(n) / SR
    boom = np.sin(2 * np.pi * (55 * t - 20 * t * t)) * np.exp(-t * 3.2)
    click = lowpass(rng.standard_normal(n), 900) * np.exp(-t * 30) * 0.6
    return amp * (boom + click)


def riser(dur=1.2, amp=0.25):
    n = int(dur * SR); t = np.arange(n) / SR
    f = 200 + 900 * (t / dur) ** 2
    return amp * np.sin(2 * np.pi * np.cumsum(f) / SR) * (t / dur) ** 2


def main():
    tl = json.loads((HERE / "build" / "timeline.json").read_text(encoding="utf-8"))
    dur = tl["duration"]; lines = {l["scene"]: l for l in tl["lines"]}
    n = int(dur * SR)
    music = np.zeros(n); sfx = np.zeros(n)

    # chords: tense minor while the valley is cut off, opening up from the reveal, major at the end
    A, C, D, E, F, G = 110.0, 130.81, 146.83, 164.81, 174.61, 196.0
    reveal, final = lines["cutaway"]["start"], lines["finale"]["start"]
    prog = [(0, [A, C * 2, E * 2]), (lines["pass"]["start"], [F / 2 * 2, A * 2, C * 2]),
            (reveal, [D, F * 2, A * 2]), (lines["inside"]["start"], [A, C * 2, E * 2]),
            (lines["section"]["start"], [F, A * 2, C * 4]), (lines["safety"]["start"], [G, D * 2, G * 2]),
            (lines["map"]["start"], [C * 2, E * 2, G * 2]), (final, [F, A * 2, C * 4]),
            (final + 3.0, [C * 2, E * 2, G * 2, C * 4])]
    for i, (start, chord) in enumerate(prog):
        end = prog[i + 1][0] if i + 1 < len(prog) else dur
        for f in chord:
            place(music, note(f, end - start + 1.0, amp=0.07, attack=0.8, release=1.0), start)
        place(music, note(chord[0] / 2, end - start + 1.0, amp=0.09, attack=0.4, release=1.0), start)   # bass
    # soft pulse from the reveal on, so the second half moves
    beat = 60 / 96
    t = reveal
    while t < dur - 1.5:
        k = np.arange(int(0.12 * SR)) / SR
        place(music, 0.10 * np.sin(2 * np.pi * 70 * k) * np.exp(-k * 28), t)
        t += beat
    # wind under the snowy opening
    wind = lowpass(rng.standard_normal(int(reveal * SR)), 500)
    wind *= 0.6 * (0.6 + 0.4 * np.sin(np.arange(len(wind)) / SR * 0.9)) * np.minimum(1, np.arange(len(wind)) / SR / 0.3)
    wind[-int(0.8 * SR):] *= np.linspace(1, 0, int(0.8 * SR))
    place(sfx, wind * 0.5, 0)

    for l in tl["lines"][1:]:
        place(sfx, whoosh(), max(0, l["start"] - 0.45))
    place(sfx, riser(), reveal + 1.2)
    place(sfx, impact(), lines["inside"]["start"] - 0.05)                            # "Atal Tunnel."
    place(sfx, impact(0.6), lines["section"]["start"] + 0.9)                         # "raaz?"
    place(sfx, impact(0.8), final + 0.42 * (dur - final) - 0.1)                       # out into daylight

    fade = int(1.5 * SR)
    music[-fade:] *= np.linspace(1, 0, fade)
    for name, x in (("music", music), ("sfx", sfx)):
        x = x / max(1e-6, np.abs(x).max()) * 0.8
        st = np.stack([x, np.roll(x, int(0.011 * SR))], axis=1)                     # a touch of width
        with wave.open(str(HERE / "build" / f"{name}.wav"), "wb") as w:
            w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((st * 32767).astype(np.int16).tobytes())
        print("wrote", name)


if __name__ == "__main__":
    main()
