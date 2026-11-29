"""Génère l'atlas des effets visuels (PNG 1024x1024, grille 4x4 de cases de 256), de façon déterministe.

Cases (blanc + alpha, la couleur vient des sommets ; indice = ligne * 4 + colonne) :
   0 halo doux         1 anneau fin          2 étoile à 8 branches     3 cercle runique (Mage)
   4 cercle sacré      5 engrenage hexagonal 6 traînée (axe u)         7 reflet anamorphique
   8 éclat de cristal  9 quatre runes (2x2) 10 tuile hexagonale       11 fissures au sol
  12 fumée douce      13 onde de choc épaisse 14 point lumineux       15 rayons

Les cases analytiques sont échantillonnées 2x2 ; les traits (runes, fissures) sont tamponnés segment par
segment dans leur boîte englobante. Sans dépendance : PNG écrit à la main (zlib + struct).
Usage : python tools/fx/generate_fx_atlas.py
"""
import math
import random
import struct
import zlib
from pathlib import Path

CELL = 256
GRID = 4
SIZE = CELL * GRID
OUT = (Path(__file__).resolve().parents[2]
       / "neoforge/src/main/resources/assets/arcadia_dungeon/textures/fx/atlas.png")
TAU = 2 * math.pi


def clamp(v):
    return 0.0 if v < 0 else (1.0 if v > 1 else v)


def smooth(e0, e1, x):
    t = clamp((x - e0) / (e1 - e0))
    return t * t * (3 - 2 * t)


def band(r, center, width):
    """Trait gaussien autour de r = center."""
    d = (r - center) / width
    return math.exp(-d * d)


def edge_fade(r):
    return 1 - smooth(0.9, 1.0, r)


# ---------------------------------------------------------------- cases analytiques f(u, v, r, a)

def halo(u, v, r, a):
    return clamp(math.exp(-r * r * 4.2) * 1.05) * edge_fade(r)


def ring(u, v, r, a):
    return clamp(band(r, 0.84, 0.035) + band(r, 0.84, 0.12) * 0.25) * edge_fade(r)


def star(u, v, r, a):
    main = math.exp(-abs(u) * 34) * (1 - abs(v)) ** 3 + math.exp(-abs(v) * 34) * (1 - abs(u)) ** 3
    du, dv = (u + v) * 0.7071, (u - v) * 0.7071
    diag = (math.exp(-abs(du) * 50) * clamp(1 - abs(dv) * 1.7) ** 3
            + math.exp(-abs(dv) * 50) * clamp(1 - abs(du) * 1.7) ** 3) * 0.55
    core = math.exp(-r * r * 30)
    return clamp(main + diag + core) * edge_fade(r)


SECTOR_GLYPHS = [[tuple(random.Random(s * 7919 + k).random() for _ in range(4)) for k in range(3)]
                 for s in range(24)]


def mage_circle(u, v, r, a):
    out = band(r, 0.95, 0.012) + band(r, 0.90, 0.008) * 0.8
    if 0.90 < r < 0.95:
        step = TAU / 48
        out += clamp(1 - abs(((a + step / 2) % step) - step / 2) / 0.012) * 0.7
    out += band(r, 0.64, 0.008) * 0.9 + band(r, 0.60, 0.006) * 0.6
    # bande de glyphes (motif par secteur)
    if 0.66 < r < 0.86:
        sector = int((a + math.pi) / TAU * 24)
        segs = SECTOR_GLYPHS[sector % 24]
        lu = ((a + math.pi) / TAU * 24) % 1
        lv = (r - 0.66) / 0.20
        g = 0.0
        for x0, y0, x1, y1 in segs:
            g = max(g, seg_dist_val(lu, lv, 0.15 + x0 * 0.7, 0.15 + y0 * 0.7, 0.15 + x1 * 0.7, 0.15 + y1 * 0.7, 0.16))
        out += g * 0.85
    # hexagramme inscrit
    for k in range(6):
        ang = k * math.pi / 3
        d = abs(r * math.cos(a - ang) - 0.60 * math.cos(math.pi / 6))
        if r < 0.605:
            out += clamp(1 - d / 0.01) * 0.7
    out += band(r, 0.22, 0.01) * 0.8 + math.exp(-r * r * 60) * 0.5
    return clamp(out) * edge_fade(r)


