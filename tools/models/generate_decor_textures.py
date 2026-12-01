"""Génère la planche de textures des décors en volume des Cimes (marqueur `decor`, docs/CIMES.md).

Une seule image 256 x 256 (un seul lot de rendu côté client) :
  y   0 à  96  huit bannières de 32 x 96 (variant 0 à 7) : tissu tissé, bordure brodée de bronze, héraldique neutre
               (montagne stylisée, épée, chevrons, montagne et épée), bas effiloché en queue d'aronde (alpha découpé)
  y 128 à 160  matières de 32 x 32 : bronze, cuivre oxydé, fer sombre, cristal ambré, cœur d'ambre, corde
  y 160 à 192  dessus des bannières (ourlet, traverse) : tissu uni de chaque teinte, 32 x 32

  sortie neoforge/src/main/resources/assets/arcadia_dungeon/textures/entity/decor/decor.png
  lu par client/decor/DecorMesh (constantes de cases)

Usage : python tools/models/generate_decor_textures.py
"""
import math
import random

import generate_enemy_models as enemy

OUT = enemy.ASSETS / "textures/entity/decor/decor.png"
SIZE = 256

# Teintes du tissu (variant 0 à 7) : rouge sombre, ocre, bleu ardoise, vert de cuivre, cuir, basalte, bordeaux, nuit.
CLOTH = [(0x7A, 0x1E, 0x1A), (0xA8, 0x72, 0x2A), (0x3C, 0x50, 0x68), (0x2E, 0x5E, 0x52),
         (0x6A, 0x46, 0x2C), (0x44, 0x46, 0x4C), (0x5C, 0x18, 0x2A), (0x1E, 0x28, 0x40)]
# Broderie : bronze clair ou ambre selon la teinte.
THREAD = [(0xE0, 0xA8, 0x50), (0x3A, 0x26, 0x14), (0xE8, 0xB4, 0x60), (0xE0, 0xA8, 0x50),
          (0xF0, 0xC0, 0x70), (0xF0, 0xA8, 0x40), (0xE8, 0xB0, 0x58), (0xF0, 0xB8, 0x58)]
TRIM = (0xB0, 0x7A, 0x38)


def clamp(v):
    return max(0, min(255, int(v)))


def shade(c, k):
    return tuple(clamp(x * k) for x in c)


def mix(a, b, t):
    return tuple(clamp(a[i] + (b[i] - a[i]) * t) for i in range(3))


