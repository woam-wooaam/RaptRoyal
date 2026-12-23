#!/usr/bin/env python3
"""Peint les textures cartoon du terrain de Rapt Royal (créations originales, raccordables).
Usage : python3 tools/textures/gen_textures.py   (numpy et opencv requis)"""
import os
import cv2
import numpy as np

S = 512
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'assets', 'textures')
rng = np.random.default_rng(11)


def rgb(h): return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], np.float32)
def mix(a, b, t): return a + (b - a) * t


def noise(freq, octaves=3):
    """Bruit doux raccordable, entre 0 et 1."""
    out, amp, tot = np.zeros((S, S), np.float32), 1.0, 0
    for _ in range(octaves):
        g = rng.random((freq, freq)).astype(np.float32)
        g = np.pad(g, 3, mode='wrap')
        k = S // freq
        big = cv2.resize(g, None, fx=k, fy=k, interpolation=cv2.INTER_CUBIC)
        out += amp * big[3*k:3*k+S, 3*k:3*k+S]; tot += amp
        amp *= 0.5; freq *= 2
    out /= tot
    return np.clip((out - out.min()) / (out.max() - out.min()), 0, 1)


def base(lo, hi, n): return mix(rgb(lo)[None, None], rgb(hi)[None, None], n[..., None]).astype(np.uint8).copy()


def wrap(draw, x, y, r):
    """Répète le motif de l'autre côté quand il touche un bord : la texture se raccorde."""
    for ox in ([0, S] if x < r else [0, -S] if x > S - r else [0]):
        for oy in ([0, S] if y < r else [0, -S] if y > S - r else [0]):
            draw(x + ox, y + oy)


def col(h, j=0): return tuple(float(v) for v in np.clip(rgb(h) + rng.uniform(-j, j), 0, 255))
def poly(img, pts, c): cv2.fillPoly(img, [np.round(np.array(pts) * 16).astype(np.int32)], c, cv2.LINE_AA, 4)


def pebble(img, x, y, r, c, light, dark):
    n = 8; a = np.arange(n) * 2 * np.pi / n + rng.uniform(0, 1); d = r * rng.uniform(0.8, 1.1, n)
    def draw(px, py):
        shape = np.stack([px + np.cos(a) * d * 1.2, py + np.sin(a) * d * 0.9], 1)
        poly(img, shape + [1.5, r * 0.3 + 1], dark); poly(img, shape, c)
        poly(img, (shape - [px, py]) * 0.55 + [px - r * 0.18, py - r * 0.22], light)
    wrap(draw, x, y, r * 2)


def grass():
    img = base(0x68AE45, 0x83C957, noise(4))
    for i in range(1500):      # brins peints, du plus sombre au plus clair
        f = i / 1500; x, y = rng.uniform(0, S, 2); l = rng.uniform(9, 19); b = rng.uniform(-5, 5); w = rng.uniform(1.6, 3)
        c = col(int([0x569B3B, 0x74BC4B, 0x92D662][min(2, int(f * 3))]), 5)
        wrap(lambda px, py: poly(img, [[px - w, py], [px + b, py - l], [px + w, py]], c), x, y, 24)
    for _ in range(26):        # trèfles
        x, y = rng.uniform(0, S, 2); r = rng.uniform(3.5, 5.5); c = col(0x4F9A42, 6)
        def draw(px, py):
            for k in range(3):
                a = k * 2.094 + x
                cv2.circle(img, (int(px + np.cos(a) * r), int(py + np.sin(a) * r)), int(r), c, -1, cv2.LINE_AA)
        wrap(draw, x, y, 16)
    for _ in range(16):        # pâquerettes minuscules
        x, y = rng.uniform(0, S, 2)
        def draw(px, py):
            for k in range(5):
                a = k * 1.2566 + y
                cv2.circle(img, (int(px + np.cos(a) * 3.6), int(py + np.sin(a) * 3.6)), 2, (250, 250, 238), -1, cv2.LINE_AA)
            cv2.circle(img, (int(px), int(py)), 2, (250, 205, 70), -1, cv2.LINE_AA)
        wrap(draw, x, y, 10)
    return img


def path():
    img = base(0xB88F5C, 0xD6B27C, noise(4))
    for _ in range(420):
        x, y = rng.uniform(0, S, 2); c = col(0xA87F50 if rng.random() < 0.5 else 0xE2C491, 8); r = int(rng.uniform(1, 4))
        wrap(lambda px, py: cv2.circle(img, (int(px), int(py)), r, c, -1, cv2.LINE_AA), x, y, 6)
    for _ in range(46):
        x, y = rng.uniform(0, S, 2)
        pebble(img, x, y, rng.uniform(5, 13), col(0xC2AE92, 10), col(0xE6D8BF, 5), col(0x94714A))
    return img


