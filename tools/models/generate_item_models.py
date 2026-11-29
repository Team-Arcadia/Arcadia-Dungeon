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
SIZE = 32
CELL = 8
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


def bevel(base, x, y, seed, grain=0.05):
    c = shade(base, noise(x, y, seed) * grain * 2)
    if x == 0 or y == 0:
        c = shade(c, 0.22)
    elif x == CELL - 1 or y == CELL - 1:
        c = shade(c, -0.32)
    return c


def cell_pixel(material, accent, x, y):
    """Couleur du pixel (x, y) de la case d'un matériau, x et y de 0 à 7."""
    seed = MATERIALS.index(material) + 1
    if material == "ink":
        return bevel(INK, x, y, seed)
    if material == "ink_light":
        return bevel(INK_LIGHT, x, y, seed)
    if material == "steel":
        return bevel(STEEL, x, y, seed, 0.04)
    if material == "steel_dark":
        return bevel(STEEL_DARK, x, y, seed, 0.04)
    if material == "copper":
        return bevel(COPPER, x, y, seed, 0.07)
    if material == "copper_light":
        return bevel(COPPER_LIGHT, x, y, seed, 0.05)
    if material == "copper_dark":
        return bevel(COPPER_DARK, x, y, seed, 0.07)
    if material == "brass":
        return bevel(BRASS, x, y, seed, 0.06)
    if material == "wood":
        stripe = 0.10 if (x + (y // 3)) % 3 == 0 else 0.0
        return bevel(shade(WOOD, -stripe), x, y, seed, 0.04)
    if material == "leather":
        wrap = -0.25 if (x + y) % 4 == 0 else 0.0
        return bevel(shade(LEATHER, wrap), x, y, seed, 0.04)
    if material == "glass":
        sheen = 0.18 if x - y in (2, 3) else 0.0
        return bevel(shade(GLASS, sheen), x, y, seed, 0.03)
    if material == "accent":
        return bevel(accent, x, y, seed, 0.04)
    if material == "accent_dark":
        return bevel(shade(accent, -0.45), x, y, seed, 0.04)
    if material == "glow":
        r = math.hypot(x - 3.5, y - 3.5) / 4.95
        return mix(mix(accent, (255, 255, 255), 0.78), accent, min(1.0, r ** 1.3))
    if material == "rune":
        glyph = (x in (2, 5) and 1 <= y <= 6) or (y == 3 and 2 <= x <= 5) or (x, y) in ((3, 1), (4, 6))
        return mix(accent, (255, 255, 255), 0.35) if glyph else bevel(INK, x, y, seed)
    if material == "rivet":
        if 3 <= x <= 4 and 3 <= y <= 4:
            return mix(accent, (255, 255, 255), 0.5)
        return bevel(COPPER, x, y, seed, 0.06)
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
    ]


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
    ]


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
        e["faces"] = {f: {"uv": cell_uv(c.material, 0.5), "texture": "#0"} for f in FACES}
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
        else:
            display = weapon_display(cubes, spec["grip"])
        write_json(ASSETS / "models/item" / f"{name}.json", model_json(name, cubes, display, overrides))
        write_json(ART / f"{name}.bbmodel", bbmodel(name, cubes, display, png_bytes))
        print(f"{name}: {len(cubes)} cubes, pointe {spec['tip']}")


if __name__ == "__main__":
    main()