def weave(x, y, rnd):
    """Grain du tissu : trame et chaîne, un peu de bruit."""
    w = 0.92 + 0.08 * ((x + (y // 2)) % 2) - 0.05 * ((y + (x // 3)) % 3 == 0)
    return w * (0.94 + 0.12 * rnd.random())


def mountain(u, v):
    """Montagne stylisée à trois pics (u, v en 0..1 dans le blason)."""
    peaks = [(0.5, 0.18, 0.42), (0.22, 0.42, 0.3), (0.8, 0.38, 0.3)]
    base = 0.78
    if v > base:
        return 0
    for cx, top, half in peaks:
        if v >= top and abs(u - cx) <= half * (v - top) / (base - top):
            snow = v < top + 0.12 and abs(u - cx) <= half * (v - top) / (base - top) * 0.9
            return 2 if snow else 1
    return 0


def sword(u, v):
    """Épée pointe en bas : lame, garde, poignée, pommeau."""
    if 0.08 <= v <= 0.12 and abs(u - 0.5) < 0.06:
        return 2  # pommeau
    if 0.12 < v <= 0.3 and abs(u - 0.5) < 0.03:
        return 1  # poignée
    if 0.3 < v <= 0.35 and abs(u - 0.5) < 0.24:
        return 2  # garde
    if 0.35 < v <= 0.86:
        half = 0.06 * min(1, (0.88 - v) / 0.1)
        if abs(u - 0.5) < half:
            return 2 if abs(u - 0.5) < 0.012 else 1
    return 0


def chevrons(u, v):
    for k in range(3):
        top = 0.18 + k * 0.24
        d = v - top - abs(u - 0.5) * 0.7
        if 0 <= d <= 0.09:
            return 1
    return 0


def emblem(kind, u, v):
    if kind == 0:
        return mountain(u, v)
    if kind == 1:
        return sword(u, v)
    if kind == 2:
        return chevrons(u, v)
    m = mountain(u, v * 1.1 - 0.02)
    s = sword(u, (v - 0.1) * 1.3) if v > 0.1 else 0
    return 2 if s else m


def banner(px, variant):
    rnd = random.Random(1000 + variant)
    cloth = CLOTH[variant]
    thread = THREAD[variant]
    x0 = variant * 32
    for y in range(96):
        for x in range(32):
            # queue d'aronde et effilochage du bas
            notch = 84 + abs(x - 15.5) * 0.55
            fray = y > 80 and (y > notch + (rnd.random() * 3 if x % 2 else 0))
            if y >= 95 or fray and (x % 2 == 0 or y > notch + 2):
                px[y][x0 + x] = (0, 0, 0, 0)
                continue
            c = shade(cloth, weave(x, y, rnd))
            # ombre douce vers le bas, lumière en haut (plis)
            c = shade(c, 1.08 - 0.22 * (y / 96))
            border = x < 2 or x > 29 or y < 3
            inner = x in (3, 28) and 4 <= y <= 80 or y == 4 and 3 <= x <= 28
            if border:
                c = shade(TRIM, 0.85 + 0.25 * ((x + y) % 3 == 0))
            elif inner:
                c = mix(c, thread, 0.75)
            else:
                u = (x - 4) / 24
                v = (y - 10) / 66
                if 0 <= u <= 1 and 0 <= v <= 1:
                    e = emblem(variant % 4, u, v)
                    if e == 1:
                        c = shade(thread, 0.8 * weave(x, y, rnd))
                    elif e == 2:
                        c = shade(mix(thread, (255, 240, 210), 0.35), weave(x, y, rnd))
                # frise de losanges sous le blason
                if 77 <= y <= 80 and (x + y) % 4 == 0:
                    c = mix(c, thread, 0.6)
            px[y][x0 + x] = c + (255,)


def material(px, cx, cy, fn):
    rnd = random.Random(cx * 7 + cy)
    for y in range(32):
        for x in range(32):
            px[cy + y][cx + x] = fn(x, y, rnd) + (255,)


def bronze(x, y, rnd):
    base = (0x8A, 0x5A, 0x2A)
    k = 0.85 + 0.3 * rnd.random() + 0.15 * math.sin(x * 0.7 + y * 0.2)
    c = shade(base, k)
    if (x * 3 + y * 5) % 23 == 0:
        c = mix(c, (0x4E, 0x8C, 0x74), 0.6)  # vert-de-gris
    if x in (0, 31) or y in (0, 31):
        c = shade(c, 0.7)
    return c


def copper(x, y, rnd):
    base = mix((0x9C, 0x5E, 0x3A), (0x4C, 0x8E, 0x7A), 0.5 + 0.5 * math.sin(x * 0.35 + y * 0.5 + rnd.random()))
    return shade(base, 0.8 + 0.3 * rnd.random())


def iron(x, y, rnd):
    v = 0x34 + rnd.randint(0, 22)
    return (v, v + 2, v + 6)


def crystal(x, y, rnd):
    # facettes : bandes diagonales, cœur plus clair
    f = (x + y * 2) % 11 / 11
    d = math.hypot(x - 16, y - 16) / 22
    c = mix((0xFF, 0xD2, 0x7A), (0xC0, 0x62, 0x14), min(1, d + 0.25 * f))
    if (x - y) % 9 == 0:
        c = mix(c, (0xFF, 0xF4, 0xD0), 0.5)
    return c


def core(x, y, rnd):
    d = math.hypot(x - 16, y - 16) / 22
    return mix((0xFF, 0xF6, 0xD8), (0xFF, 0xA8, 0x3A), min(1, d))


def rope(x, y, rnd):
    t = (x + y) % 6 / 6
    return shade((0x8A, 0x6E, 0x48), 0.75 + 0.35 * t)


def main():
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for v in range(8):
        banner(px, v)
    for i, fn in enumerate([bronze, copper, iron, crystal, core, rope]):
        material(px, i * 32, 128, fn)
    for v in range(8):
        cloth = CLOTH[v]
        material(px, v * 32, 160, lambda x, y, rnd, c=cloth: shade(c, weave(x, y, rnd)))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    rows = [[p if len(p) == 4 else p + (255,) for p in row] for row in px]
    OUT.write_bytes(enemy.png(rows, SIZE))
    print("écrit", OUT)


if __name__ == "__main__":
    main()
