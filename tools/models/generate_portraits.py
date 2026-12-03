"""Génère les portraits des dialogues (bustes en pixel art, 64 x 64) : maître des donjons, maître des classes, marchand,
Gardien des rouages, champion et capitaine des Cimes.

  textures neoforge/src/main/resources/assets/arcadia_dungeon/textures/gui/portrait/<id>.png

Une planche par personnage : 4 lignes d'expressions (neutre, content, sérieux, colère) et 3 colonnes (repos, yeux
fermés pour le clignement, bouche ouverte pour la parole), 192 x 256. L'écran de dialogue (client.dialogue.Portraits)
choisit la case et ajoute le mouvement (respiration, léger balancement).

Méthode : formes évaluées au centre des pixels, ombrage en bandes (lumière en haut à gauche, distance au bord), rampes
de cinq tons à teinte décalée (ombres froides, lumières chaudes), contour intérieur foncé de chaque pièce et contour
d'encre autour de la silhouette ; yeux, sourcils et bouches posés à la main en petits motifs. Couleurs reprises des
modèles du lieu central (tools/models/generate_npc_models.py) et du boss (generate_enemy_models.py). DA « Magie et
mécanique ». Déterministe, sans dépendance : PNG écrit à la main (zlib + struct).
Usage : python tools/models/generate_portraits.py [--preview fichier.png]
"""
import colorsys
import math
import struct
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon/textures/gui/portrait"
S = 64
EXPRESSIONS = ("neutral", "happy", "serious", "angry")
FRAMES = ("idle", "blink", "talk")

INK = (0x12, 0x0E, 0x1A)
WHITE = (0xF0, 0xEC, 0xE4)
BRASS = (0xC9, 0xA2, 0x4A)
COPPER = (0xB8, 0x73, 0x33)
COPPER_DARK = (0x7A, 0x42, 0x20)
STEEL_DARK = (0x3E, 0x46, 0x58)
LEATHER = (0x5A, 0x3C, 0x2A)
GOLD_GLOW = (0xF2, 0xB5, 0x44)
BLUE_GLOW = (0x6F, 0xA8, 0xFF)
GREEN_GLOW = (0x5C, 0xF2, 0xB0)
METAL = (0xB8, 0x8C, 0x40)


# ---------------------------------------------------------------- couleurs

def clamp01(v):
    return max(0.0, min(1.0, v))


def mix(a, b, t):
    t = clamp01(t)
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def ramp(base, spread=1.0):
    """Cinq tons, du contour à la lumière : ombres plus froides et saturées, lumières plus chaudes."""
    r, g, b = (c / 255 for c in base)
    h, l, s = colorsys.rgb_to_hls(r, g, b)
    tones = []
    for k, dl, dh, ds in ((0, -0.30, 0.045, 0.10), (1, -0.15, 0.025, 0.06), (2, 0, 0, 0),
                          (3, 0.11, -0.02, -0.04), (4, 0.22, -0.035, -0.10)):
        nh = (h + dh * spread) % 1.0
        nl = clamp01(l + dl * spread)
        ns = clamp01(s + ds)
        rr, gg, bb = colorsys.hls_to_rgb(nh, nl, ns)
        tones.append((round(rr * 255), round(gg * 255), round(bb * 255)))
    return tones


# ---------------------------------------------------------------- toile

