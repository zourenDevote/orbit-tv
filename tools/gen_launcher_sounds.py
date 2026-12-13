#!/usr/bin/env python3
"""Generate the ORBIT TV launcher WAV sounds (pure stdlib, no deps).

Outputs 44.1kHz mono 16-bit PCM into launcher/assets/:
  tick.wav    metallic wheel tick
  select.wav  deep hextech chime
  launch.wav  energy surge on app launch
  panel.wav   quick-panel tick
  power.wav   low power confirm tone
"""
import math
import random
import struct
import wave
from pathlib import Path

SR = 44100
ASSETS = Path(__file__).resolve().parent.parent / "launcher" / "assets"


def add_tone(master, start, dur, f0, f1=None, amp=0.2, decay=8.0,
             kind="sine", attack=0.004):
    n = max(1, int(SR * dur))
    s0 = int(start * SR)
    phase = 0.0
    for i in range(n):
        t = i / SR
        f = f0 if f1 is None else f0 * (f1 / f0) ** (i / max(1, n - 1))
        phase += 2.0 * math.pi * f / SR
        env = min(1.0, t / attack) * math.exp(-decay * t)
        if kind == "sine":
            v = math.sin(phase)
        elif kind == "tri":
            v = (2.0 / math.pi) * math.asin(math.sin(phase))
        elif kind == "saw":
            v = 0.0
            for k in range(1, 7):
                v += math.sin(phase * k) / k
            v *= 0.5
        else:
            v = math.sin(phase)
        idx = s0 + i
        if idx < len(master):
            master[idx] += v * amp * env


def add_noise(master, start, dur, amp, decay=45.0, highpass=True):
    n = max(1, int(SR * dur))
    s0 = int(start * SR)
    prev = 0.0
    for i in range(n):
        t = i / SR
        nz = random.uniform(-1.0, 1.0)
        if highpass:
            nz, prev = nz - prev, nz
        idx = s0 + i
        if idx < len(master):
            master[idx] += nz * amp * math.exp(-decay * t)


def add_echo(master, delay=0.085, wet=0.30):
    n = int(SR * delay)
    if n <= 0 or n >= len(master):
        return
    src = list(master)
    for i in range(n, len(master)):
        master[i] += src[i - n] * wet


def render(duration):
    return [0.0] * int(SR * duration)


def write(master, name, peak=0.82):
    top = max(1e-9, max(abs(v) for v in master))
    scale = peak / top
    frames = bytearray()
    for v in master:
        s = int(max(-1.0, min(1.0, v * scale)) * 32767)
        frames += struct.pack("<h", s)
    out = ASSETS / name
    with wave.open(str(out), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(bytes(frames))
    print(f"{name}: {len(master)/SR:.2f}s, {out.stat().st_size} bytes")


def tick():
    m = render(0.16)
    add_tone(m, 0.0, 0.05, 2500, 1400, amp=0.34, decay=55, kind="sine")
    add_tone(m, 0.0, 0.05, 3750, 2100, amp=0.16, decay=70, kind="sine")
    add_tone(m, 0.004, 0.13, 1480, amp=0.18, decay=26, kind="sine")
    add_tone(m, 0.004, 0.10, 4440, amp=0.07, decay=50, kind="sine")
    add_noise(m, 0.0, 0.015, 0.22, decay=60, highpass=True)
    write(m, "tick.wav")


def select():
    m = render(0.85)
    add_tone(m, 0.0, 0.60, 880, amp=0.26, decay=5.0)
    add_tone(m, 0.02, 0.50, 1318.5, amp=0.15, decay=6.5)
    add_tone(m, 0.035, 0.36, 1760, amp=0.09, decay=8.5)
    add_tone(m, 0.10, 0.30, 2637, amp=0.045, decay=10.0)
    add_tone(m, 0.0, 0.20, 150, 95, amp=0.28, decay=14.0)
    add_echo(m, 0.085, 0.28)
    write(m, "select.wav")


def launch():
    m = render(0.75)
    add_tone(m, 0.0, 0.30, 160, 1500, amp=0.26, decay=6.0, kind="saw")
    add_tone(m, 0.0, 0.32, 120, 52, amp=0.30, decay=8.0)
    add_tone(m, 0.24, 0.40, 1318.5, amp=0.10, decay=7.0)
    add_tone(m, 0.26, 0.32, 1975.5, amp=0.06, decay=9.0)
    add_noise(m, 0.0, 0.26, 0.12, decay=10.0, highpass=False)
    add_echo(m, 0.09, 0.22)
    write(m, "launch.wav")


def panel():
    m = render(0.12)
    add_tone(m, 0.0, 0.06, 1420, 980, amp=0.24, decay=45, kind="tri")
    add_noise(m, 0.0, 0.01, 0.18, decay=70, highpass=True)
    write(m, "panel.wav")


def power():
    m = render(1.0)
    add_tone(m, 0.0, 0.62, 196, 98, amp=0.28, decay=5.0)
    add_tone(m, 0.02, 0.46, 392, 196, amp=0.13, decay=6.5, kind="tri")
    add_tone(m, 0.0, 0.50, 98, amp=0.18, decay=6.0)
    add_echo(m, 0.11, 0.20)
    write(m, "power.wav")


if __name__ == "__main__":
    ASSETS.mkdir(parents=True, exist_ok=True)
    tick()
    select()
    launch()
    panel()
    power()
