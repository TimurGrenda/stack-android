#!/usr/bin/env python3
"""Synthesises the paper sounds in app/src/main/res/raw/ (no recordings, so no licences to track).

    python3 scripts/make_sounds.py        # needs numpy

Paper crumpling is a burst of tiny crackles: each one a click of high-passed noise a few
milliseconds long, louder ones rarer than quiet ones, over a faint rustle. The toss is a
last hard squeeze followed by a whoosh of band-passed noise.
"""
import os
import wave

import numpy as np

RATE = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


def biquad(x, kind, f, q=0.7):
    """RBJ biquad filter (lowpass / highpass / bandpass)."""
    w = 2 * np.pi * f / RATE
    a = np.sin(w) / (2 * q)
    c = np.cos(w)
    if kind == "lp":
        b = [(1 - c) / 2, 1 - c, (1 - c) / 2]
    elif kind == "hp":
        b = [(1 + c) / 2, -(1 + c), (1 + c) / 2]
    else:
        b = [a, 0, -a]
    den = [1 + a, -2 * c, 1 - a]
    b = [v / den[0] for v in b]
    a1, a2 = den[1] / den[0], den[2] / den[0]
    y = np.zeros_like(x)
    x1 = x2 = y1 = y2 = 0.0
    for i, v in enumerate(x):
        o = b[0] * v + b[1] * x1 + b[2] * x2 - a1 * y1 - a2 * y2
        x2, x1, y2, y1 = x1, v, y1, o
        y[i] = o
    return y


def sweep_bandpass(x, freqs, q):
    """Band-pass whose centre follows [freqs] sample by sample (one filter state, so no clicks)."""
    y = np.zeros_like(x)
    x1 = x2 = y1 = y2 = 0.0
    for i, v in enumerate(x):
        w = 2 * np.pi * freqs[i] / RATE
        a = np.sin(w) / (2 * q)
        c = np.cos(w)
        d = 1 + a
        o = (a * v - a * x2 + 2 * c * y1 - (1 - a) * y2) / d
        x2, x1, y2, y1 = x1, v, y1, o
        y[i] = o
    return y


def crackles(rng, seconds, rate_per_s, loudness=1.0, shape=None):
    """A crackle track: Poisson clicks with power-law loudness. [shape] scales the click rate over time."""
    n = int(seconds * RATE)
    out = np.zeros(n)
    t = 0.0
    while True:
        local = rate_per_s * (shape(t / seconds) if shape else 1.0)
        t += rng.exponential(1.0 / max(local, 1.0))
        if t >= seconds:
            break
        start = int(t * RATE)
        length = int(RATE * rng.uniform(0.0006, 0.004))
        amp = loudness * min(1.0, 0.08 * rng.pareto(1.6) + 0.04)
        click = rng.standard_normal(length + 64) * np.exp(-np.linspace(0, rng.uniform(3, 8), length + 64))
        # Each crackle rings at its own pitch: a fold snapping, not white noise.
        click = biquad(click, "bp", rng.uniform(1500, 7000), q=rng.uniform(1.2, 3.0))[:length] * 4
        end = min(n, start + length)
        out[start:end] += amp * click[: end - start]
    return out


def rustle(rng, seconds, level):
    noise = rng.standard_normal(int(seconds * RATE))
    return level * biquad(biquad(noise, "hp", 1800), "lp", 9000)


def envelope(n, attack, release):
    env = np.ones(n)
    a, r = int(attack * RATE), int(release * RATE)
    env[:a] = np.linspace(0, 1, a)
    env[n - r:] = np.linspace(1, 0, r) ** 2
    return env


def finish(x, peak):
    x = biquad(x, "hp", 700)  # paper has little body; keeps it from thumping on phone speakers
    x = x / (np.max(np.abs(x)) + 1e-9)
    x = np.tanh(2.5 * x) / np.tanh(2.5)  # soft compression: the quiet crackles carry too
    return np.clip(x * peak, -1, 1)


def write(name, x):
    path = os.path.join(OUT, name + ".wav")
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes((x * 32767).astype("<i2").tobytes())
    print(path, f"{len(x) / RATE:.2f}s")


def crinkle(seed):
    rng = np.random.default_rng(seed)
    secs = rng.uniform(0.16, 0.24)
    x = crackles(rng, secs, rng.uniform(220, 320), shape=lambda u: 0.4 + 1.6 * np.sin(np.pi * u))
    x += rustle(rng, secs, 0.012)
    x *= envelope(len(x), 0.01, 0.06)
    return finish(x, 0.8)


def toss(seed):
    rng = np.random.default_rng(seed)
    squeeze = 0.22
    x = crackles(rng, squeeze, 600, shape=lambda u: 1.4 - u)
    x += rustle(rng, squeeze, 0.02)
    x *= envelope(len(x), 0.004, 0.08)
    x = finish(x, 0.9)
    # Whoosh: noise through a band that sweeps up and back down as the ball flies past.
    secs = 0.42
    n = int(secs * RATE)
    noise = rng.standard_normal(n)
    u = np.arange(n) / n
    whoosh = sweep_bandpass(noise, 500 + 1400 * np.sin(np.pi * np.minimum(1.0, u * 1.3)), q=1.4)
    whoosh *= np.sin(np.pi * np.linspace(0, 1, n)) ** 1.5
    whoosh = whoosh / (np.max(np.abs(whoosh)) + 1e-9) * 0.45
    out = np.zeros(int(0.12 * RATE) + n)
    out[: len(x)] += x
    out[int(0.12 * RATE):] += whoosh
    return np.clip(out, -1, 1)


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for i in range(4):
        write(f"paper_crinkle_{i + 1}", crinkle(100 + i))
    write("paper_toss", toss(7))