class Canvas:
    def __init__(self):
        self.px = [[None] * S for _ in range(S)]

    def get(self, x, y):
        return self.px[y][x] if 0 <= x < S and 0 <= y < S else None

    def set(self, x, y, c):
        if 0 <= x < S and 0 <= y < S:
            self.px[y][x] = c[:3]

    def blend(self, x, y, c, a):
        if 0 <= x < S and 0 <= y < S and self.px[y][x] is not None:
            self.px[y][x] = mix(self.px[y][x], c, a)

    def paint(self, inside, tones, light=(-0.55, -0.83), soft=0.10, outline=True, flat=False, bias=0.0):
        """Remplit les pixels dont le centre est dedans, ombrés en bandes ; contour intérieur au ton le plus sombre."""
        cells = {(x, y) for y in range(S) for x in range(S) if inside(x + 0.5, y + 0.5)}
        if not cells:
            return cells
        xs = [c[0] for c in cells]
        ys = [c[1] for c in cells]
        cx, cy = (min(xs) + max(xs) + 1) / 2, (min(ys) + max(ys) + 1) / 2
        rx, ry = max(1.0, (max(xs) - min(xs) + 1) / 2), max(1.0, (max(ys) - min(ys) + 1) / 2)
        depth = edge_depth(cells, 4)
        for (x, y) in cells:
            d = depth[(x, y)]
            if outline and d == 1:
                self.set(x, y, tones[0])
                continue
            if flat:
                self.set(x, y, tones[2])
                continue
            nx, ny = (x + 0.5 - cx) / rx, (y + 0.5 - cy) / ry
            level = 0.52 + bias + 0.36 * (nx * light[0] + ny * light[1]) + soft * (min(d, 4) - 2) / 2
            idx = max(1, min(len(tones) - 1, round(level * (len(tones) - 1))))
            self.set(x, y, tones[idx])
        return cells

    def stamp(self, x0, y0, rows, palette, mirror=False):
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch == "." or ch == " ":
                    continue
                x = x0 + (len(row) - 1 - i if mirror else i)
                c = palette[ch]
                if len(c) == 4:
                    self.blend(x, y0 + j, c[:3], c[3])
                else:
                    self.set(x, y0 + j, c)

    def ink_outline(self):
        add = []
        for y in range(S):
            for x in range(S):
                if self.px[y][x] is None and any(self.get(x + dx, y + dy) is not None
                                                 for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    add.append((x, y))
        for x, y in add:
            self.px[y][x] = INK


def edge_depth(cells, limit):
    """Distance (4-voisins) au bord de la forme, bornée ; le bas de la toile ne compte pas comme un bord."""
    depth = {}
    frontier = []
    for (x, y) in cells:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, ny = x + dx, y + dy
            if (nx, ny) not in cells and 0 <= nx < S and 0 <= ny < S:
                depth[(x, y)] = 1
                frontier.append((x, y))
                break
    level = 1
    while frontier and level < limit:
        level += 1
        nxt = []
        for (x, y) in frontier:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                n = (x + dx, y + dy)
                if n in cells and n not in depth:
                    depth[n] = level
                    nxt.append(n)
        frontier = nxt
    for c in cells:
        depth.setdefault(c, limit)
    return depth


# ---------------------------------------------------------------- formes

def ellipse(cx, cy, rx, ry):
    return lambda x, y: ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1


def superellipse(cx, cy, rx, ry, p):
    return lambda x, y: abs((x - cx) / rx) ** p + abs((y - cy) / ry) ** p <= 1


def rect(x0, y0, x1, y1):
    return lambda x, y: x0 <= x < x1 and y0 <= y < y1


def poly(points):
    def inside(x, y):
        hit = False
        n = len(points)
        for i in range(n):
            ax, ay = points[i]
            bx, by = points[(i + 1) % n]
            if (ay > y) != (by > y) and x < (bx - ax) * (y - ay) / (by - ay) + ax:
                hit = not hit
        return hit
    return inside


def union(*shapes):
    return lambda x, y: any(s(x, y) for s in shapes)


def minus(a, b):
    return lambda x, y: a(x, y) and not b(x, y)


def face_shape(cx, cy, rx, ry, jaw):
    """Visage : haut arrondi, mâchoire plus ou moins carrée ({@code jaw} 2 = ovale, 3 = carré)."""
    top = ellipse(cx, cy, rx, ry)
    low = superellipse(cx, cy, rx, ry, jaw)
    return lambda x, y: top(x, y) if y < cy else low(x, y) and ellipse(cx, cy + 1, rx, ry)(x, y)


# ---------------------------------------------------------------- traits du visage (motifs)

# Yeux de 5 x 4 : k cil/contour, w blanc, i iris, p pupille, h reflet, l paupière, s ombre de peau.
EYES = {
    "neutral": ["kkkk.", "kwhpk", "swiis", ".sss."],
    "happy":   [".kkk.", "kwhpk", "llllk", "....."],
    "serious": [".....", "kkkkk", "kwhpk", ".sss."],
    "angry":   ["k....", "kkkk.", "kwhpk", ".sss."],
    "blink":   [".....", ".....", "kkkkk", ".lll."],
}
# Sourcils de 6 x 3 (côté gauche de l'image, miroir pour l'autre) : b poil, d poil sombre.
BROWS = {
    "neutral": ["......", ".bbbb.", "d....d"],
    "happy":   [".bbbb.", "b....b", "......"],
    "serious": ["......", "bbbbbb", "dddddd"],
    "angry":   ["bb....", "ddbb..", "..ddbb"],
}
# Bouches de 9 x 4 : m lèvre sombre, o creux, t dent, r langue, l lèvre claire.
MOUTHS = {
    ("neutral", False): [".........", "..mmmmm..", "...lll...", "........."],
    ("neutral", True):  ["..mmmmm..", ".moooooom", "..mrrrm..", "...lll..."],
    ("happy", False):   ["m.......m", ".mmmmmmm.", "..lllll..", "........."],
    ("happy", True):    ["mmmmmmmmm", "mtttttttm", ".mrrrrrm.", "..mmmmm.."],
    ("serious", False): [".........", ".mmmmmmm.", "..lllll..", "........."],
    ("serious", True):  [".mmmmmmm.", ".mooooom.", "..lllll..", "........."],
    ("angry", False):   ["..mmmmm..", ".m.....m.", "m.......m", "........."],
    ("angry", True):    ["mmmmmmmmm", "mtttttttm", "moooooood", "mtttttttm"],
}


def eye_palette(skin, iris):
    t = ramp(skin)
    it = ramp(iris)
    return {"k": INK, "w": WHITE, "i": it[2], "p": it[0], "h": (0xFF, 0xFF, 0xFF), "l": t[1], "s": t[1]}


def mouth_palette(skin):
    t = ramp(skin)
    return {"m": mix(t[0], INK, 0.35), "o": (0x2A, 0x10, 0x14), "t": (0xEE, 0xE8, 0xDC), "r": (0x9C, 0x3A, 0x40),
            "l": t[3], "d": (0x2A, 0x10, 0x14)}


def human_face(c, skin, iris, hair, expr, frame, cx=32, eye_y=26, mouth_y=35, brows=True, mouth=True,
               brow_color=None):
    eyes = EYES["blink" if frame == "blink" else expr]
    pal = eye_palette(skin, iris)
    c.stamp(cx - 9, eye_y - 1, eyes, pal)
    c.stamp(cx + 5, eye_y - 1, eyes, pal, mirror=True)
    if brows:
        bt = ramp(brow_color or hair)
        bp = {"b": bt[3], "d": bt[1]}
        c.stamp(cx - 10, eye_y - 5, BROWS[expr], bp)
        c.stamp(cx + 5, eye_y - 5, BROWS[expr], bp, mirror=True)
    # nez : arête claire, narine sombre
    st = ramp(skin)
    c.set(cx, eye_y + 2, st[3])
    c.set(cx, eye_y + 3, st[3])
    c.set(cx - 1, eye_y + 5, st[1])
    c.set(cx + 1, eye_y + 5, st[0])
    c.set(cx, eye_y + 5, st[2])
    if mouth:
        c.stamp(cx - 4, mouth_y, MOUTHS[(expr, frame == "talk")], mouth_palette(skin))


# ---------------------------------------------------------------- personnages

def dungeon_master(expr, frame):
    """Vieux sage : capuche bleue à liseré d'or, cercle de laiton, sourcils broussailleux, barbe blanche, monocle
    lumineux, mante de cuivre sombre rivetée, étole violette brodée de runes (comme le modèle npc_shapes.dungeon_master)."""
    c = Canvas()
    skin = (0xC8, 0x94, 0x74)
    blue = (0x2A, 0x40, 0x7A)
    violet = (0x46, 0x2C, 0x70)
    beard = (0xD6, 0xD2, 0xC8)
    c.paint(union(ellipse(32, 25, 18, 19), rect(14, 25, 50, 50)), ramp(blue))  # capuche
    c.paint(ellipse(32, 25, 13.5, 16), ramp(mix(blue, INK, 0.55)), outline=False, flat=True)  # creux de la capuche
    c.paint(ellipse(32, 68, 31, 22), ramp(blue))  # robe
    c.paint(poly([(6, 64), (12, 50), (32, 46), (52, 50), (58, 64)]), ramp(COPPER_DARK, 1.2))  # mante
    for x in (10, 16, 48, 54):
        c.set(x, 57 if x in (10, 54) else 53, ramp(BRASS)[4])
    for x0 in (20, 40):  # étole violette, runes claires
        c.paint(rect(x0, 47, x0 + 4, 64), ramp(violet))
        for y in range(51, 64, 4):
            c.set(x0 + 2, y, (0xB4, 0x7C, 0xFF))
    c.paint(rect(28, 36, 37, 47), ramp(skin), bias=-0.15)  # cou
    c.paint(face_shape(32, 27, 10.5, 12.5, 2.2), ramp(skin))
    c.paint(union(rect(20, 18, 23, 38), rect(41, 18, 44, 38)), ramp(beard), bias=0.05)  # mèches
    human_face(c, skin, (0x7F, 0xB8, 0xFF), beard, expr, frame, mouth=False)
    bt = ramp(beard)
    for x in (21, 22, 41, 42):  # sourcils broussailleux qui débordent
        c.set(x, 21 + (expr == "angry" and x in (22, 41)), bt[3])
    st = ramp(skin)
    for x in (24, 25, 39, 40):  # rides
        c.set(x, 30, st[1])
    # barbe et moustache
    c.paint(poly([(21, 31), (25, 34), (32, 36), (39, 34), (43, 31), (44, 40), (38, 50), (32, 56), (26, 50), (20, 40)]),
            ramp(beard), bias=0.04)
    bt = ramp(beard)
    for y in range(38, 54, 4):
        for x in range(23, 42, 3):
            for dy in (0, 1, 2):
                if c.get(x, y + dy + (x % 2)) in (bt[2], bt[3], bt[4]):
                    c.set(x, y + dy + (x % 2), bt[1] if dy else bt[2])
    c.paint(poly([(24, 33), (29, 31), (32, 32), (35, 31), (40, 33), (41, 36), (36, 34), (32, 35), (28, 34), (23, 36)]),
            ramp(beard), bias=0.12)
    talk = frame == "talk"
    gap = {"neutral": 1, "happy": 1, "serious": 1, "angry": 2}[expr] + (1 if talk else 0)
    for y in range(36, 36 + gap):
        for x in range(30, 35):
            c.set(x, y, (0x3A, 0x22, 0x22) if y > 36 or not talk else (0x2A, 0x14, 0x16))
    if expr == "happy":
        c.set(29, 36, bt[0])
        c.set(35, 36, bt[0])
    # liseré d'or de la capuche, cercle de laiton riveté
    gold = ramp((0xE8, 0xC0, 0x5C))
    for x in range(15, 50):
        y = round(25 - math.sqrt(max(0.0, 1 - ((x + 0.5 - 32) / 17.5) ** 2)) * 18.5)
        if 6 <= y < 30:
            c.set(x, y, gold[3] if x < 32 else gold[2])
            c.set(x, y + 1, gold[1])
    c.paint(lambda x, y: 16 <= y - 0.012 * (x - 32) ** 2 < 18.2 and 20 <= x < 44, ramp(BRASS), soft=0)
    for x in (24, 32, 40):
        c.set(x, 17, ramp(BRASS)[4])
    # monocle (œil gauche de l'image)
    ring = lambda x, y: 2.6 <= math.hypot(x - 25.5, y - 26.5) <= 3.7
    for y in range(20, 33):
        for x in range(19, 32):
            if ring(x + 0.5, y + 0.5):
                c.set(x, y, ramp(BRASS)[3] if y < 26 else ramp(BRASS)[1])
            elif math.hypot(x + 0.5 - 25.5, y + 0.5 - 26.5) < 2.6:
                c.blend(x, y, BLUE_GLOW, 0.28)
    for i, (x, y) in enumerate([(22, 30), (21, 31), (21, 32), (20, 33), (20, 34), (20, 35)]):
        c.set(x, y, ramp(BRASS)[2 if i % 2 else 3])
    # amulette
    c.stamp(30, 56, ["..k..", ".kgk.", "kgGgk", ".kgk.", "..k.."], {"k": INK, "g": GOLD_GLOW, "G": (0xFF, 0xF0, 0xC0)})
    return c


def class_master(expr, frame):
    """Maître d'armes : chignon cerclé d'or, bandeau sarcelle, cicatrice, armure d'acier, plastron et épaulières de
    laiton, col sarcelle, quatre gemmes de classe (comme le modèle npc_shapes.class_master)."""
    c = Canvas()
    skin = (0xBE, 0x88, 0x68)
    hair = (0x33, 0x29, 0x26)
    teal = (0x1F, 0x6A, 0x6A)
    c.paint(ellipse(32, 64, 29, 19), ramp(STEEL_DARK))  # armure
    c.paint(poly([(23, 49), (41, 49), (39, 64), (25, 64)]), ramp(BRASS, 0.8))  # plastron
    for x, y in ((25, 51), (39, 51), (26, 62), (38, 62)):
        c.set(x, y, ramp(BRASS)[4])
    for x, y, g in ((28, 54, GOLD_GLOW), (34, 54, BLUE_GLOW), (28, 58, GREEN_GLOW), (34, 58, (0xFF, 0x7A, 0x6B))):
        c.stamp(x, y, [".k.", "kgk", ".k."], {"k": INK, "g": g})
    for px in (11, 53):  # épaulières en lames
        c.paint(ellipse(px, 53, 9.5, 7.5), ramp(BRASS, 0.8))
        c.paint(ellipse(px, 50, 6.5, 3), ramp((0xD8, 0x96, 0x5A)))
        c.paint(ellipse(px, 57, 9.5, 5.5), ramp(COPPER))
        c.set(px - 4, 50, ramp(METAL, 0.7)[4])
        c.set(px + 4, 50, ramp(METAL, 0.7)[4])
    c.paint(rect(27, 35, 38, 46), ramp(skin), bias=-0.15)  # cou
    c.paint(poly([(20, 43), (32, 48), (44, 43), (46, 48), (32, 53), (18, 48)]), ramp(teal))  # col
    c.paint(ellipse(32, 8, 3.5, 3.5), ramp(hair))  # chignon
    c.paint(rect(28, 10, 36, 12), ramp((0xE8, 0xC0, 0x5C)), soft=0)
    c.paint(ellipse(32, 21, 12.5, 11), ramp(hair))  # cheveux derrière
    c.paint(ellipse(20.5, 28, 2.2, 3.2), ramp(skin))  # oreilles
    c.paint(ellipse(43.5, 28, 2.2, 3.2), ramp(skin))
    c.paint(face_shape(32, 27, 10.5, 12.5, 3.0), ramp(skin))
    st = ramp(skin)
    for y in range(33, 40):  # barbe naissante
        for x in range(23, 42):
            if (x * 3 + y) % 4 == 0 and c.get(x, y) in (st[2], st[3]) and not (28 <= x <= 36 and 34 <= y <= 37):
                c.set(x, y, mix(st[1], ramp(hair)[1], 0.35))
    c.paint(lambda x, y: ellipse(32, 19, 12, 7.5)(x, y) and y < 22 - 0.9 * math.cos((x - 32) / 3.0), ramp(hair))
    c.paint(union(rect(21, 20, 23, 30), rect(41, 20, 43, 30)), ramp(hair))  # favoris
    c.paint(lambda x, y: 18.5 <= y - 0.01 * (x - 32) ** 2 < 20.5 and 21 <= x < 43, ramp(teal), soft=0)
    c.paint(poly([(42, 19), (47, 23), (46, 30), (44, 24)]), ramp(teal))  # pan du bandeau
    human_face(c, skin, (0x3E, 0xA8, 0x96), hair, expr, frame)
    for i in range(5):  # cicatrice
        c.set(38 + i // 2, 29 + i, st[4])
    return c


def merchant(expr, frame):
    """Marchand jovial : chapeau de cuir à bande de laiton, lunettes de cristal et plume rouge, barbe sombre et
    moustache, joues rouges, gilet de cuir sur chemise bordeaux, hotte au rouleau sarcelle (npc_shapes.merchant)."""
    c = Canvas()
    skin = (0xC6, 0x8A, 0x66)
    hair = (0x3A, 0x2A, 0x24)
    wine = (0x74, 0x2A, 0x38)
    c.paint(ellipse(32, 52, 30, 6), ramp((0x1F, 0x5C, 0x5E)))  # rouleau de la hotte, derrière les épaules
    c.paint(ellipse(32, 67, 31, 22), ramp(wine))
    c.paint(poly([(8, 56), (18, 48), (27, 52), (27, 64), (6, 64)]), ramp(LEATHER))  # gilet
    c.paint(poly([(56, 56), (46, 48), (37, 52), (37, 64), (58, 64)]), ramp(LEATHER))
    c.paint(poly([(12, 50), (17, 47), (44, 64), (37, 64)]), ramp(LEATHER))  # bretelle
    c.paint(poly([(52, 50), (47, 47), (20, 64), (27, 64)]), ramp(LEATHER))
    c.stamp(29, 55, ["kkkkk", "kbBbk", "kb.bk", "kbbbk", "kkkkk"], {"k": INK, "b": BRASS, "B": ramp(BRASS)[4]})
    c.paint(rect(27, 36, 38, 47), ramp(skin), bias=-0.15)
    c.paint(poly([(22, 44), (32, 48), (42, 44), (43, 47), (32, 52), (21, 47)]), ramp(wine))  # col de chemise
    c.paint(face_shape(32, 28, 11.5, 12, 2.0), ramp(skin))
    c.paint(ellipse(20.5, 29, 2.2, 3.2), ramp(skin))  # oreilles
    c.paint(ellipse(43.5, 29, 2.2, 3.2), ramp(skin))
    c.stamp(43, 32, [".k.", "kgk", ".k."], {"k": INK, "g": GOLD_GLOW})  # boucle d'oreille
    # barbe pleine autour de la mâchoire
    c.paint(lambda x, y: ellipse(32, 31, 12.5, 13.5)(x, y) and y > 31 and not ellipse(32, 33, 7.5, 6)(x, y),
            ramp(hair), bias=0.04)
    st = ramp(skin)
    for x, y in ((24, 31), (25, 31), (24, 32), (39, 31), (40, 31), (40, 32)):  # joues rouges
        c.blend(x, y, (0xE0, 0x60, 0x58), 0.45)
    human_face(c, skin, (0xA0, 0x64, 0x30), hair, expr, frame, eye_y=27, mouth_y=36)
    c.paint(ellipse(32, 31.5, 2.3, 2.2), ramp(skin), bias=0.08)  # gros nez
    # moustache retroussée
    c.paint(poly([(24, 35), (28, 33), (32, 34), (36, 33), (40, 35), (38, 36), (32, 35.5), (26, 36)]), ramp(hair),
            bias=0.1)
    # chapeau : ombre du bord, calotte, bande, bord
    for y in range(17, 21):
        for x in range(20, 45):
            if c.get(x, y) in (st[2], st[3], st[4]):
                c.set(x, y, st[1] if y < 19 else st[2])
    c.paint(superellipse(32, 9, 11, 9, 2.6), ramp(LEATHER))
    c.paint(rect(21, 11, 43, 14), ramp(BRASS), soft=0)
    c.stamp(30, 10, ["kkkkk", "kB.Bk", "kkkkk"], {"k": INK, "B": ramp(BRASS)[4]})
    c.paint(ellipse(32, 16, 28, 4.6), ramp(LEATHER), light=(-0.3, -0.95))
    glass = (0x8C, 0xD8, 0xE8)
    for gx in (25, 35):  # lunettes de cristal sur la bande
        c.paint(ellipse(gx + 0.5, 11.5, 3.4, 3.4), ramp(BRASS))
        c.paint(ellipse(gx + 0.5, 11.5, 2.2, 2.2), ramp(glass), outline=False)
        c.set(gx - 1, 10, (0xF0, 0xFC, 0xFF))
    c.paint(poly([(42, 12), (47, -2), (50, 0), (45, 13)]), ramp((0x9A, 0x2A, 0x2A)))  # plume
    return c


def regent(expr, frame):
    """Gardien des rouages : heaume de laiton couronné, visière lumineuse, grille de bouche, épaulières rivetées."""
    c = Canvas()
    glow = (0xFF, 0x6A, 0x3A) if expr == "angry" else GOLD_GLOW
    hot = (0xFF, 0xF0, 0xC8)
    c.paint(ellipse(32, 64, 26, 16), ramp(STEEL_DARK))
    for px in (10, 54):  # épaulières en lames superposées
        c.paint(ellipse(px, 60, 12, 6), ramp(COPPER, 0.8))
        c.paint(ellipse(px, 55, 12, 5.5), ramp(METAL, 0.7))
        c.paint(ellipse(px, 51, 10, 4.5), ramp(METAL, 0.7), bias=0.08)
        for dx in (-6, 0, 6):
            c.set(px + dx, 49 if dx else 48, ramp(METAL, 0.7)[4])
            c.set(px + dx, 58, ramp(BRASS)[4])
    c.paint(rect(26, 38, 39, 50), ramp((0x2A, 0x34, 0x4E)))  # cou à câbles
    for x in (28, 31, 34, 37):
        for y in range(39, 49):
            c.set(x, y, ramp((0x2A, 0x34, 0x4E))[3] if y % 3 else ramp(COPPER)[3])
    c.paint(poly([(24, 64), (26, 50), (38, 50), (40, 64)]), ramp(COPPER))
    for i, x in enumerate((18, 25, 32, 39, 46)):  # couronne
        h = 9 if i == 2 else 6 if i in (1, 3) else 4
        c.paint(poly([(x - 3, 13), (x, 13 - h), (x + 3, 13)]), ramp(GOLD_GLOW, 0.8))
    c.paint(superellipse(32, 26, 13.5, 14.5, 2.8), ramp(METAL, 0.7))  # heaume
    c.paint(superellipse(32, 29, 10, 9.5, 3.2), ramp(mix(BRASS, COPPER_DARK, 0.55)), soft=0.05)  # masque
    c.paint(rect(18, 12, 46, 15), ramp(COPPER), soft=0)  # bandeau
    c.stamp(30, 11, [".kk.", "kGGk", "kggk", ".kk."], {"k": INK, "g": glow, "G": hot})
    for x in (21, 26, 38, 43):
        c.set(x, 13, ramp(BRASS)[4])
    # rouages des tempes
    for gx in (18, 46):
        for y in range(23, 34):
            for x in range(gx - 5, gx + 6):
                d = math.hypot(x + 0.5 - gx - 0.5, y + 0.5 - 28.5)
                tooth = math.cos(math.atan2(y + 0.5 - 28.5, x - gx) * 8) > 0.3
                if d < 2:
                    c.set(x, y, INK)
                elif d < 3.6 or (d < 4.8 and tooth):
                    c.set(x, y, ramp(COPPER)[3] if y < 28 else ramp(COPPER)[1])
    # visière
    dark = (0x1A, 0x12, 0x10)
    lit = frame != "blink"
    for x in range(23, 42):
        for y in (25, 26):
            c.set(x, y, dark)
    if lit:
        for x in range(23, 42):
            c.set(x, 26 if expr != "serious" else 25, mix(dark, glow, 0.45))
        pat = {"neutral": ["GgggG", "ggggg"], "happy": [".ggg.", "g...g"], "serious": ["GGGGG", "....."],
               "angry": ["GG...", "ggGG."]}[expr]
        pal = {"g": glow, "G": hot}
        c.stamp(24, 25, pat, pal)
        c.stamp(35, 25, pat, pal, mirror=True)
        for x in range(22, 43):  # lueur sur le masque
            c.blend(x, 24, glow, 0.25)
            c.blend(x, 27, glow, 0.2)
    else:
        c.set(26, 26, mix(dark, glow, 0.3))
        c.set(37, 26, mix(dark, glow, 0.3))
    # grille de bouche
    talk = frame == "talk"
    top = 31 if expr != "angry" else 30
    for x in range(26, 39):
        for y in range(top, 37):
            if x % 2 == 0:
                c.set(x, y, ramp(BRASS)[3] if y == top else ramp(BRASS)[2])
            else:
                c.set(x, y, mix(dark, glow, 0.75 if talk else 0.18 if expr == "angry" else 0.0))
    if expr == "angry":
        for x in range(22, 28):
            c.set(x, 22 + (x - 22) // 3, INK)
        for x in range(37, 43):
            c.set(x, 22 + (42 - x) // 3, INK)
    return c


STONE = (0x4A, 0x4E, 0x5C)
STONE_DARK = (0x2C, 0x2E, 0x3A)
STONE_PALE = (0x8A, 0x86, 0x80)
OCHRE = (0xB8, 0x86, 0x2E)
AMBER = (0xFF, 0xB0, 0x4A)
CRIMSON = (0x7A, 0x1E, 0x24)


def peaks_knight(expr, frame, champion):
    """Chevaliers de pierre des Cimes (couleurs de generate_peaks_models.py) : heaume de roche cerclé d'ocre, fente
    du regard et filons d'ambre. Champion : couronne de monolithes, épaulières massives, cœur d'ambre au plastron.
    Capitaine : cimier rouge, hampe de bannière derrière l'épaule."""
    c = Canvas()
    glow = (0xFF, 0x7A, 0x2E) if expr == "angry" else AMBER
    hot = (0xFF, 0xEC, 0xC0)
    dark = (0x14, 0x10, 0x12)
    # Champion : roche plus sombre, comme son modèle (charbon veiné d'ambre), pas la pierre grise du capitaine.
    stone = ramp(mix(STONE, STONE_DARK, 0.55) if champion else STONE, 0.8)
    if not champion:
        # hampe et bannière derrière l'épaule
        c.paint(rect(49, 2, 52, 50), ramp(OCHRE, 0.7))
        c.paint(poly([(52, 5), (62, 5), (62, 26), (57, 22), (52, 26)]), ramp(OCHRE))
        c.paint(poly([(55, 9), (59, 9), (59, 17), (57, 15), (55, 17)]), ramp(CRIMSON))
        c.stamp(49, 0, ["kHk", "kGk"], {"k": INK, "G": glow, "H": hot})
    c.paint(ellipse(32, 66, 27, 17), ramp(STONE_DARK))  # buste
    c.paint(poly([(23, 64), (25, 50), (39, 50), (41, 64)]), ramp(CRIMSON if not champion else STONE, 0.8))
    shoulder = 14 if champion else 11
    for px in (9, 55):  # épaulières : blocs de roche cerclés d'ocre
        c.paint(superellipse(px, 55, shoulder, 8, 3.4), stone)
        c.paint(rect(px - shoulder + 1, 58, px + shoulder - 1, 60), ramp(OCHRE), soft=0)
        if champion:
            c.paint(poly([(px - 4, 48), (px - 1, 39), (px + 3, 48)]), ramp(STONE_PALE, 0.7))
            c.paint(poly([(px + 2, 48), (px + 5, 43), (px + 7, 48)]), ramp(STONE_PALE, 0.7))
    c.paint(rect(26, 40, 39, 51), ramp(STONE_DARK))  # gorgerin
    c.paint(rect(24, 47, 41, 50), ramp(OCHRE), soft=0)
    if champion:
        # cœur d'ambre du plastron
        beat = hot if frame == "talk" else glow
        c.stamp(29, 55, ["..kkk..", ".kgGgk.", "kgGHGgk", ".kgGgk.", "..kkk.."],
                {"k": INK, "g": glow, "G": beat, "H": hot})
        for x, y in ((27, 58), (26, 59), (38, 58), (39, 59), (32, 61), (32, 62)):
            c.set(x, y, mix(dark, glow, 0.7))
        for i, x in enumerate((19, 25, 32, 39, 45)):  # couronne de monolithes
            h = 12 if i == 2 else 9 if i in (1, 3) else 6
            lean = (i - 2) * 1.2
            c.paint(poly([(x - 2.5, 14), (x - 1.5 + lean, 14 - h), (x + 1.5 + lean, 14 - h + 1), (x + 2.5, 14)]),
                    ramp(STONE if i % 2 == 0 else STONE_DARK, 0.8))
            c.set(round(x + lean * 0.5), 14 - h // 2, mix(STONE, glow, 0.8))
            c.set(round(x + lean), 15 - h, mix(STONE_PALE, glow, 0.5))
    else:
        c.paint(poly([(29, 13), (30, 3), (35, 2), (37, 13)]), ramp(CRIMSON))  # cimier
        c.paint(rect(30, 10, 36, 13), ramp(OCHRE), soft=0)
    c.paint(superellipse(32, 27, 13.5, 14.5, 3.4), stone)  # heaume
    c.paint(rect(18, 13, 46, 16), ramp(OCHRE), soft=0)  # cercle d'ocre
    if champion:
        # pas de nasal plein (le modèle n'en a pas) : arête de roche et filon d'ambre au front
        c.paint(rect(31, 16, 33, 24), ramp(STONE, 0.6), soft=0)
        for y in range(17, 23):
            c.set(32, y, mix(STONE_DARK, glow, 0.6))
    else:
        c.paint(rect(30, 16, 34, 40), ramp(OCHRE, 0.8), soft=0)  # nasal
    for x, y in ((21, 19), (43, 20), (22, 34), (42, 33), (25, 38), (39, 38)):  # éclats de roche
        c.set(x, y, stone[4])
        c.set(x + 1, y + 1, stone[1])
    # fente du regard
    lit = frame != "blink"
    for x in range(22, 43):
        for y in (25, 26, 27):
            if champion or not 30 <= x < 34:
                c.set(x, y, dark)
    if lit:
        pat = {"neutral": [".ggg.", "gGHGg", ".ggg."], "happy": [".gGg.", "gG.Gg", "....."],
               "serious": [".....", "GHHHG", "....."], "angry": ["GG...", "gHHG.", "..ggG"]}[expr]
        pal = {"g": glow, "G": mix(glow, hot, 0.5), "H": hot}
        c.stamp(24, 25, pat, pal)
        c.stamp(35, 25, pat, pal, mirror=True)
        for x in range(22, 43):
            c.blend(x, 24, glow, 0.22)
            c.blend(x, 28, glow, 0.18)
    else:
        c.set(26, 26, mix(dark, glow, 0.3))
        c.set(37, 26, mix(dark, glow, 0.3))
    # filons d'ambre dans la roche du heaume
    vein = 0.85 if expr == "angry" else 0.55
    for x, y in ((20, 22), (21, 23), (21, 24), (44, 30), (43, 31), (43, 32), (42, 33), (24, 17), (25, 18)):
        c.set(x, y, mix(STONE_DARK, glow, vein))
    # bouche : fentes de souffle sous le nasal, qui s'éclairent à la parole
    talk = frame == "talk"
    top = 32 if expr != "angry" else 31
    for x in list(range(24, 30, 2)) + list(range(35, 41, 2)):
        for y in range(top, 37 if talk else 36):
            c.set(x, y, mix(dark, glow, 0.8 if talk else 0.25 if expr == "angry" else 0.05))
    if expr == "angry":
        for x in range(22, 28):
            c.set(x, 21 + (x - 22) // 3, INK)
        for x in range(37, 43):
            c.set(x, 21 + (42 - x) // 3, INK)
    return c


def champion(expr, frame):
    return peaks_knight(expr, frame, True)


def captain(expr, frame):
    return peaks_knight(expr, frame, False)


CHARACTERS = {
    "dungeon_master": dungeon_master,
    "class_master": class_master,
    "merchant": merchant,
    "regent": regent,
    "champion": champion,
    "captain": captain,
}


# ---------------------------------------------------------------- planches

def sheet(painter):
    w, h = S * len(FRAMES), S * len(EXPRESSIONS)
    rows = [[(0, 0, 0, 0)] * w for _ in range(h)]
    for j, expr in enumerate(EXPRESSIONS):
        for i, frame in enumerate(FRAMES):
            c = painter(expr, frame)
            c.ink_outline()
            for y in range(S):
                for x in range(S):
                    p = c.px[y][x]
                    if p is not None:
                        rows[j * S + y][i * S + x] = (p[0], p[1], p[2], 255)
    return rows


def write_png(path, rows):
    h, w = len(rows), len(rows[0])
    raw = b"".join(b"\x00" + bytes(v for px in row for v in px) for row in rows)

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(png)


def main():
    sheets = {}
    for name, painter in CHARACTERS.items():
        sheets[name] = sheet(painter)
        write_png(OUT / f"{name}.png", sheets[name])
        print("portrait", name)
    if "--preview" in sys.argv:
        # Planche d'aperçu agrandie 4x sur fond d'encre (hors du dépôt).
        target = Path(sys.argv[sys.argv.index("--preview") + 1])
        k = 4
        names = list(sheets)
        sw = S * len(FRAMES)
        rows = [[(0x1A, 0x20, 0x2C, 255)] * (sw * len(names) * k) for _ in range(S * len(EXPRESSIONS) * k)]
        for n, name in enumerate(names):
            src = sheets[name]
            for y in range(len(src) * k):
                for x in range(sw * k):
                    p = src[y // k][x // k]
                    if p[3]:
                        rows[y][n * sw * k + x] = p
        write_png(target, rows)


if __name__ == "__main__":
    main()