def cliff():
    n = noise(4); yy = np.arange(S)[:, None] / S
    band = np.sin(2 * np.pi * (yy * 5 + 0.35 * n)) * 0.5 + 0.5
    img = base(0x7C5A3C, 0xAE8257, np.clip(band * 0.7 + 0.3 * n, 0, 1).astype(np.float32))
    for _ in range(60):
        x, y = rng.uniform(0, S, 2)
        pebble(img, x, y, rng.uniform(8, 24), col(0xA58E76, 10), col(0xCDB79B, 5), col(0x553C29))
    for _ in range(26):        # racines
        x, y = rng.uniform(0, S, 2); a = np.cumsum(rng.uniform(-7, 7, 7)); l = rng.uniform(6, 11)
        wrap(lambda px, py: cv2.polylines(img, [np.stack([px + a, py + np.arange(7) * l], 1).astype(np.int32)], False, (92, 62, 40), 2, cv2.LINE_AA), x, y, 90)
    return img


def rounded(img, x0, y0, x1, y1, r, c):
    x0, y0, x1, y1 = map(int, (x0, y0, x1, y1))
    cv2.rectangle(img, (x0 + r, y0), (x1 - r, y1), c, -1); cv2.rectangle(img, (x0, y0 + r), (x1, y1 - r), c, -1)
    for px, py in ((x0 + r, y0 + r), (x1 - r, y0 + r), (x0 + r, y1 - r), (x1 - r, y1 - r)): cv2.circle(img, (px, py), r, c, -1, cv2.LINE_AA)