def sacred_circle(u, v, r, a):
    out = band(r, 0.94, 0.018) + band(r, 0.86, 0.008) * 0.8
    # 12 pointes triangulaires entre les deux anneaux et vers l'extérieur
    step = TAU / 12
    local = abs(((a + step / 2) % step) - step / 2) / (step / 2)
    if 0.55 < r < 0.86:
        tip = 1 - (r - 0.55) / 0.31
        out += clamp((tip * 0.9 - local) / 0.06) * 0.55
    # croix sacrée
    arm = max(math.exp(-abs(u) * 70) * clamp(1 - abs(v) / 0.84), math.exp(-abs(v) * 70) * clamp(1 - abs(u) / 0.84))
    out += arm * 0.9
    # couronne de perles
    if 0.44 < r < 0.52:
        s2 = TAU / 24
        la = abs(((a + s2 / 2) % s2) - s2 / 2) * r
        out += clamp(1 - math.hypot(la, r - 0.48) / 0.022) * 0.9
    out += band(r, 0.40, 0.01) * 0.8
    out += math.exp(-r * r * 40) * 0.9 + band(r, 0.16, 0.012) * 0.8
    return clamp(out) * edge_fade(r)


def hex_dist(x, y):
    x, y = abs(x), abs(y)
    return max(x * 0.866 + y * 0.5, y)


def gear_circle(u, v, r, a):
    teeth = 16
    tooth = 0.5 + 0.5 * math.copysign(1, math.cos(a * teeth))
    outer = 0.86 + 0.07 * tooth
    out = clamp(1 - abs(r - outer) / 0.012) + band(r, 0.80, 0.01) * 0.9
    if 0.86 < r < outer:
        out += 0.25
    # flancs des dents
    if 0.86 < r < 0.93:
        f = abs(math.cos(a * teeth))
        out += clamp(1 - f / 0.05) * 0.8
    # hexagone et grille interne
    h = hex_dist(u, v)
    out += clamp(1 - abs(h - 0.62) / 0.012) * 0.95
    if h < 0.6:
        gx, gy = u * 6, v * 6
        cell_y = gy / 1.5
        row = math.floor(cell_y)
        cx = gx + (0.866 if row % 2 else 0) * 1
        hx = (cx % 1.732) - 0.866
        hy = (gy % 1.5) - 0.75
        out += clamp(1 - abs(hex_dist(hx, hy) - 0.62) / 0.06) * 0.25
    # rayons de circuit
    for k in range(6):
        ang = k * math.pi / 3 + math.pi / 6
        d = abs(-u * math.sin(ang) + v * math.cos(ang))
        along = u * math.cos(ang) + v * math.sin(ang)
        if 0.62 < along < 0.80:
            out += clamp(1 - d / 0.01) * 0.8
    out += math.exp(-r * r * 50) * 0.7
    return clamp(out) * edge_fade(r)


def streak(u, v, r, a):
    along = clamp(1 - u * u) ** 1.5
    return clamp((math.exp(-v * v * 70) + math.exp(-v * v * 7) * 0.35) * along)


def flare(u, v, r, a):
    line = math.exp(-v * v * 900) * clamp(1 - abs(u)) ** 2
    return clamp(line + math.exp(-r * r * 25) * 0.6 + math.exp(-v * v * 60) * clamp(1 - abs(u)) ** 4 * 0.2)


def shard(u, v, r, a):
    d = abs(u) / 0.38 + abs(v)
    if d > 1:
        return clamp((1.06 - d) / 0.06) * 0.6
    edge = smooth(0.75, 1.0, d)
    facet = 0.35 + 0.35 * (1 if u * v > 0 else 0.4)
    return clamp(max(edge, facet * (1 - d * 0.5)) + math.exp(-r * r * 40) * 0.6)


