"""Génère les icônes des pièces d'équipement de donjon (armure, talisman, anneau) et leurs modèles d'objet.

Ces objets ne servent qu'à dessiner les pièces dans les écrans (équipement, résultat) : jamais donnés au joueur.
L'arme de classe reprend l'objet de la classe (marteau, bâton, clé).

  textures   neoforge/src/main/resources/assets/arcadia_dungeon/textures/item/gear_<pièce>.png  (32x32)
  modèles    neoforge/src/main/resources/assets/arcadia_dungeon/models/item/gear_<pièce>.json  (item/generated)

Formes en champs de distance, suréchantillonnées 4x4 (bords doux), lumière en haut à gauche, contour d'encre d'un
pixel pour rester lisible sur le verre fumé. Palette de la DA « Magie et mécanique » (celle des armes de classe).
Déterministe, sans dépendance : PNG écrit à la main (zlib + struct).
Usage : python tools/models/generate_gear_icons.py
"""
import json
import math
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon"
NAMESPACE = "arcadia_dungeon"
SIZE = 32
SS = 4

INK = (0x14, 0x1A, 0x26)
STEEL = (0x8C, 0x96, 0xA8)
STEEL_DARK = (0x4E, 0x58, 0x6C)
COPPER = (0xB8, 0x73, 0x33)
COPPER_LIGHT = (0xE3, 0xA2, 0x5E)
COPPER_DARK = (0x6E, 0x3C, 0x1C)
BRASS = (0xC9, 0xA2, 0x4A)
LEATHER = (0x3A, 0x28, 0x22)
WARM_GLOW = (0xFF, 0xD0, 0x8A)
ARCANE_GLOW = (0x8F, 0xC4, 0xFF)
PATINA = (0x5C, 0xC8, 0xA0)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def shade(c, f):
    return mix(c, (255, 255, 255), f) if f > 0 else mix(c, (0, 0, 0), -f)


# ---------------------------------------------------------------- formes (distance signée, négative dedans)

def circle(cx, cy, r):
    return lambda x, y: math.hypot(x - cx, y - cy) - r


def ring(cx, cy, r, w):
    return lambda x, y: abs(math.hypot(x - cx, y - cy) - r) - w


def ellipse_ring(cx, cy, rx, ry, w):
    def d(x, y):
        k = math.hypot((x - cx) / rx, (y - cy) / ry)
        return abs(k - 1) * min(rx, ry) - w
    return d


def box(x0, y0, x1, y1, radius=0.0):
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    hx, hy = (x1 - x0) / 2 - radius, (y1 - y0) / 2 - radius

    def d(x, y):
        qx, qy = abs(x - cx) - hx, abs(y - cy) - hy
        return math.hypot(max(qx, 0), max(qy, 0)) + min(max(qx, qy), 0) - radius
    return d


def polygon(points):
    def d(x, y):
        best = 1e9
        inside = False
        n = len(points)
        for i in range(n):
            ax, ay = points[i]
            bx, by = points[(i + 1) % n]
            ex, ey = bx - ax, by - ay
            t = max(0.0, min(1.0, ((x - ax) * ex + (y - ay) * ey) / (ex * ex + ey * ey)))
            best = min(best, math.hypot(x - ax - ex * t, y - ay - ey * t))
            if (ay > y) != (by > y) and x < ax + (y - ay) * ex / (ey or 1e-9):
                inside = not inside
        return -best if inside else best
    return d


def gear_wheel(cx, cy, r, teeth, depth):
    def d(x, y):
        a = math.atan2(y - cy, x - cx)
        tooth = 0.5 + 0.5 * math.cos(a * teeth)
        edge = r + depth * (1 if tooth > 0.45 else 0)
        return math.hypot(x - cx, y - cy) - edge
    return d


def union(*shapes):
    return lambda x, y: min(s(x, y) for s in shapes)


def cut(shape, hole):
    return lambda x, y: max(shape(x, y), -hole(x, y))


# ---------------------------------------------------------------- peinture

class Canvas:
    def __init__(self):
        self.color = [[(0.0, 0.0, 0.0)] * SIZE for _ in range(SIZE)]
        self.alpha = [[0.0] * SIZE for _ in range(SIZE)]

    def paint(self, shape, base, light=0.28, glow=False):
        """Peint une couche : couverture suréchantillonnée, lumière selon la normale de la forme."""
        for py in range(SIZE):
            for px in range(SIZE):
                hit = 0
                lit = 0.0
                for sy in range(SS):
                    for sx in range(SS):
                        x = px + (sx + 0.5) / SS
                        y = py + (sy + 0.5) / SS
                        v = shape(x, y)
                        if v < 0:
                            hit += 1
                            if not glow:
                                gx = shape(x + 0.25, y) - shape(x - 0.25, y)
                                gy = shape(x, y + 0.25) - shape(x, y - 0.25)
                                n = math.hypot(gx, gy) or 1
                                rim = max(0.0, 1 + v / 1.4)
                                lit += (-(gx + gy) / n / 1.41) * rim
                if not hit:
                    continue
                cover = hit / (SS * SS)
                if glow:
                    c = base
                else:
                    c = shade(base, light * lit / hit + (0.06 if py < SIZE / 2 else -0.06))
                old = self.color[py][px]
                a = self.alpha[py][px]
                self.color[py][px] = mix(old, c, cover if a > 0 else 1)
                self.alpha[py][px] = min(1.0, a + cover * (1 - a))

    def outline(self):
        """Contour d'encre d'un pixel autour de la silhouette."""
        mask = [[self.alpha[y][x] > 0.35 for x in range(SIZE)] for y in range(SIZE)]
        for y in range(SIZE):
            for x in range(SIZE):
                if mask[y][x]:
                    continue
                near = any(0 <= x + dx < SIZE and 0 <= y + dy < SIZE and mask[y + dy][x + dx]
                           for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                if near:
                    self.color[y][x] = INK
                    self.alpha[y][x] = max(self.alpha[y][x], 0.9)

    def png(self):
        rows = []
        for y in range(SIZE):
            row = b"\x00"
            for x in range(SIZE):
                c = self.color[y][x]
                a = self.alpha[y][x]
                row += bytes((round(c[0]), round(c[1]), round(c[2]), round(255 * a)))
            rows.append(row)

        def chunk(tag, data):
            body = tag + data
            return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

        header = struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0)
        return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
                + chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b""))


