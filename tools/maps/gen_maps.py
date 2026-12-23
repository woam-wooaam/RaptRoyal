#!/usr/bin/env python3
"""Génère les cartes de Rapt Royal (core/src/main/resources/maps/*.txt).

On dessine la moitié gauche (équipe rouge) ; la moitié droite est le miroir exact
(équipe bleue). Les fichiers produits restent éditables à la main.
Usage : python3 tools/maps/gen_maps.py
"""
import os

W, H = 64, 36
MIRROR = {'r': 'b', ']': '[', '@': '&', 'K': 'k', 'P': 'p',
          'G': 'g', 'A': 'a', 'M': 'm', 'S': 's', 'O': 'o'}


class Map:
    def __init__(self, name, desc):
        self.name, self.desc = name, desc
        self.t = [['.'] * W for _ in range(H)]
        self.h = [[0] * W for _ in range(H)]

    def tile(self, x, y, c, hgt=None):
        if 0 <= x < W // 2 and 0 <= y < H:
            self.t[y][x] = c
            if hgt is not None:
                self.h[y][x] = hgt

    def rect(self, x0, y0, x1, y1, c=None, hgt=None):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                if c is not None:
                    self.tile(x, y, c, hgt)
                elif hgt is not None and 0 <= x < W // 2:
                    self.h[y][x] = hgt

    def ellipse(self, cx, cy, rx, ry, c, hgt=None):
        for y in range(H):
            for x in range(W // 2):
                if ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1:
                    self.tile(x, y, c, hgt)

    def castle(self, hc):
        """Château rouge : murs x 2..15, y 9..26, porte à l'est (x 15, y 16..19)."""
        for y in range(9, 27):
            for x in range(2, 16):
                edge = x in (2, 15) or y in (9, 26)
                self.tile(x, y, '#' if edge else 'r', hc)
        for y in range(16, 20):
            self.tile(15, y, ']', hc)
        self.tile(10, 13, '#')
        self.tile(10, 22, '#')
        self.tile(4, 18, '@')
        self.tile(6, 18, 'K')
        for c, (x, y) in zip('GAMSO', [(6, 11), (9, 11), (12, 11), (6, 24), (9, 24)]):
            self.tile(x, y, c)
        for x, y in [(12, 14), (13, 16), (12, 18), (13, 20), (11, 22), (11, 15)]:
            self.tile(x, y, 'P')

    def finish(self):
        for y in range(H):
            for x in range(W // 2):
                c = self.t[y][x]
                self.t[y][W - 1 - x] = MIRROR.get(c, c)
                self.h[y][W - 1 - x] = self.h[y][x]
        for x in range(W):
            self.t[0][x] = self.t[H - 1][x] = '#'
        for y in range(H):
            self.t[y][0] = self.t[y][W - 1] = '#'

    def text(self):
        out = [f"name={self.name}", f"description={self.desc}", "---"]
        out += [''.join(r) for r in self.t]
        out.append("---")
        out += [''.join(str(v) for v in r) for r in self.h]
        return '\n'.join(out) + '\n'


def vallee():
    m = Map("Vallée de la Rivière", "Châteaux sur plateaux, rivière au centre, deux collines d'archers.")
    m.rect(1, 5, 18, 30, '.', 1)                 # plateau du château
    m.castle(1)
    for y in range(15, 21):
        m.tile(19, y, '/', 0)                    # rampe devant la porte
    for y in (6, 29):
        m.tile(19, y, '/', 0)                    # petites rampes latérales
    for y in range(1, 35):                       # rivière
        m.tile(31, y, '~', 0)
        m.tile(30, y, ',', 0)
    for b0, b1 in [(4, 6), (16, 19), (29, 31)]:
        for y in range(b0, b1 + 1):
            m.tile(30, y, '=', 0)
            m.tile(31, y, '=', 0)
    for top, slope_y in [((21, 1, 26, 3), 4), ((21, 32, 26, 34), 31)]:   # collines
        m.rect(*top, '.', 1)
        for x in range(22, 25):
            m.tile(x, slope_y, '/', 0)
    m.tile(25, 2, '*', 1)
    m.tile(25, 33, '*', 1)
    for x, y in [(23, 2), (22, 33)]:
        m.tile(x, y, 'T', 1)
    for x, y in [(20, 9), (22, 12), (24, 15), (24, 21), (22, 24), (20, 27), (27, 7), (27, 28), (26, 13), (26, 23)]:
        m.tile(x, y, 'T', 0)
    for x, y in [(28, 11), (28, 24)]:
        m.tile(x, y, '*', 0)
    for x, y in [(3, 6), (8, 7), (14, 29), (5, 29)]:
        m.tile(x, y, 'T', 1)
    m.finish()
    return m


def lac():
    m = Map("Le Grand Lac", "Un lac au centre traversé par une chaussée, des étangs près des châteaux.")
    m.castle(0)
    m.ellipse(32, 18, 11, 8.5, ',', 0)           # berges peu profondes
    m.ellipse(32, 18, 9.5, 7, '~', 0)            # eau profonde
    for x in range(21, 32):                      # chaussée centrale
        for y in (17, 18):
            m.tile(x, y, '=', 0)
    m.ellipse(20, 5, 3, 2, ',', 0)               # étangs
    m.ellipse(20, 5, 1.6, 1, '~', 0)
    m.ellipse(20, 30, 3, 2, ',', 0)
    m.ellipse(20, 30, 1.6, 1, '~', 0)
    m.rect(26, 1, 30, 5, '.', 1)                 # butte nord
    m.rect(26, 30, 30, 34, '.', 1)               # butte sud
    for x in range(27, 30):
        m.tile(x, 6, '/', 0)
        m.tile(x, 29, '/', 0)
    m.tile(27, 2, '*', 1)
    m.tile(27, 33, '*', 1)
    for x, y in [(17, 10), (18, 24), (24, 8), (24, 27), (17, 16), (17, 21), (29, 3), (29, 32)]:
        m.tile(x, y, 'T', m.h[y][x])
    m.tile(18, 13, '*', 0)
    m.tile(18, 22, '*', 0)
    m.finish()
    return m


def collines():
    m = Map("Les Collines", "Relief en escalier et colline centrale : la hauteur donne l'avantage aux tireurs.")
    m.castle(0)
    m.rect(27, 13, 31, 22, '.', 2)               # colline centrale (niveau 2)
    m.rect(25, 11, 31, 12, '.', 1)               # terrasses niveau 1 autour
    m.rect(25, 23, 31, 24, '.', 1)
    m.rect(25, 13, 26, 22, '.', 1)
    for y in range(16, 20):
        m.tile(26, y, '/', 1)                    # 1 -> 2 (ouest)
        m.tile(24, y, '/', 0)                    # 0 -> 1 (ouest)
    for x in range(28, 31):
        m.tile(x, 12, '/', 1)                    # 1 -> 2 (nord)
        m.tile(x, 23, '/', 1)                    # 1 -> 2 (sud)
        m.tile(x, 10, '/', 0)                    # 0 -> 1 (nord)
        m.tile(x, 25, '/', 0)                    # 0 -> 1 (sud)
    m.rect(18, 2, 24, 6, '.', 1)                 # collines nord et sud
    m.rect(18, 29, 24, 33, '.', 1)
    for x in range(19, 22):
        m.tile(x, 7, '/', 0)
        m.tile(x, 28, '/', 0)
    m.tile(23, 3, '*', 1)
    m.tile(23, 32, '*', 1)
    m.tile(28, 17, 'T', 2)
    m.ellipse(20, 17.5, 1.8, 2.2, ',', 0)        # mare
    for x, y in [(18, 9), (22, 26), (17, 4), (24, 31), (29, 7), (29, 28)]:
        m.tile(x, y, 'T', m.h[y][x])
    m.tile(27, 8, '*', 0)
    m.tile(27, 27, '*', 0)
    m.finish()
    return m


def forteresses():
    m = Map("Les Forteresses", "Châteaux perchés derrière des douves : longues rampes et pont-levis.")
    m.rect(1, 3, 19, 32, '.', 2)                 # haut plateau
    m.castle(2)
    for y in range(8, 28):                       # douves devant la façade
        m.tile(16, y, '~', 2)
        m.tile(17, y, '~', 2)
    for y in range(16, 20):                      # pont-levis
        m.tile(16, y, '=', 2)
        m.tile(17, y, '=', 2)
    m.rect(20, 3, 25, 32, '.', 1)                # terrasse
    for y in range(16, 20):
        m.tile(20, y, '/', 1)                    # plateau -> terrasse
    for y in (5, 6, 29, 30):
        m.tile(20, y, '/', 1)
    for y in list(range(6, 9)) + list(range(27, 30)) + list(range(16, 20)):
        m.tile(26, y, '/', 0)                    # terrasse -> plaine
    m.ellipse(31.5, 17.5, 2.5, 3.5, ',', 0)      # gué central
    for x, y in [(22, 10), (23, 24), (28, 4), (28, 31), (29, 12), (29, 23), (22, 4), (22, 31)]:
        m.tile(x, y, 'T', m.h[y][x])
    for x, y in [(24, 13), (24, 22), (30, 2), (30, 33)]:
        m.tile(x, y, '*', m.h[y][x])
    for x, y in [(3, 5), (9, 4), (5, 30), (12, 31)]:
        m.tile(x, y, 'T', 2)
    m.finish()
    return m


def citadelle():
    """Grand château à trois niveaux : on monte d'est en ouest, du hall d'entrée à la salle du trône."""
    m = Map("La Citadelle", "Deux grands châteaux à trois niveaux : neuf salles meublées, escaliers et salle du trône.")
    levels = [(17, 25, 0), (9, 16, 1), (1, 8, 2)]          # x0, x1, hauteur
    for x0, x1, h in levels:
        m.rect(x0, 4, x1, 31, 'r', h)
        for y in (4, 31):
            m.rect(x0, y, x1, y, '#', h)                    # remparts nord et sud
        for y in (12, 23):
            m.rect(x0, y, x1, y, 'i', h)                    # cloisons entre les salles
    m.rect(1, 4, 1, 31, '#', 2)
    m.rect(25, 4, 25, 31, '#', 0)
    m.rect(16, 5, 16, 30, 'i', 1)                           # garde-corps de l'étage
    m.rect(8, 5, 8, 30, 'i', 2)
    for x, y in [(20, 12), (21, 12), (12, 12), (13, 12), (4, 12), (5, 12),
                 (20, 23), (21, 23), (12, 23), (13, 23), (4, 23), (5, 23)]:
        m.tile(x, y, 'r')                                   # portes
    for y in (16, 17, 18, 19):
        m.tile(25, y, ']', 0)
        m.tile(16, y, '/', 0)                               # grand escalier
    for y in (8, 9, 26, 27):
        m.tile(16, y, '/', 0)                               # escaliers de service
        m.tile(8, y, '/', 1)
    for y in (15, 16, 19, 20):
        m.tile(8, y, '/', 1)                                # double escalier du trône
    for x in list(range(17, 25)) + list(range(9, 16)):
        for y in (17, 18):
            m.tile(x, y, 'q')                               # tapis d'honneur
    for x in range(3, 8):
        for y in range(16, 20):
            m.tile(x, y, 'q')
    m.tile(3, 18, '@')
    m.tile(5, 18, 'K')
    for c, (x, y) in zip('GAMSO', [(19, 8), (22, 8), (11, 8), (11, 27), (19, 27)]):
        m.tile(x, y, c)
    for x, y in [(10, 14), (14, 14), (10, 21), (14, 21), (12, 16), (12, 19)]:
        m.tile(x, y, 'P')
    furniture = {
        'e': [(18, 5), (20, 5), (22, 5), (24, 5)],                               # armurerie
        'v': [(24, 11), (17, 11), (17, 30), (18, 30), (24, 24), (15, 24), (24, 25)],
        'f': [(22, 30), (12, 30), (4, 5)],                                       # forge, infirmerie, chambre
        'l': [(9, 5), (10, 5), (12, 5), (13, 5), (14, 5), (15, 5), (14, 8), (14, 9)],   # bibliothèque
        't': [(11, 14), (12, 14), (13, 14), (11, 21), (12, 21), (13, 21), (22, 27), (23, 27), (6, 7)],
        'd': [(9, 30), (10, 30), (14, 30), (15, 30), (2, 5), (6, 5)],            # lits
        'c': [(2, 30), (3, 30), (4, 30), (5, 30), (6, 30), (2, 28), (6, 28), (2, 10), (4, 27)],   # trésor
        'n': [(2, 14), (7, 14), (2, 21), (7, 21), (18, 14), (23, 14), (18, 21), (23, 21), (9, 13), (15, 13), (9, 22), (15, 22)],
    }
    for c, spots in furniture.items():
        for x, y in spots:
            m.tile(x, y, c)
    m.ellipse(31.5, 17.5, 2.6, 3.6, ',', 0)                 # bassin central
    for x0, x1, y0, y1, ys in [(28, 31, 1, 5, 6), (28, 31, 30, 34, 29)]:
        m.rect(x0, y0, x1, y1, '.', 1)                      # deux buttes
        for x in (29, 30):
            m.tile(x, ys, '/', 0)
    for x, y in [(27, 9), (30, 10), (27, 26), (30, 25), (28, 13), (28, 22), (4, 2), (9, 2), (15, 2), (21, 2),
                 (6, 33), (12, 33), (18, 33), (23, 33)]:
        m.tile(x, y, 'T')
    for x, y in [(31, 3), (31, 32), (27, 5), (27, 30)]:
        m.tile(x, y, '*')
    m.finish()
    return m


if __name__ == '__main__':
    out = os.path.join(os.path.dirname(__file__), '..', '..', 'core', 'src', 'main', 'resources', 'maps')
    os.makedirs(out, exist_ok=True)
    for fid, fn in [('vallee', vallee), ('lac', lac), ('collines', collines), ('forteresses', forteresses), ('citadelle', citadelle)]:
        with open(os.path.join(out, fid + '.txt'), 'w', encoding='utf-8') as f:
            f.write(fn().text())
        print('écrit', fid)
