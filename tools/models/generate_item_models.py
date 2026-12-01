"""Génère les armes de classe : textures PNG, sources Blockbench (.bbmodel) et modèles JSON d'objet.

Une seule description par objet (liste de cubes) produit les trois fichiers, qui restent donc
cohérents. Déterministe : mêmes entrées, mêmes octets (pas d'aléa, UUID dérivés des noms).

  textures   neoforge/src/main/resources/assets/arcadia_dungeon/textures/item/<objet>.png  (32x32)
  modèles    neoforge/src/main/resources/assets/arcadia_dungeon/models/item/<objet>.json
  sources    art/blockbench/<objet>.bbmodel  (format « Java Block/Item », texture embarquée)

Texture : 16 cases de 8x8 (matériaux de la DA « Magie et mécanique » : encre, acier, cuivre,
laiton, bois, cuir, verre fumé, accent de classe et sa lueur). Chaque face de cube prend une case
entière : biseau clair en haut à gauche, ombre en bas à droite. Les parties « émissives » sont des
couleurs vives, sur des cubes sans ombrage (shade: false).

Minecraft 1.21.1 lit directement models/item/<objet>.json (pas de dossier items/, arrivé en 1.21.4).
Sans dépendance : PNG écrit à la main (zlib + struct).
Usage : python tools/models/generate_item_models.py
"""
import base64
import json
import math
import struct
import uuid
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon"
ART = ROOT / "art/blockbench"
NAMESPACE = "arcadia_dungeon"
SIZE = 64
CELL = 16
UUID_NS = uuid.UUID("6f1d2a8e-3b7c-4e55-9a10-a7c0de0b1e55")

# ---------------------------------------------------------------- palette et matériaux

INK = (0x14, 0x1A, 0x26)
INK_LIGHT = (0x24, 0x2E, 0x42)
STEEL = (0x8C, 0x96, 0xA8)
STEEL_DARK = (0x4E, 0x58, 0x6C)
COPPER = (0xB8, 0x73, 0x33)
COPPER_LIGHT = (0xE3, 0xA2, 0x5E)
COPPER_DARK = (0x6E, 0x3C, 0x1C)
BRASS = (0xC9, 0xA2, 0x4A)
WOOD = (0x4A, 0x30, 0x22)
LEATHER = (0x3A, 0x28, 0x22)
GLASS = (0x2E, 0x3C, 0x50)

# Ordre des cases dans la texture (4 colonnes, 4 lignes).
MATERIALS = ["ink", "ink_light", "steel", "steel_dark",
             "copper", "copper_light", "copper_dark", "brass",
             "wood", "leather", "glass", "accent",
             "glow", "accent_dark", "rune", "rivet"]


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def shade(c, f):
    return mix(c, (255, 255, 255), f) if f > 0 else mix(c, (0, 0, 0), -f)


def noise(x, y, seed):
    h = (x * 374761393 + y * 668265263 + seed * 2147483647) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFF) / 255.0 - 0.5


WARM_HI = (0xFF, 0xEC, 0xC4)
SHADOW = (0x10, 0x0C, 0x14)
PATINA = (0x3F, 0x8E, 0x7C)


def lit(c, f, hi=(255, 255, 255)):
    return mix(c, hi, f) if f > 0 else mix(c, SHADOW, -f)


def bevel(base, x, y, seed, grain=0.05, hi=(255, 255, 255)):
    """Case de matière : dégradé vertical, grain, biseau clair en haut à gauche, ombre en bas à droite."""
    t = y / (CELL - 1)
    c = lit(base, noise(x, y, seed) * grain * 2 + 0.10 - 0.24 * t, hi)
    if x == 0 or y == 0:
        c = lit(c, 0.20, hi)
    elif x == CELL - 1 or y == CELL - 1:
        c = lit(c, -0.30, hi)
    elif x == 1 or y == 1:
        c = lit(c, 0.07, hi)
    return c