# ---------------------------------------------------------------- pièces

def coat():
    """Plastron de cuivre : épaulières, plaques rivetées, gorgerin de cuir, filet de lumière chaude."""
    c = Canvas()
    torso = polygon([(9, 7), (23, 7), (25, 13), (24, 27), (16, 30), (8, 27), (7, 13)])
    c.paint(torso, COPPER_DARK, 0.2)
    c.paint(polygon([(10, 9), (22, 9), (23, 14), (22.5, 25.5), (16, 28), (9.5, 25.5), (9, 14)]), COPPER, 0.35)
    c.paint(box(4, 8, 11, 15, 2.5), BRASS, 0.4)
    c.paint(box(21, 8, 28, 15, 2.5), BRASS, 0.4)
    c.paint(polygon([(12, 5), (20, 5), (18, 10), (14, 10)]), LEATHER, 0.2)
    c.paint(box(15.4, 11, 16.6, 26), COPPER_DARK, 0.1)
    c.paint(polygon([(11, 17), (21, 17), (20.5, 18.4), (11.5, 18.4)]), COPPER_DARK, 0.1)
    for x, y in ((12, 12), (20, 12), (12, 22), (20, 22), (7.5, 11.5), (24.5, 11.5)):
        c.paint(circle(x, y, 0.9), COPPER_LIGHT, 0.5)
    c.paint(polygon([(14.6, 20), (16, 18.8), (17.4, 20), (16, 24)]), WARM_GLOW, glow=True)
    c.outline()
    return c


def talisman():
    """Talisman à rouages : roue de laiton crantée, cœur de cristal arcane, anneau d'accroche."""
    c = Canvas()
    c.paint(ring(16, 5.5, 3, 1.1), STEEL, 0.45)
    wheel = cut(gear_wheel(16, 18, 9.5, 10, 2.2), circle(16, 18, 5.6))
    c.paint(wheel, BRASS, 0.45)
    c.paint(ring(16, 18, 7.4, 0.55), COPPER_DARK, 0.1)
    c.paint(circle(16, 18, 5.6), STEEL_DARK, 0.3)
    c.paint(polygon([(16, 13), (19.6, 18), (16, 23), (12.4, 18)]), mix(ARCANE_GLOW, INK, 0.35), 0.4)
    c.paint(polygon([(16, 14.6), (18.2, 18), (16, 21.4), (13.8, 18)]), ARCANE_GLOW, glow=True)
    c.paint(circle(15.2, 16.8, 0.8), (255, 255, 255), glow=True)
    c.outline()
    return c


def focus_ring():
    """Anneau de focalisation : jonc de cuivre vu de trois quarts, chaton de laiton, gemme de patine."""
    c = Canvas()
    c.paint(ellipse_ring(16, 19, 9.5, 7, 1.7), COPPER, 0.45)
    c.paint(ellipse_ring(16, 19, 9.5, 7, 0.5), COPPER_LIGHT, 0.2)
    c.paint(polygon([(11, 10), (21, 10), (19.5, 14), (12.5, 14)]), BRASS, 0.45)
    c.paint(polygon([(12, 4), (20, 4), (22, 8), (16, 12.5), (10, 8)]), mix(PATINA, INK, 0.4), 0.35)
    c.paint(polygon([(13, 5.2), (19, 5.2), (20.4, 8), (16, 11), (11.6, 8)]), PATINA, glow=True)
    c.paint(polygon([(13.4, 5.6), (16, 5.6), (14.6, 7.6)]), (230, 255, 245), glow=True)
    c.outline()
    return c


ICONS = {"gear_coat": coat, "gear_talisman": talisman, "gear_ring": focus_ring}


def main():
    for name, make in ICONS.items():
        canvas = make()
        tex = ASSETS / "textures/item" / f"{name}.png"
        tex.parent.mkdir(parents=True, exist_ok=True)
        tex.write_bytes(canvas.png())
        model = {"credit": "Arcadia Dungeon - tools/models/generate_gear_icons.py", "parent": "minecraft:item/generated",
                 "textures": {"layer0": f"{NAMESPACE}:item/{name}"}}
        path = ASSETS / "models/item" / f"{name}.json"
        path.write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")
        filled = sum(1 for row in canvas.alpha for a in row if a > 0.5)
        assert 200 < filled < SIZE * SIZE - 100, (name, filled)
        print(f"{name}: {filled} pixels pleins")


if __name__ == "__main__":
    main()
