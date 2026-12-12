#!/usr/bin/env python3
"""Synthesises ChessMind's board sounds (no samples, so no licensing questions).

    python3 tools/sounds/make_sounds.py android/core/board/src/main/res/raw

Each "knock" is a piece meeting a wooden board: a very short filtered click for the contact, a few damped wooden
modes for the body, and a low thump for the board. Capture, castle, check and game end are built from the same parts.
Output: 16-bit mono WAV at 44.1 kHz, peak -3 dBFS.
"""
import struct
import sys
import wave
from pathlib import Path

import numpy as np

RATE = 44100
rng = np.random.default_rng(7)  # fixed seed: the files are reproducible


def t_axis(seconds):
    return np.arange(int(RATE * seconds)) / RATE


def lowpass(x, cutoff):
    a = np.exp(-2 * np.pi * cutoff / RATE)
    y = np.empty_like(x)
    acc = 0.0
    for i, v in enumerate(x):
        acc = (1 - a) * v + a * acc
        y[i] = acc
    return y


def knock(pitch=1.0, weight=1.0, length=0.16):
    t = t_axis(length)
    # Contact: ~2 ms of band-limited noise.
    click = rng.standard_normal(len(t)) * np.exp(-t / 0.0011)
    click = lowpass(click, 5200 * pitch) - lowpass(click, 900 * pitch)
    # Body: damped modes of a small wooden piece.
    body = np.zeros_like(t)
    for f, amp, tau in ((610, 1.0, 0.030), (1270, 0.55, 0.018), (2390, 0.30, 0.010), (3550, 0.12, 0.006)):
        body += amp * np.sin(2 * np.pi * f * pitch * t + rng.uniform(0, 6.28)) * np.exp(-t / tau)
    # Board: a soft low thump.
    thump = np.sin(2 * np.pi * 150 * t) * np.exp(-t / 0.035) * (1 - np.exp(-t / 0.002))
    x = 1.6 * click + 0.55 * body + 0.65 * weight * thump
    x *= 1 - np.exp(-t / 0.0004)  # no click at sample 0
    return x


def place(total, parts):
    out = np.zeros(int(RATE * total))
    for start, sig, gain in parts:
        i = int(RATE * start)
        n = min(len(sig), len(out) - i)
        out[i:i + n] += gain * sig[:n]
    return out


def bell(freq, length, tau):
    t = t_axis(length)
    x = sum(a * np.sin(2 * np.pi * freq * m * t) * np.exp(-t / (tau / m ** 0.7)) for m, a in ((1, 1.0), (2.01, 0.35), (3.02, 0.12)))
    return x * (1 - np.exp(-t / 0.004))


SOUNDS = {
    "move": lambda: place(0.18, [(0, knock(), 1.0)]),
    # Two pieces meet: a brighter, heavier double knock.
    "capture": lambda: place(0.22, [(0, knock(1.18, 1.2), 1.0), (0.022, knock(0.92, 0.8), 0.8)]),
    # King, then rook.
    "castle": lambda: place(0.30, [(0, knock(1.0), 0.9), (0.105, knock(0.9, 1.1), 1.0)]),
    "check": lambda: place(0.45, [(0, knock(1.05), 1.0), (0.03, bell(1318.5, 0.42, 0.16), 0.28)]),
    "promote": lambda: place(0.45, [(0, knock(1.1), 1.0), (0.04, bell(1568.0, 0.40, 0.14), 0.22)]),
    # A soft rising two-note chime.
    "game_end": lambda: place(1.1, [(0, bell(659.3, 1.0, 0.35), 0.5), (0.16, bell(987.8, 0.9, 0.38), 0.45)]),
}


def write(path, x):
    x = x / np.max(np.abs(x)) * 10 ** (-3 / 20)
    fade = int(RATE * 0.012)
    x[-fade:] *= np.linspace(1, 0, fade)
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(v * 32767)) for v in x))


if __name__ == "__main__":
    out = Path(sys.argv[1] if len(sys.argv) > 1 else ".")
    out.mkdir(parents=True, exist_ok=True)
    for name, make in SOUNDS.items():
        write(out / f"cm_{name}.wav", make())
        print(out / f"cm_{name}.wav")