def hex_tile(u, v, r, a):
    h = hex_dist(u, v)
    return clamp(clamp(1 - abs(h - 0.86) / 0.04) + (0.18 if h < 0.86 else 0) + math.exp(-h * h * 6) * 0.15)


VALUE = {}


def value_noise(x, y, seed):
    xi, yi = math.floor(x), math.floor(y)
    xf, yf = x - xi, y - yi

    def h(i, j):
        key = (i, j, seed)
        val = VALUE.get(key)
        if val is None:
            val = random.Random(i * 73856093 ^ j * 19349663 ^ seed).random()
            VALUE[key] = val
        return val
    sx, sy = xf * xf * (3 - 2 * xf), yf * yf * (3 - 2 * yf)
    top = h(xi, yi) + (h(xi + 1, yi) - h(xi, yi)) * sx
    bottom = h(xi, yi + 1) + (h(xi + 1, yi + 1) - h(xi, yi + 1)) * sx
    return top + (bottom - top) * sy


def smoke(u, v, r, a):
    n = 0.0
    amp = 0.5
    f = 3.0
    for octave in range(4):
        n += value_noise(u * f + 10, v * f + 10, octave) * amp
        f *= 2.1
        amp *= 0.5
    return clamp((1 - smooth(0.2, 1.0, r)) * (0.35 + n * 0.9) - 0.1)


def shock(u, v, r, a):
    if r > 0.86:
        return clamp(1 - (r - 0.86) / 0.04) * 0.9
    return clamp(math.exp(-((0.86 - r) / 0.16) ** 2) * 0.9 + band(r, 0.84, 0.02) * 0.4)


def dot(u, v, r, a):
    return clamp(smooth(0.3, 0.22, r) + math.exp(-r * r * 8) * 0.45) * edge_fade(r)


RAYS = [(random.Random(900 + i).random(), random.Random(1900 + i).random()) for i in range(18)]


def rays(u, v, r, a):
    out = 0.0
    for i, (w, length) in enumerate(RAYS):
        ang = i * TAU / len(RAYS) + w * 0.3
        d = abs(math.atan2(math.sin(a - ang), math.cos(a - ang)))
        width = 0.025 + w * 0.05
        out = max(out, clamp(1 - d / width) * clamp(1 - r / (0.55 + length * 0.45)))
    return clamp(out ** 1.3 + math.exp(-r * r * 20) * 0.6)


# ---------------------------------------------------------------- cases à traits (tamponnées)

def seg_dist_val(px, py, x0, y0, x1, y1, width):
    dx, dy = x1 - x0, y1 - y0
    length2 = dx * dx + dy * dy
    t = 0 if length2 == 0 else clamp(((px - x0) * dx + (py - y0) * dy) / length2)
    d = math.hypot(px - (x0 + dx * t), py - (y0 + dy * t))
    return clamp(1 - d / width)


def stamp(buf, x0, y0, x1, y1, width, strength=1.0):
    """Trait en pixels de case (0..CELL), tampon par maximum."""
    pad = width + 2
    for py in range(max(0, int(min(y0, y1) - pad)), min(CELL, int(max(y0, y1) + pad) + 1)):
        for px in range(max(0, int(min(x0, x1) - pad)), min(CELL, int(max(x0, x1) + pad) + 1)):
            val = seg_dist_val(px + 0.5, py + 0.5, x0, y0, x1, y1, width)
            if val > 0:
                val = (val ** 0.8) * strength
                idx = py * CELL + px
                if val > buf[idx]:
                    buf[idx] = val


