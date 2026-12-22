#!/usr/bin/env python3
"""Synthétise tous les sons et la musique de Rapt Royal (créations originales).
Usage : python3 tools/sounds/gen_sounds.py   (numpy et ffmpeg requis)"""
import os, subprocess, wave
import numpy as np

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'assets', 'sounds')
rng = np.random.default_rng(7)


def t(d): return np.arange(int(SR * d)) / SR
def env(d, a=0.005, k=6.0):
    x = t(d); return np.minimum(1, x / a) * np.exp(-k * x / d) * np.minimum(1, (d - x) / 0.01)
def sweep(f0, f1, d): return np.sin(2 * np.pi * np.cumsum(np.linspace(f0, f1, len(t(d)))) / SR)
def noise(d, width):
    n = rng.uniform(-1, 1, len(t(d)) + width)
    return np.convolve(n, np.ones(width) / width, 'valid')[:len(t(d))] * width ** 0.5
def note(f, d, k=5.0, bright=0.3):
    x = t(d)
    return (np.sin(2*np.pi*f*x) + bright*np.sin(4*np.pi*f*x) + bright*0.5*np.sin(6*np.pi*f*x)) * env(d, 0.006, k)
def hz(m): return 440 * 2 ** ((m - 69) / 12)
def seq(notes, step, d, **kw):
    out = np.zeros(int(SR * (step * len(notes) + d)) + 1)
    for i, m in enumerate(notes):
        s = note(hz(m), d, **kw); p = int(SR * step * i); out[p:p + len(s)] += s
    return out


def save(name, s, vol=0.85, q=4):
    s = s / max(1e-6, np.abs(s).max()) * vol
    w = os.path.join(OUT, name + '.wav')
    with wave.open(w, 'wb') as f:
        f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR)
        f.writeframes((s * 32767).astype('<i2').tobytes())
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', w, '-c:a', 'libvorbis', '-q:a', str(q), w[:-3] + 'ogg'], check=True)
    os.remove(w)


def music():
    """Marche légère : 16 mesures à 112 à la noire, qui boucle sans coupure."""
    beat = 60 / 112
    n = int(SR * beat * 64)
    out = np.zeros(n)
    def add(s, b, v):
        p = int(SR * beat * b); idx = (p + np.arange(len(s))) % n
        np.add.at(out, idx, s * v)
    chords = [(50, 0), (55, 0), (57, 0), (50, 0), (47, 1), (55, 0), (52, 1), (57, 0)] * 2
    tune = [[74, None, 78, 76], [79, 78, 76, None], [73, 76, 81, None], [78, None, 74, None],
            [71, 74, 78, 74], [79, None, 83, 81], [76, 79, 78, 76], [73, None, 69, None],
            [81, 78, 74, 78], [83, None, 79, None], [81, 79, 76, 73], [74, 78, 81, None],
            [78, None, 71, 74], [76, 74, 71, 67], [76, None, 79, 76], [73, 76, 69, None]]
    kick = sweep(120, 45, 0.18) * env(0.18, 0.002, 5)
    snare = noise(0.12, 2) * env(0.12, 0.002, 7)
    for bar, (root, minor) in enumerate(chords):
        third = 3 if minor else 4
        for b in range(4):
            at = bar * 4 + b
            add(note(hz(root - 12 + (7 if b == 2 else 0)), 0.45, 4, 0.5), at, 0.5)
            for iv in (0, third, 7):
                add(note(hz(root + 12 + iv), 0.18, 6, 0.2), at + 0.5, 0.13)
            add(kick if b % 2 == 0 else snare, at, 0.5 if b % 2 == 0 else 0.12)
            m = tune[bar][b]
            if m: add(note(hz(m), 0.55, 4, 0.25), at, 0.34)
    return out


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    save('swing', noise(0.18, 6) * np.sin(np.pi * t(0.18) / 0.18) ** 2, 0.5)
    save('hit', sweep(210, 70, 0.16) * env(0.16) + 0.5 * noise(0.16, 3) * env(0.16, 0.001, 14))
    save('arrow', sweep(900, 350, 0.14) * env(0.14) * 0.4 + noise(0.14, 3) * env(0.14, 0.002, 9), 0.5)
    save('fire', noise(0.4, 18) * env(0.4, 0.03, 4) + 0.4 * sweep(160, 320, 0.4) * env(0.4, 0.03, 4), 0.7)
    save('blast', noise(0.55, 30) * env(0.55, 0.002, 6) + sweep(110, 35, 0.55) * env(0.55, 0.002, 5))
    save('heal', seq([76, 81, 85], 0.06, 0.3), 0.5)
    save('ko', sweep(520, 110, 0.45) * env(0.45, 0.005, 3), 0.7)
    save('wood', sweep(240, 120, 0.12) * env(0.12, 0.001, 8) + 0.5 * noise(0.12, 8) * env(0.12, 0.001, 10))
    save('mine', note(1480, 0.2, 9, 0.6) + 0.4 * noise(0.2, 2) * env(0.2, 0.001, 25), 0.5)
    save('dash', noise(0.26, 10) * np.sin(np.pi * t(0.26) / 0.26) ** 2, 0.6)
    save('grab', seq([69, 74, 78], 0.07, 0.25), 0.7)
    save('capture', seq([69, 74, 78, 81, 86], 0.1, 0.5), 0.8)
    save('class', seq([74, 81], 0.08, 0.3), 0.6)
    save('alarm', seq([81, 76, 81, 76], 0.16, 0.18, k=2.0, bright=0.6), 0.7)
    save('win', seq([74, 74, 78, 81, 78, 81, 86], 0.14, 0.7), 0.8)
    save('lose', seq([74, 71, 67, 62], 0.24, 0.7), 0.7)
    save('music', music(), 0.7, 3)