def slabs(rows, cols, stagger, joint, lo, hi, light, dark, moss):
    big = np.zeros((S, S * 2, 3), np.uint8); big[:] = rgb(joint)
    bh, bw = S / rows, S / cols
    for r in range(rows):
        off = bw / 2 * (r % 2) * stagger
        tones = rng.random(cols)
        for k in range(-1, 2 * cols + 1):
            x0, y0 = k * bw + off + 4, r * bh + 4; x1, y1 = x0 + bw - 9, y0 + bh - 9
            c = tuple(float(v) for v in mix(rgb(lo), rgb(hi), tones[k % cols]))
            rounded(big, x0, y0 + 3, x1, y1 + 3, 9, col(dark)); rounded(big, x0, y0, x1, y1, 9, col(light)); rounded(big, x0 + 2, y0 + 4, x1 - 1, y1, 8, c)
    img = np.concatenate([big[:, S:S + S // 2], big[:, S // 2:S]], 1).copy()
    img = np.clip(img * (0.93 + 0.12 * noise(8)[..., None]), 0, 255).astype(np.uint8)
    for _ in range(34):        # éclats et fissures
        x, y = rng.uniform(30, S - 30, 2); a = rng.uniform(0, 6.28); p = [[x, y]]
        for _ in range(4):
            a += rng.uniform(-0.8, 0.8); p.append([p[-1][0] + np.cos(a) * 7, p[-1][1] + np.sin(a) * 7])
        cv2.polylines(img, [np.array(p, np.int32)], False, col(dark), 1, cv2.LINE_AA)
    if moss:
        for _ in range(26):
            x = rng.uniform(0, S); y = rng.integers(0, rows) * bh + rng.uniform(-3, 5); c = col(0x7FA457, 10); r = int(rng.uniform(4, 9))
            for k in range(3): wrap(lambda px, py: cv2.circle(img, (int(px + k * 6), int(py)), max(2, r - k * 2), c, -1, cv2.LINE_AA), x, y % S, 30)
    return img


def planks():
    img = np.zeros((S, S, 3), np.uint8); n = 8; w = S // n
    xx, yy = np.meshgrid(np.arange(S), np.arange(S)); d = noise(4)
    for i in range(n):
        x0 = i * w; t = rng.random(); c = mix(rgb(0xA8713F), rgb(0xC99257), t); p = rng.uniform(0, 6.28)
        u = (xx[:, x0:x0 + w] - x0) / w
        grain = np.sin(2 * np.pi * (u * 4 + 0.7 * np.sin(2 * np.pi * yy[:, x0:x0 + w] / S + p) + 1.2 * d[:, x0:x0 + w]))
        img[:, x0:x0 + w] = np.clip(c * (1 + 0.07 * grain[..., None]), 0, 255)
        cv2.rectangle(img, (x0, 0), (x0 + 3, S), (92, 56, 30), -1); cv2.rectangle(img, (x0 + 4, 0), (x0 + 6, S), (222, 172, 112), -1)
        for y in (40, S - 40):
            for k in (0.3, 0.72):
                cv2.circle(img, (int(x0 + w * k), y), 5, (78, 62, 54), -1, cv2.LINE_AA); cv2.circle(img, (int(x0 + w * k) - 1, y - 2), 2, (188, 178, 168), -1, cv2.LINE_AA)
        ky = int(rng.uniform(110, S - 110)); cx = x0 + w // 2 + 3
        for q, h in ((13, 0x8A5A30), (9, 0xA8713F), (5, 0x6E4524)): cv2.ellipse(img, (cx, ky), (q, int(q * 1.6)), 0, 0, 360, col(h), -1, cv2.LINE_AA)
    return img


def sand():
    n = noise(4); yy, xx = np.mgrid[0:S, 0:S] / S
    rip = np.sin(2 * np.pi * (yy * 9 + 0.8 * n + 0.15 * np.sin(2 * np.pi * xx * 2))) * 0.5 + 0.5
    img = base(0xC9AE78, 0xEBD6A2, np.clip(0.55 * rip + 0.45 * n, 0, 1).astype(np.float32))
    for _ in range(50):
        x, y = rng.uniform(0, S, 2); pebble(img, x, y, rng.uniform(4, 13), col(0xA9A596, 14), col(0xDAD6C6, 5), col(0x9C8558))
    return img


def water():
    """R : réseau de reflets (cellules), V : bruit doux, B : second réseau décalé."""
    s = 256; ys, xs = np.mgrid[0:s, 0:s].astype(np.float32); ch = []
    for count in (22, 34):
        pts = rng.uniform(0, s, (count, 2)); ds = []
        for px, py in pts:
            dx = np.abs(xs - px); dy = np.abs(ys - py)
            ds.append(np.hypot(np.minimum(dx, s - dx), np.minimum(dy, s - dy)))
        d = np.sort(np.stack(ds), 0)[:2]
        ch.append(np.clip(1 - (d[1] - d[0]) / 11, 0, 1) ** 1.6)
    g = cv2.resize(noise(8), (s, s), interpolation=cv2.INTER_AREA)
    return (np.stack([ch[0], g, ch[1]], 2) * 255).astype(np.uint8)


def carpet():
    """Tapis clair (teinté par équipe) : losanges tissés et liserés."""
    yy, xx = np.mgrid[0:S, 0:S]; c = S // 4
    d = np.abs((xx % c) - c / 2) + np.abs((yy % c) - c / 2)
    img = np.full((S, S), 205, np.float32)
    img[d < c * 0.40] = 235; img[(d > c * 0.40) & (d < c * 0.46)] = 150; img[d < c * 0.16] = 165; img[d < c * 0.08] = 250
    img += 9 * np.sin(xx * np.pi / 2) * np.sin(yy * np.pi / 4) + 14 * (noise(8) - 0.5)
    return np.repeat(np.clip(cv2.GaussianBlur(img, (3, 3), 0), 0, 255)[..., None], 3, 2).astype(np.uint8)


def fringe():
    """Bordure d'herbe retombante (transparente en bas), raccordable en largeur."""
    h = 128; img = np.zeros((h, S, 4), np.uint8)
    for layer, (c, lo, hi, n) in enumerate(((0x4E9236, 62, 116, 44), (0x66B045, 48, 96, 46), (0x80C957, 30, 70, 48))):
        cc = tuple(int(v) for v in rgb(c)) + (255,)
        cv2.rectangle(img, (0, 0), (S, 26 - layer * 7), cc, -1)
        for i in range(n):
            x = (i + rng.uniform(-0.3, 0.3)) * S / n; l = rng.uniform(lo, hi); w = S / n * 0.85; b = rng.uniform(-9, 9)
            wrap(lambda px, py: cv2.fillPoly(img, [np.array([[px - w, 0], [px - w * 0.55, l * 0.6], [px + b, l], [px + w * 0.55, l * 0.55], [px + w, 0]], np.int32)], cc, cv2.LINE_AA), x, S / 2, 40)
    empty = img[..., 3] == 0; img[empty, :3] = rgb(0x4E9236)
    return img


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    tex = {'grass': grass(), 'path': path(), 'cliff': cliff(), 'planks': planks(), 'sand': sand(),
           'stone': slabs(4, 3, 1, 0x6B6678, 0xA5A0B2, 0xC3BECD, 0xDCD8E4, 0x55506A, True),
           'floor': slabs(4, 4, 0, 0x9A948E, 0xDAD5CF, 0xF2EEE8, 0xFFFDF8, 0x89837E, False)}
    for k, v in tex.items(): cv2.imwrite(f'{OUT}/{k}.jpg', v[..., ::-1], [cv2.IMWRITE_JPEG_QUALITY, 88])
    cv2.imwrite(f'{OUT}/water.png', water()[..., ::-1])
    f = fringe(); cv2.imwrite(f'{OUT}/fringe.png', f[..., [2, 1, 0, 3]])
    cv2.imwrite(f'{OUT}/carpet.jpg', carpet(), [cv2.IMWRITE_JPEG_QUALITY, 88])
    row = [cv2.resize(np.tile(v, (2, 2, 1)), (320, 320), interpolation=cv2.INTER_AREA) for v in tex.values()]
    a = f[..., 3:] / 255; fr = (f[..., :3] * a + 255 * (1 - a)).astype(np.uint8)
    last = np.full((320, 320, 3), 255, np.uint8); last[:80] = cv2.resize(fr, (320, 80)); last[90:320, :230] = cv2.resize(water(), (230, 230))
    row.append(last)
    cv2.imwrite('/tmp/planche.png', np.vstack([np.hstack(row[:4]), np.hstack(row[4:])])[..., ::-1])