GLYPHS = [
    [(0.2, 0.15, 0.2, 0.85), (0.2, 0.15, 0.75, 0.4), (0.2, 0.5, 0.75, 0.4), (0.5, 0.45, 0.8, 0.85)],
    [(0.5, 0.1, 0.5, 0.9), (0.2, 0.3, 0.8, 0.3), (0.25, 0.7, 0.5, 0.5), (0.75, 0.7, 0.5, 0.5)],
    [(0.2, 0.2, 0.8, 0.2), (0.8, 0.2, 0.2, 0.8), (0.2, 0.8, 0.8, 0.8), (0.5, 0.5, 0.8, 0.5)],
    [(0.3, 0.1, 0.3, 0.9), (0.7, 0.1, 0.7, 0.9), (0.3, 0.5, 0.7, 0.3), (0.3, 0.7, 0.7, 0.5)],
]


def glyph_cell():
    buf = [0.0] * (CELL * CELL)
    half = CELL / 2
    for i, glyph in enumerate(GLYPHS):
        ox, oy = (i % 2) * half, (i // 2) * half
        for x0, y0, x1, y1 in glyph:
            stamp(buf, ox + 12 + x0 * (half - 24), oy + 12 + y0 * (half - 24),
                  ox + 12 + x1 * (half - 24), oy + 12 + y1 * (half - 24), 5.5)
    return buf


def crack_cell():
    buf = [0.0] * (CELL * CELL)
    rnd = random.Random(4242)
    c = CELL / 2

    def walk(x, y, ang, length, width, depth):
        steps = int(length / 9)
        for _ in range(steps):
            ang += rnd.uniform(-0.45, 0.45)
            nx, ny = x + math.cos(ang) * 9, y + math.sin(ang) * 9
            dist = math.hypot(nx - c, ny - c)
            if dist > c - 4:
                return
            stamp(buf, x, y, nx, ny, max(1.2, width), clamp(1.15 - dist / c))
            if depth < 2 and rnd.random() < 0.18:
                walk(nx, ny, ang + rnd.choice((-1, 1)) * rnd.uniform(0.5, 1.0), length * 0.45, width * 0.6, depth + 1)
            x, y = nx, ny
            width *= 0.95

    for k in range(9):
        walk(c, c, k * TAU / 9 + rnd.uniform(-0.2, 0.2), c * rnd.uniform(0.7, 0.95), 4.0, 0)
    for py in range(CELL):
        for px in range(CELL):
            r = math.hypot(px + 0.5 - c, py + 0.5 - c) / c
            idx = py * CELL + px
            buf[idx] = clamp(buf[idx] + math.exp(-r * r * 30) * 0.6)
    return buf


ANALYTIC = {0: halo, 1: ring, 2: star, 3: mage_circle, 4: sacred_circle, 5: gear_circle, 6: streak, 7: flare,
            8: shard, 10: hex_tile, 12: smoke, 13: shock, 14: dot, 15: rays}


def analytic_cell(shape):
    buf = [0.0] * (CELL * CELL)
    for py in range(CELL):
        for px in range(CELL):
            acc = 0.0
            for sy in (0.25, 0.75):
                for sx in (0.25, 0.75):
                    u = (px + sx) / CELL * 2 - 1
                    v = (py + sy) / CELL * 2 - 1
                    acc += shape(u, v, math.hypot(u, v), math.atan2(v, u))
            buf[py * CELL + px] = clamp(acc / 4)
    return buf


def build():
    cells = {}
    for index in range(GRID * GRID):
        if index == 9:
            cells[index] = glyph_cell()
        elif index == 11:
            cells[index] = crack_cell()
        else:
            cells[index] = analytic_cell(ANALYTIC[index])
    rows = []
    for y in range(SIZE):
        row = bytearray([0])  # filtre PNG : aucun
        cy, ly = divmod(y, CELL)
        for cx in range(GRID):
            buf = cells[cy * GRID + cx]
            base = ly * CELL
            for lx in range(CELL):
                row += bytes((255, 255, 255, int(round(buf[base + lx] * 255))))
        rows.append(bytes(row))
    return b"".join(rows)


def chunk(kind, data):
    body = kind + data
    return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)


def main():
    raw = build()
    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(raw, 9))
    png += chunk(b"IEND", b"")
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_bytes(png)
    print(f"{OUT} ({SIZE}x{SIZE}, {len(png) // 1024} Kio)")


if __name__ == "__main__":
    main()