def metal(base, x, y, seed, warm=False, patina=False):
    """Métal brossé : stries horizontales, reflet en biais, éraflures, vert-de-gris dans le bas."""
    hi = WARM_HI if warm else (255, 255, 255)
    c = bevel(lit(base, noise(0, y, seed + 3) * 0.10, hi), x, y, seed, 0.03, hi)
    d = x - 4 - y * 0.6
    if abs(d) < 0.7:
        c = lit(c, 0.20, hi)
    elif abs(d) < 1.8:
        c = lit(c, 0.07, hi)
    if noise(x, y, seed + 9) > 0.44 and 1 < x < CELL - 2:
        c = lit(c, 0.25, hi)
    if patina and y > 10 and noise(x // 2, y // 2, seed + 5) > 0.25:
        c = mix(c, PATINA, 0.3)
    return c


def cell_pixel(material, accent, x, y):
    """Couleur du pixel (x, y) de la case d'un matériau, x et y de 0 à CELL - 1."""
    seed = MATERIALS.index(material) + 1
    m = CELL - 1
    if material == "ink":
        return bevel(shade(INK, 0.03 if (x + y) % 2 else -0.03), x, y, seed)
    if material == "ink_light":
        return bevel(shade(INK_LIGHT, 0.03 if (x + y) % 2 else -0.03), x, y, seed)
    if material == "steel":
        return metal(STEEL, x, y, seed)
    if material == "steel_dark":
        return metal(STEEL_DARK, x, y, seed)
    if material == "copper":
        return metal(COPPER, x, y, seed, True, True)
    if material == "copper_light":
        return metal(COPPER_LIGHT, x, y, seed, True)
    if material == "copper_dark":
        return metal(COPPER_DARK, x, y, seed, True, True)
    if material == "brass":
        return metal(BRASS, x, y, seed, True)
    if material == "wood":
        grain = math.sin(x * 1.3 + math.sin(y * 0.45) * 1.6)
        c = shade(WOOD, 0.10 * grain - (0.12 if (x * 3 + y // 4) % 7 == 0 else 0))
        return bevel(c, x, y, seed, 0.04)
    if material == "leather":
        band = (x + y) % 5
        c = shade(LEATHER, -0.30 if band == 0 else 0.10 if band == 2 else 0.0)
        if band == 1 and (x - y) % 4 == 0:
            c = mix(c, (0xC8, 0xB0, 0x8A), 0.45)
        return bevel(c, x, y, seed, 0.05)
    if material == "glass":
        sheen = 0.25 if 3 <= x - y <= 4 else 0.10 if x - y in (2, 5) else 0.0
        return bevel(shade(GLASS, sheen + 0.15 * (1 - y / m)), x, y, seed, 0.02)
    if material == "accent":
        return bevel(mix(accent, (255, 255, 255), 0.12 * (1 - y / m)), x, y, seed, 0.04)
    if material == "accent_dark":
        return bevel(shade(accent, -0.45), x, y, seed, 0.04)
    if material == "glow":
        r = math.hypot(x - m / 2, y - m / 2) / (m / 2 * 1.41)
        c = mix(mix(accent, (255, 255, 255), 0.8), accent, min(1.0, r ** 1.1))
        if x == y or x == m - y:
            c = mix(c, (255, 255, 255), 0.25)
        return c
    if material == "rune":
        glyph = ((x in (4, 11) and 2 <= y <= 13) or (y == 7 and 4 <= x <= 11) or (x, y) in ((6, 3), (9, 12))
                 or (y in (2, 13) and x in (5, 6, 9, 10)))
        return mix(accent, (255, 255, 255), 0.35) if glyph else bevel(INK, x, y, seed)
    if material == "rivet":
        r = math.hypot(x - 7.5, y - 7.5)
        if r < 2.2:
            return mix(BRASS, (255, 255, 255), 0.6 if x + y < 15 else 0.15)
        if r < 3.2:
            return shade(BRASS, -0.35 if x + y > 15 else 0.05)
        return metal(COPPER, x, y, seed, True)
    raise ValueError(material)


def texture(accent):
    pixels = [[(0, 0, 0)] * SIZE for _ in range(SIZE)]
    for index, material in enumerate(MATERIALS):
        cx, cy = (index % 4) * CELL, (index // 4) * CELL
        for y in range(CELL):
            for x in range(CELL):
                pixels[cy + y][cx + x] = cell_pixel(material, accent, x, y)
    return png(pixels)


def png(pixels):
    raw = b"".join(b"\x00" + bytes(v for p in row for v in (*p, 255)) for row in pixels)

    def chunk(tag, data):
        body = tag + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def cell_uv(material, scale):
    index = MATERIALS.index(material)
    x, y = (index % 4) * CELL * scale, (index // 4) * CELL * scale
    return [x, y, x + CELL * scale, y + CELL * scale]


# ---------------------------------------------------------------- géométrie

class Cube:
    def __init__(self, name, frm, to, material, axis=None, angle=0.0, origin=None, glow=False):
        assert angle % 22.5 == 0 and abs(angle) <= 45, (name, angle)
        self.name, self.frm, self.to, self.material = name, frm, to, material
        self.axis, self.angle = axis, angle
        self.origin = origin or [(frm[i] + to[i]) / 2 for i in range(3)]
        self.glow = glow or material == "glow"

    def corners(self):
        for x in (self.frm[0], self.to[0]):
            for y in (self.frm[1], self.to[1]):
                for z in (self.frm[2], self.to[2]):
                    p = [x, y, z]
                    if self.axis:
                        p = rotate_about(p, self.origin, self.axis, self.angle)
                    yield p


def rotate_about(p, o, axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    x, y, z = (p[i] - o[i] for i in range(3))
    if axis == "x":
        y, z = y * c - z * s, y * s + z * c
    elif axis == "y":
        x, z = x * c + z * s, -x * s + z * c
    else:
        x, y = x * c - y * s, x * s + y * c
    return [x + o[0], y + o[1], z + o[2]]


def guardian_hammer():
    return [
        Cube("pommel", [7, -5, 7], [9, -4, 9], "copper"),
        Cube("shaft", [7.25, -4, 7.25], [8.75, 12, 8.75], "steel_dark"),
        Cube("grip", [7, -1, 7], [9, 5, 9], "leather"),
        Cube("collar", [6.5, 11.5, 6.5], [9.5, 13, 9.5], "copper"),
        Cube("head", [4, 13, 6], [12, 18, 10], "ink_light"),
        Cube("cap_left", [3.25, 12.5, 5.5], [4.25, 18.5, 10.5], "copper"),
        Cube("cap_right", [11.75, 12.5, 5.5], [12.75, 18.5, 10.5], "copper"),
        Cube("band_top", [4.25, 17.75, 5.75], [11.75, 18.5, 10.25], "copper_dark"),
        Cube("core_south", [6.5, 14, 9.75], [9.5, 17, 10.25], "glow"),
        Cube("core_north", [6.5, 14, 5.75], [9.5, 17, 6.25], "glow"),
        Cube("rune_left", [2.75, 14.5, 7.25], [3.25, 16.5, 8.75], "glow"),
        Cube("rune_right", [12.75, 14.5, 7.25], [13.25, 16.5, 8.75], "glow"),
        Cube("spike", [7.25, 18.5, 7.25], [8.75, 20.5, 8.75], "copper_light"),
        Cube("band_bottom", [4.25, 12.5, 5.75], [11.75, 13.25, 10.25], "copper_dark"),
        Cube("shaft_band_a", [7, 8, 7], [9, 8.75, 9], "brass"),
        Cube("shaft_band_b", [7, 10, 7], [9, 10.75, 9], "brass"),
        Cube("grip_cap_low", [6.75, -1.25, 6.75], [9.25, -0.75, 9.25], "brass"),
        Cube("grip_cap_high", [6.75, 4.75, 6.75], [9.25, 5.25, 9.25], "brass"),
        Cube("spike_collar", [6.75, 18.25, 6.75], [9.25, 19, 9.25], "brass", "y", 45, [8, 18.6, 8]),
    ] + [Cube(f"head_rivet_{i}", [x, y, z], [x + 1, y + 1, z + 0.4], "rivet")
         for i, (x, y, z) in enumerate((a, b, c) for a in (4.5, 10.5) for b in (13.5, 16.5) for c in (5.6, 10.0))]


def guardian_bulwark():
    return [
        Cube("plate", [2, -3, 7.5], [14, 19, 9], "ink"),
        Cube("rim_top", [2, 18, 9], [14, 19, 9.5], "copper"),
        Cube("rim_bottom", [2, -3, 9], [14, -2, 9.5], "copper"),
        Cube("rim_left", [2, -2, 9], [3, 18, 9.5], "copper"),
        Cube("rim_right", [13, -2, 9], [14, 18, 9.5], "copper"),
        Cube("crest", [5, 19, 7.75], [11, 20, 8.75], "copper_dark"),
        Cube("crest_spike", [7, 20, 7.75], [9, 21.5, 8.75], "copper_light"),
        Cube("foot", [5, -4, 7.75], [11, -3, 8.75], "copper_dark"),
        Cube("boss", [5.5, 5.5, 9], [10.5, 10.5, 9.5], "brass", "z", 45, [8, 8, 9]),
        Cube("emblem", [6.75, 6.75, 9.25], [9.25, 9.25, 9.85], "glow", "z", 45, [8, 8, 9]),
        Cube("line_up", [7.5, 11.5, 9], [8.5, 17, 9.3], "glow"),
        Cube("line_down", [7.5, -1, 9], [8.5, 4.5, 9.3], "glow"),
        Cube("rivet_tl", [3.5, 16, 9], [4.5, 17, 9.4], "rivet"),
        Cube("rivet_tr", [11.5, 16, 9], [12.5, 17, 9.4], "rivet"),
        Cube("rivet_bl", [3.5, -1, 9], [4.5, 0, 9.4], "rivet"),
        Cube("rivet_br", [11.5, -1, 9], [12.5, 0, 9.4], "rivet"),
        Cube("strap_top", [7, 10, 5], [9, 11, 7.5], "steel_dark"),
        Cube("strap_bottom", [7, 5, 5], [9, 6, 7.5], "steel_dark"),
        Cube("handle", [7, 5, 4], [9, 11, 5], "leather"),
        Cube("band_high_l", [3, 12, 9], [7.4, 12.6, 9.3], "brass"),
        Cube("band_high_r", [8.6, 12, 9], [13, 12.6, 9.3], "brass"),
        Cube("band_low_l", [3, 3.4, 9], [7.4, 4, 9.3], "brass"),
        Cube("band_low_r", [8.6, 3.4, 9], [13, 4, 9.3], "brass"),
        Cube("horn_l", [2, 19, 7.75], [3.5, 20.5, 8.75], "copper_light"),
        Cube("horn_r", [12.5, 19, 7.75], [14, 20.5, 8.75], "copper_light"),
        Cube("rivet_ml", [3.5, 7.5, 9], [4.5, 8.5, 9.4], "rivet"),
        Cube("rivet_mr", [11.5, 7.5, 9], [12.5, 8.5, 9.4], "rivet"),
        Cube("boss_ring", [5, 5, 8.9], [11, 11, 9.2], "copper_dark"),
    ]


def mage_staff():
    return [
        Cube("ferrule", [7, -7, 7], [9, -6, 9], "copper"),
        Cube("shaft", [7.25, -6, 7.25], [8.75, 15, 8.75], "wood"),
        Cube("grip", [7, 0, 7], [9, 5, 9], "leather"),
        Cube("band_low", [7, 5, 7], [9, 5.5, 9], "copper"),
        Cube("rune_band", [7.1, 9.5, 7.1], [8.9, 10.25, 8.9], "glow"),
        Cube("collar", [6.5, 14.5, 6.5], [9.5, 16, 9.5], "copper"),
        Cube("prong_west", [6, 15.5, 7.5], [7, 20, 8.5], "copper_light", "z", 22.5, [6.5, 15.5, 8]),
        Cube("prong_east", [9, 15.5, 7.5], [10, 20, 8.5], "copper_light", "z", -22.5, [9.5, 15.5, 8]),
        Cube("prong_south", [7.5, 15.5, 9], [8.5, 20, 10], "copper", "x", 22.5, [8, 15.5, 9.5]),
        Cube("prong_north", [7.5, 15.5, 6], [8.5, 20, 7], "copper", "x", -22.5, [8, 15.5, 6.5]),
        Cube("crystal", [6.75, 16.5, 6.75], [9.25, 22, 9.25], "glow", "y", 45, [8, 19, 8]),
        Cube("crystal_tip", [7.4, 22, 7.4], [8.6, 24, 8.6], "glow", "y", 45, [8, 23, 8]),
        Cube("crystal_base", [7.4, 15.5, 7.4], [8.6, 16.5, 8.6], "accent", "y", 45, [8, 16, 8]),
        Cube("gear_collar", [6.25, 12, 6.25], [9.75, 13, 9.75], "brass"),
        Cube("gear_collar_45", [6.25, 12.05, 6.25], [9.75, 12.95, 9.75], "brass", "y", 45, [8, 12.5, 8]),
        Cube("band_mid", [7, 11, 7], [9, 11.5, 9], "copper"),
        Cube("grip_cap", [6.85, -0.4, 6.85], [9.15, 0, 9.15], "brass"),
    ]


def engineer_wrench():
    return [
        Cube("pommel", [6.75, -3.5, 6.75], [9.25, -2, 9.25], "brass"),
        Cube("pommel_light", [7.5, -4, 7.5], [8.5, -3.5, 8.5], "glow"),
        Cube("shaft", [7.25, -2, 7.25], [8.75, 12, 8.75], "steel"),
        Cube("grip", [7, -1, 7], [9, 4.5, 9], "leather"),
        Cube("cell_ring_low", [6.75, 6, 6.75], [9.25, 6.5, 9.25], "copper"),
        Cube("cell", [7.1, 6.5, 7.1], [8.9, 8.5, 8.9], "glow"),
        Cube("cell_ring_high", [6.75, 8.5, 6.75], [9.25, 9, 9.25], "copper"),
        Cube("head", [5, 12, 7], [11, 14, 9], "copper"),
        Cube("jaw_fixed", [5, 14, 7], [7, 18.5, 9], "steel"),
        Cube("jaw_tooth", [7, 17.5, 7.25], [7.75, 18.5, 8.75], "steel_dark"),
        Cube("jaw_moving", [9, 14, 7], [11, 17, 9], "steel_dark"),
        Cube("gear", [6.5, 11.5, 9], [9.5, 14.5, 9.5], "brass"),
        Cube("gear_teeth", [6.5, 11.5, 9.05], [9.5, 14.5, 9.45], "brass", "z", 45, [8, 13, 9]),
        Cube("gear_core", [7.5, 12.5, 9.4], [8.5, 13.5, 9.8], "glow"),
        Cube("worm", [11, 12.5, 7.5], [12, 15, 8.5], "copper_dark"),
        Cube("bolt_l", [5.5, 12.5, 6.6], [6.5, 13.5, 7], "rivet"),
        Cube("bolt_r", [9.5, 12.5, 6.6], [10.5, 13.5, 7], "rivet"),
        Cube("pipe", [8.75, 4.5, 7.6], [9.25, 11.5, 8.4], "copper_light"),
        Cube("pipe_elbow", [8.75, 4, 7.6], [9.5, 4.5, 8.4], "brass"),
        Cube("grip_cap", [6.85, 4.5, 6.85], [9.15, 5, 9.15], "brass"),
    ]


# Arc du chasseur : arc composite mécanique. Axe y, grip au centre, tir vers -z, corde côté +z.
# Quatre états (repos, trois tirages) : les branches fléchissent, la corde se creuse, la flèche s'encoche.
BOW_C = 8.0                       # hauteur du centre (flèche, noeud de la corde)
BOW_POSES = {                     # angles des deux segments de branche, hauteur de la corde tirée
    "rest": (22.5, 22.5, None),
    "pulling_0": (22.5, 22.5, 3.0),
    "pulling_1": (22.5, 45.0, 5.5),
    "pulling_2": (45.0, 45.0, "full"),
}
BOW_LEN_A, BOW_LEN_B = 3.5, 3.0


def bow_limb(side, a, b):
    """Branche haute (side = 1) ou basse (-1) : (cubes, pointe (y, z))."""
    tag = "up" if side == 1 else "low"
    root = BOW_C + side * 3.5
    cubes = []
    lo_a, hi_a = sorted((root, root + side * BOW_LEN_A))
    cubes.append(Cube(f"limb_{tag}_a", [7.25, lo_a, 7.25], [8.75, hi_a, 8.75], "wood", "x", side * a, [8, root, 8]))
    cubes.append(Cube(f"limb_{tag}_rune", [7.7, lo_a + 0.4, 7.1], [8.3, hi_a - 0.4, 7.3], "glow",
                      "x", side * a, [8, root, 8]))
    jy = root + side * BOW_LEN_A * math.cos(math.radians(a))
    jz = 8 + BOW_LEN_A * math.sin(math.radians(a))
    cubes.append(Cube(f"joint_{tag}", [7.1, jy - 0.45, jz - 0.8], [8.9, jy + 0.45, jz + 0.8], "brass",
                      "x", side * a, [8, jy, jz]))
    lo_b, hi_b = sorted((jy, jy + side * BOW_LEN_B))
    cubes.append(Cube(f"limb_{tag}_b", [7.4, lo_b, jz - 0.6], [8.6, hi_b, jz + 0.6], "copper",
                      "x", side * b, [8, jy, jz]))
    ty = jy + side * BOW_LEN_B * math.cos(math.radians(b))
    tz = jz + BOW_LEN_B * math.sin(math.radians(b))
    cubes.append(Cube(f"pulley_{tag}", [7, ty - 1.3, tz - 1.3], [9, ty + 1.3, tz + 1.3], "brass"))
    cubes.append(Cube(f"pulley_{tag}_45", [7, ty - 0.95, tz - 0.95], [9, ty + 0.95, tz + 0.95], "brass",
                      "x", 45, [8, ty, tz]))
    cubes.append(Cube(f"axle_{tag}", [6.6, ty - 0.4, tz - 0.4], [9.4, ty + 0.4, tz + 0.4], "rivet"))
    return cubes, (ty, tz)


def hunter_bow(pose="rest"):
    a, b, h = BOW_POSES[pose]
    cubes = [
        Cube("grip", [7, 4.5, 6.75], [9, 7.5, 9.25], "leather"),
        Cube("grip_band_low", [6.85, 4.5, 6.6], [9.15, 4.8, 9.4], "copper"),
        Cube("grip_band_high", [6.85, 7.2, 6.6], [9.15, 7.5, 9.4], "copper"),
        Cube("cap_low", [6.9, 4.0, 6.6], [9.1, 4.5, 9.4], "copper_dark"),
        Cube("spine", [7.4, 4.5, 9.25], [8.6, 7.5, 9.8], "steel_dark"),
        Cube("rest_shelf", [7.5, 7.5, 5.75], [8.5, 7.7, 7.0], "steel"),
        Cube("riser", [6.75, 8.5, 6.5], [9.25, 11.5, 9.5], "copper_dark"),
        Cube("riser_plate", [7, 8.7, 6.2], [9, 11.3, 6.5], "copper"),
        Cube("crystal", [7.3, 9.3, 5.7], [8.7, 10.7, 6.9], "glow", "x", 45, [8, 10, 6.3]),
        Cube("gear_right", [9.25, 9.3, 7.2], [9.6, 10.9, 8.8], "brass"),
        Cube("gear_right_45", [9.25, 9.5, 7.4], [9.6, 10.7, 8.6], "brass", "x", 45, [9.4, 10.1, 8]),
        Cube("gear_right_core", [9.55, 9.85, 7.75], [9.8, 10.35, 8.25], "rivet"),
        Cube("gear_left", [6.4, 9.3, 7.2], [6.75, 10.9, 8.8], "brass"),
        Cube("gear_left_45", [6.4, 9.5, 7.4], [6.75, 10.7, 8.6], "brass", "x", 45, [6.6, 10.1, 8]),
        Cube("gear_left_core", [6.2, 9.85, 7.75], [6.45, 10.35, 8.25], "rivet"),
    ]
    tips = []
    for side in (1, -1):
        limb, tip = bow_limb(side, a, b)
        cubes += limb
        tips.append(tip)
    ty, tz = tips[0]
    zs = tz + 1.35
    ylow = 2 * BOW_C - ty
    if h is None:
        cubes.append(Cube("string", [7.75, ylow, zs - 0.25], [8.25, ty, zs + 0.25], "ink_light"))
        return cubes
    if h == "full":
        h = ty - BOW_C
    k = math.tan(math.radians(22.5))
    zj = zs + h * k
    length = h / math.cos(math.radians(22.5))
    jy, jl = ty - h, ylow + h
    cubes.append(Cube("string_up", [7.75, jy, zj - 0.25], [8.25, jy + length, zj + 0.25], "ink_light",
                      "x", -22.5, [8, jy, zj]))
    cubes.append(Cube("string_low", [7.75, jl - length, zj - 0.25], [8.25, jl, zj + 0.25], "ink_light",
                      "x", 22.5, [8, jl, zj]))
    if jy - jl > 0.01:
        cubes.append(Cube("string_mid", [7.75, jl, zj - 0.25], [8.25, jy, zj + 0.25], "ink_light"))
    cubes.append(Cube("nock", [7.6, 7.6, zj - 0.3], [8.4, 8.4, zj + 0.3], "brass"))
    cubes.append(Cube("arrow_shaft", [7.75, 7.75, 3.0], [8.25, 8.25, zj + 0.6], "glow"))
    cubes.append(Cube("arrow_head", [7.45, 7.45, 2.4], [8.55, 8.55, 3.6], "glow"))
    cubes.append(Cube("fletch_v", [7.9, 7.3, zj - 3.0], [8.1, 8.7, zj - 1.0], "accent"))
    cubes.append(Cube("fletch_h", [7.3, 7.9, zj - 3.0], [8.7, 8.1, zj - 1.0], "accent"))
    return cubes


# grip : point tenu en main (pixels du modèle) ; tip : pointe de l'objet (d'où partiraient les effets).
ITEMS = {
    "guardian_hammer": {"cubes": guardian_hammer, "accent": (0xF2, 0xB5, 0x44), "kind": "weapon",
                        "grip": [8, 2, 8], "tip": [8, 20.5, 8]},
    "guardian_bulwark": {"cubes": guardian_bulwark, "accent": (0xF2, 0xB5, 0x44), "kind": "shield",
                         "grip": [8, 8, 4.5], "tip": [8, 8, 9.85]},
    "mage_staff": {"cubes": mage_staff, "accent": (0x6F, 0xA8, 0xFF), "kind": "weapon",
                   "grip": [8, 2.5, 8], "tip": [8, 24, 8]},
    "engineer_wrench": {"cubes": engineer_wrench, "accent": (0x5C, 0xF2, 0xB0), "kind": "weapon",
                        "grip": [8, 1.75, 8], "tip": [8, 16.5, 8]},
    # tip : pointe de la flèche encochée (au repos, le centre de la corde est en [8, 8, 12.5]).
    "hunter_bow": {"cubes": hunter_bow, "accent": (0xFF, 0x7A, 0x6B), "kind": "bow",
                   "grip": [8, 6, 8], "tip": [8, 8, 2.4]},
}

# ---------------------------------------------------------------- présentations (display)
# Transformation d'objet de Minecraft : sommet' = T + Rx·Ry·Rz·(s·v), v centré sur (8, 8, 8).


def matrix(rot):
    def rx(a):
        c, s = math.cos(a), math.sin(a)
        return [[1, 0, 0], [0, c, -s], [0, s, c]]

    def ry(a):
        c, s = math.cos(a), math.sin(a)
        return [[c, 0, s], [0, 1, 0], [-s, 0, c]]

    def rz(a):
        c, s = math.cos(a), math.sin(a)
        return [[c, -s, 0], [s, c, 0], [0, 0, 1]]

    x, y, z = (math.radians(v) for v in rot)
    return mul(mul(rx(x), ry(y)), rz(z))


def mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def apply(m, v):
    return [sum(m[i][k] * v[k] for k in range(3)) for i in range(3)]


def centered(p):
    return [p[i] - 8 for i in range(3)]


def r(v):
    return round(v * 100) / 100


def entry(rot, t, s):
    return {"rotation": [r(v) for v in rot], "translation": [r(max(-80, min(80, v))) for v in t],
            "scale": [r(s)] * 3}


def matched(rot_v, t_v, s, ref_v, rot_mine, ref_mine):
    """Même pose que la référence vanilla : le point ref_mine du modèle arrive où arrivait ref_v."""
    target = [t_v[i] + apply(matrix(rot_v), [s * c for c in ref_v])[i] for i in range(3)]
    moved = apply(matrix(rot_mine), [s * c for c in ref_mine])
    return entry(rot_mine, [target[i] - moved[i] for i in range(3)], s)


def left_matched(rot_v, t_v, s, ref_v, ref_mine):
    """Main gauche : Minecraft inverse x de la translation, y et z de la rotation."""
    eff_rot = [rot_v[0], -rot_v[1], -rot_v[2]]
    eff_t = [-t_v[0], t_v[1], t_v[2]]
    e = matched(eff_rot, eff_t, s, ref_v, eff_rot, ref_mine)
    e["translation"][0] = r(-e["translation"][0])
    e["rotation"] = [r(v) for v in rot_v]
    return e


def fitted(cubes, rot, box, cap):
    """Tient dans un carré de box pixels (vue de face), centré."""
    m = matrix(rot)
    pts = [apply(m, centered(p)) for c in cubes for p in c.corners()]
    lo = [min(p[i] for p in pts) for i in range(3)]
    hi = [max(p[i] for p in pts) for i in range(3)]
    s = min(cap, box / max(hi[0] - lo[0], hi[1] - lo[1]))
    mid = [(lo[i] + hi[i]) / 2 for i in range(3)]
    return entry(rot, [-s * mid[0], -s * mid[1], -s * mid[2]], s)


# Épée vanilla (item/handheld) : sprite en diagonale, poignée vers (3.5, 3.5) ; nos armes sont
# verticales, d'où 45° de moins sur z.
VANILLA_GRIP = [-4.5, -4.5, 0]


def weapon_display(cubes, grip):
    g = centered(grip)
    return {
        "thirdperson_righthand": matched([0, -90, 55], [0, 4, 0.5], 0.85, VANILLA_GRIP, [0, -90, 10], g),
        "firstperson_righthand": matched([0, -90, 25], [1.13, 3.2, 1.13], 0.68, VANILLA_GRIP, [0, -90, -20], g),
        "gui": fitted(cubes, [20, -30, -45], 15.5, 1.0),
        "ground": fitted(cubes, [0, 0, 0], 8, 0.5),
        "fixed": fitted(cubes, [0, 180, -45], 15, 1.0),
    }


def euler(m):
    """Angles (x, y, z) en degrés tels que matrix([x, y, z]) == m."""
    return [math.degrees(math.atan2(-m[1][2], m[2][2])), math.degrees(math.asin(m[0][2])),
            math.degrees(math.atan2(-m[0][1], m[0][0]))]


# Arc vanilla (item/bow) : sprite en diagonale, tir vers le haut à droite (1, 1), pointes des
# branches sur (1, -1). Chez nous : branches sur y, tir vers -z, corde côté +z.
_S = 2 ** -0.5
BOW_FRAME = [[0, _S, -_S], [0, -_S, -_S], [-1, 0, 0]]


def bow_display(cubes, grip):
    g = centered(grip)
    out = {}
    for name, rot_v, t_v, s in (("thirdperson_righthand", [-80, 260, -40], [-1, -2, 2.5], 0.9),
                                ("firstperson_righthand", [0, -90, 25], [1.13, 3.2, 1.13], 0.68)):
        rot_mine = euler(mul(matrix(rot_v), BOW_FRAME))
        out[name] = matched(rot_v, t_v, s, [0, 0, 0], rot_mine, g)
        # arc symétrique en x : la main gauche reprend la pose, que Minecraft reflète
        out[name.replace("right", "left")] = dict(out[name])
    # Première personne : un sprite plat s'accommode de la pose vanilla, pas un arc en relief (il pointait vers la
    # caméra). Arc droit, branches vers le haut, tir vers l'avant ; la pose d'arc vanilla (lacet de 35°) l'oriente
    # ensuite vers le viseur pendant qu'on le tend.
    out["firstperson_righthand"] = matched([0, -90, 25], [1.13, 3.2, 1.13], 0.42, [0, 0, 0], [0, 0, -8], g)
    out["firstperson_lefthand"] = matched([0, 90, -25], [1.13, 3.2, 1.13], 0.42, [0, 0, 0], [0, 0, 8], g)
    tilt = euler(mul(mul(matrix([0, 0, 40]), matrix([15, 0, 0])), matrix([0, -65, 0])))
    flat = euler(mul(matrix([0, 0, 45]), matrix([0, -90, 0])))
    out["gui"] = fitted(cubes, tilt, 15.5, 1.0)
    out["ground"] = fitted(cubes, [0, -90, 0], 8, 0.5)
    out["fixed"] = fitted(cubes, flat, 14, 1.0)
    return out


# Bouclier vanilla (item/shield, item/shield_blocking) : plaque dans le plan XY, face vers +z.
# Repère commun : centre de la face avant (0, 0, 2) chez vanilla, (8, 8, 9) chez nous.
VANILLA_SHIELD_FRONT = [-8, -8, -6]
SHIELD_FRONT = centered([8, 8, 9])
SHIELD = {
    "thirdperson_righthand": ([0, 90, 0], [10, 6, -4], 1.0),
    "thirdperson_lefthand": ([0, 90, 0], [10, 6, 12], 1.0),
    "firstperson_righthand": ([0, 180, 5], [-10, 2, -10], 1.25),
    "firstperson_lefthand": ([0, 180, 5], [10, 0, -10], 1.25),
}
SHIELD_BLOCKING = {
    "thirdperson_righthand": ([45, 135, 0], [3.51, 11, -2], 1.0),
    "thirdperson_lefthand": ([45, 135, 0], [13.51, 3, 5], 1.0),
    "firstperson_righthand": ([0, 180, -5], [-15, 5, -11], 1.25),
    "firstperson_lefthand": ([0, 180, -5], [5, 5, -11], 1.25),
}


def shield_display(cubes, poses):
    out = {}
    for name, (rot, t, s) in poses.items():
        if name.endswith("lefthand"):
            out[name] = left_matched(rot, t, s, VANILLA_SHIELD_FRONT, SHIELD_FRONT)
        else:
            out[name] = matched(rot, t, s, VANILLA_SHIELD_FRONT, rot, SHIELD_FRONT)
    out["gui"] = fitted(cubes, [15, -25, -5], 14.5, 1.0)
    out["ground"] = fitted(cubes, [0, 0, 0], 7, 0.5)
    out["fixed"] = fitted(cubes, [0, 180, 0], 14, 1.0)
    return out


# ---------------------------------------------------------------- écriture

FACES = ["north", "east", "south", "west", "up", "down"]


def model_json(name, cubes, display, overrides=None):
    elements = []
    for c in cubes:
        e = {"name": c.name, "from": c.frm, "to": c.to}
        if c.axis:
            e["rotation"] = {"angle": c.angle, "axis": c.axis, "origin": c.origin}
        if c.glow:
            e["shade"] = False
        e["faces"] = {f: {"uv": cell_uv(c.material, 16 / SIZE), "texture": "#0"} for f in FACES}
        if c.glow:
            e["neoforge_data"] = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
        elements.append(e)
    tex = f"{NAMESPACE}:item/{name}"
    model = {"credit": "Arcadia Dungeon - tools/models/generate_item_models.py",
             "textures": {"0": tex, "particle": tex}, "elements": elements, "display": display}
    if overrides:
        model["overrides"] = overrides
    return model


def bbmodel(name, cubes, display, png_bytes):
    def uid(*parts):
        return str(uuid.uuid5(UUID_NS, "/".join((name,) + parts)))

    elements = []
    for c in cubes:
        rot = [0, 0, 0]
        if c.axis:
            rot["xyz".index(c.axis)] = c.angle
        elements.append({
            "name": c.name, "box_uv": False, "rescale": False, "locked": False, "shade": not c.glow,
            "light_emission": 0, "render_order": "default", "allow_mirror_modeling": True,
            "from": c.frm, "to": c.to, "autouv": 0, "color": MATERIALS.index(c.material) % 8,
            "origin": c.origin, "rotation": rot,
            "faces": {f: {"uv": cell_uv(c.material, 1), "texture": 0} for f in FACES},
            "type": "cube", "uuid": uid("cube", c.name),
        })
    return {
        "meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False},
        "name": name, "parent": "", "ambientocclusion": True, "front_gui_light": False,
        "visible_box": [1, 1, 0], "variable_placeholders": "", "variable_placeholder_buttons": [],
        "unhandled_root_fields": {}, "resolution": {"width": SIZE, "height": SIZE},
        "elements": elements, "outliner": [e["uuid"] for e in elements],
        "textures": [{
            "path": "", "name": f"{name}.png", "folder": "item", "namespace": NAMESPACE, "id": "0",
            "width": SIZE, "height": SIZE, "uv_width": SIZE, "uv_height": SIZE, "particle": True,
            "render_mode": "default", "render_sides": "auto", "frame_time": 1, "frame_order_type": "loop",
            "frame_order": "", "frame_interpolate": False, "visible": True, "internal": True, "saved": True,
            "uuid": uid("texture"),
            "relative_path": f"../../neoforge/src/main/resources/assets/{NAMESPACE}/textures/item/{name}.png",
            "source": "data:image/png;base64," + base64.b64encode(png_bytes).decode("ascii"),
        }],
        "display": display,
    }


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")


def check(name, cubes):
    assert len(cubes) <= 40, name
    for c in cubes:
        for i in range(3):
            assert -16 <= c.frm[i] < c.to[i] <= 32, (name, c.name)


def main():
    for name, spec in ITEMS.items():
        cubes = spec["cubes"]()
        check(name, cubes)
        png_bytes = texture(spec["accent"])
        tex_path = ASSETS / "textures/item" / f"{name}.png"
        tex_path.parent.mkdir(parents=True, exist_ok=True)
        tex_path.write_bytes(png_bytes)
        overrides = None
        if spec["kind"] == "shield":
            display = shield_display(cubes, SHIELD)
            blocking = {"parent": f"{NAMESPACE}:item/{name}",
                        "display": shield_display(cubes, SHIELD_BLOCKING)}
            write_json(ASSETS / "models/item" / f"{name}_blocking.json", blocking)
            overrides = [{"predicate": {"blocking": 1}, "model": f"{NAMESPACE}:item/{name}_blocking"}]
        elif spec["kind"] == "bow":
            display = bow_display(cubes, spec["grip"])
            overrides = []
            for pull_name, pull in (("pulling_0", None), ("pulling_1", 0.65), ("pulling_2", 0.9)):
                pulled = hunter_bow(pull_name)
                check(f"{name}_{pull_name}", pulled)
                write_json(ASSETS / "models/item" / f"{name}_{pull_name}.json",
                           model_json(name, pulled, display))
                predicate = {"pulling": 1} if pull is None else {"pulling": 1, "pull": pull}
                overrides.append({"predicate": predicate, "model": f"{NAMESPACE}:item/{name}_{pull_name}"})
        else:
            display = weapon_display(cubes, spec["grip"])
        write_json(ASSETS / "models/item" / f"{name}.json", model_json(name, cubes, display, overrides))
        write_json(ART / f"{name}.bbmodel", bbmodel(name, cubes, display, png_bytes))
        print(f"{name}: {len(cubes)} cubes, pointe {spec['tip']}")


if __name__ == "__main__":
    main()
