"""Peinture des textures box UV des entités (ennemis, personnages, familier, pièges) : DA « Magie et mécanique ».

Chaque face de cube est peinte pixel par pixel, sans aléa (bruit haché) :
  - lumière venue du haut : dégradé vertical sur les côtés, dessus éclairé, dessous dans l'ombre, pied des faces assombri ;
  - métaux : biseau clair et ombre d'arête, brossage horizontal, reflet en biais, éraflures claires aux arêtes,
    vert-de-gris et crasse dans le bas des pièces de cuivre ;
  - étoffes : trame, plis verticaux, ourlet sombre ; cuir : grain et coutures ; peau : modelé doux ;
  - lueurs (passe émissive) : cœur presque blanc, teinte, bord sombre qui disparaît au rendu additif, arêtes de facettes ;
  - motifs (deco) : rivets en relief, plaques rivetées, évents, engrenage peint, grille, fil de lame, filigrane, runes,
    cadran, écailles, plis de robe brodés, sangles et boucles.

Les matières se lisent dans BASES ; les lueurs dans GLOWS (« glow » prend la lueur du modèle).
"""
import math

from generate_item_models import (BRASS, COPPER, COPPER_DARK, COPPER_LIGHT, GLASS, INK, INK_LIGHT, LEATHER, STEEL,
                                  STEEL_DARK, WOOD, mix, noise, shade)

PATINA = (0x3F, 0x8E, 0x7C)
WHITE = (255, 255, 255)
STITCH = (0xC8, 0xB0, 0x8A)
WARM_HI = (0xFF, 0xEC, 0xC4)
SHADOW = (0x12, 0x0E, 0x16)

BASES = {
    "ink": INK, "ink_light": INK_LIGHT, "steel": STEEL, "steel_dark": STEEL_DARK, "copper": COPPER,
    "copper_light": COPPER_LIGHT, "copper_dark": COPPER_DARK, "brass": BRASS, "glass": GLASS, "leather": LEATHER,
    "wood": WOOD, "patina": (0x4A, 0x8A, 0x78), "gold": (0xE8, 0xC0, 0x5C), "iron": (0x5E, 0x64, 0x70),
    "bone": (0xD8, 0xCC, 0xB0), "skin": (0xC8, 0x94, 0x74), "beard": (0xD6, 0xD2, 0xC8), "hair": (0x2C, 0x24, 0x22),
    "cloth_teal": (0x1F, 0x5C, 0x5E), "cloth_wine": (0x5E, 0x24, 0x30), "cloth_blue": (0x24, 0x38, 0x6C),
    "cloth_violet": (0x3A, 0x24, 0x5E), "cloth_red": (0x7A, 0x22, 0x22), "parchment": (0xD9, 0xC8, 0x9C),
    "fur": (0x6A, 0x52, 0x3E),
}
GLOWS = {"glow_gold": (0xF2, 0xB5, 0x44), "glow_blue": (0x6F, 0xA8, 0xFF), "glow_green": (0x5C, 0xF2, 0xB0),
         "glow_coral": (0xFF, 0x7A, 0x6B), "glow_violet": (0xB4, 0x7C, 0xFF), "glow_amber": (0xFF, 0xB0, 0x4A),
         "glow_cyan": (0x7F, 0xE0, 0xFF), "glow_red": (0xFF, 0x5A, 0x36), "glow_white": (0xFF, 0xF4, 0xE0)}

METAL = {"steel", "steel_dark", "copper", "copper_light", "copper_dark", "brass", "gold", "iron", "patina"}
COPPERY = {"copper", "copper_light", "copper_dark", "brass", "gold"}


def is_glow(material):
    return material == "glow" or material in GLOWS


def kind(material):
    if material in METAL:
        return "metal"
    if material.startswith("cloth") or material in ("ink", "ink_light"):
        return "cloth"
    if material in ("leather", "wood"):
        return material
    if material in ("fur", "hair", "beard"):
        return "hair"
    return material


def glow_pixel(color, deco, x, y, w, h):
    """Cristal ou lueur : cœur blanc, teinte, bord sombre (invisible en additif), facettes claires."""
    if w <= 2 and h <= 2:
        return mix(color, WHITE, 0.3 if (x + y) % 2 == 0 else 0.12)
    if w == 1 or h == 1:
        t = abs((x if w > 1 else y) + 0.5 - (w if w > 1 else h) / 2) / max(1, (w if w > 1 else h) / 2)
        return mix(mix(color, WHITE, 0.6), color, min(1.0, t ** 1.4))
    r = math.hypot((x + 0.5 - w / 2) / (w / 2), (y + 0.5 - h / 2) / (h / 2)) / 1.42
    c = mix(mix(color, WHITE, 0.82), color, min(1.0, (r * 1.15) ** 1.2))
    if w >= 3 and h >= 3:
        if deco == "facets" and (x == y or x == w - 1 - y):
            return mix(c, WHITE, 0.35)
        if x in (0, w - 1) or y in (0, h - 1):
            c = shade(c, -0.25)
    if deco == "rune" and w >= 4 and h >= 4:
        on = (x in (1, w - 2) and 1 <= y <= h - 2) or (y == h // 2 and 1 <= x <= w - 2)
        return mix(color, WHITE, 0.6) if on else shade(color, -0.55)
    return c


def gear_mask(x, y, w, h):
    """Engrenage peint sur une face : 1 dent ou jante, 2 moyeu, 0 vide (fond)."""
    cx, cy = w / 2, h / 2
    dx, dy = x + 0.5 - cx, y + 0.5 - cy
    r = math.hypot(dx / (w / 2), dy / (h / 2))
    a = math.atan2(dy, dx)
    teeth = 8 if min(w, h) < 12 else 12
    tooth = math.cos(a * teeth) > 0.2
    if r < 0.28:
        return 2
    if 0.55 < r < 0.78 or (0.78 <= r < 0.98 and tooth):
        return 1
    if r < 0.55 and (abs(dx) < 0.7 or abs(dy) < 0.7):
        return 1
    return 0


def paint(material, deco, face, x, y, w, h, seed, accent):
    if is_glow(material):
        return glow_pixel(accent if material == "glow" else GLOWS[material], deco, x, y, w, h)
    base = BASES[material]
    k = kind(material)
    side = face not in ("up", "down")
    n = noise(x, y, seed)
    blot = noise(x // 2, y // 2, seed + 11)
    t = y / max(1, h - 1)
    c = base

    hi = WARM_HI if material in COPPERY else WHITE

    def lit(col, f):
        return mix(col, hi, f) if f > 0 else mix(col, SHADOW, -f)

    # matière
    if k == "metal":
        c = lit(c, n * 0.05 + noise(0, y, seed + 5) * 0.07)
    elif k == "cloth":
        c = lit(c, n * 0.06 + (0.025 if (x + y) % 2 == 0 else -0.025))
        if side and h >= 4:
            c = lit(c, 0.09 * math.sin((x + 0.5) * 2.1 + seed))
    elif k == "leather":
        c = lit(c, n * 0.12 + blot * 0.07)
    elif k == "wood":
        c = lit(c, (0.10 if (x * 2 + y // 3 + seed) % 5 == 0 else 0) - 0.05 + n * 0.06)
    elif k == "hair":
        c = lit(c, -0.14 if (x * 3 + y + seed) % 4 == 0 else 0.05 + n * 0.05)
    else:
        c = lit(c, n * 0.04)

    # lumière venue du haut
    if face == "up":
        c = lit(c, 0.10)
    elif face == "down":
        c = lit(c, -0.42)
    elif side:
        c = lit(c, 0.08 - 0.30 * t)
        if h >= 4 and y == h - 1:
            c = lit(c, -0.12)

    # arêtes, reflets, usure
    if w >= 2 and h >= 2:
        if x == 0 or y == 0:
            c = lit(c, 0.16 if k == "metal" else 0.07)
            if k == "metal" and n > 0.36:
                c = lit(c, 0.18)
        elif x == w - 1 or y == h - 1:
            c = lit(c, -0.28 if k == "metal" else -0.16)
    if k == "metal" and side and w >= 3 and h >= 3:
        d = x - w * 0.25 - y * 0.6
        if abs(d) < 0.6:
            c = lit(c, 0.16)
        elif abs(d) < 1.6:
            c = lit(c, 0.06)
    if material in COPPERY and side and h >= 5 and t > 0.6 and blot > 0.34:
        c = mix(c, PATINA, 0.30 if material != "brass" else 0.15)
    if k == "metal" and blot < -0.42 and not (x == 0 or y == 0):
        c = lit(c, -0.12)

    return decorate(c, base, k, material, deco, face, side, x, y, w, h, n, accent)


def rivet(c, x, y, at):
    """Rivet de deux pixels : tête claire, ombre portée en bas à droite."""
    for rx, ry in at:
        if (x, y) == (rx, ry):
            return mix(BRASS, WHITE, 0.45)
        if (x, y) == (rx + 1, ry + 1) or (x, y) == (rx, ry + 1):
            return shade(c, -0.35)
    return None


def decorate(c, base, k, material, deco, face, side, x, y, w, h, n, accent):
    if deco is None:
        return c
    if deco in ("rivets", "knuckles") and side and w >= 3 and h >= 3:
        spots = [(1, 1), (w - 2, 1), (1, h - 3), (w - 2, h - 3)]
        if w >= 8:
            spots += [(i, 1) for i in range(4, w - 3, 3)]
        if deco == "knuckles":
            spots += [(i, 1) for i in range(1, w - 1, 2)]
        r = rivet(c, x, y, spots)
        if r is not None:
            return r
    if deco == "plates" and side and h >= 3:
        if y > 0 and y % 4 == 0:
            return shade(c, -0.40)
        if y % 4 == 1 and y > 0:
            r = rivet(c, x, y, [(1, y), (w - 2, y)]) if w >= 5 else None
            return r or shade(c, 0.16)
    if deco == "vents" and side and 1 <= x <= w - 2 and 0 < y < h - 1:
        if y % 2 == 1:
            return shade(INK, -0.25 + 0.12 * (x / max(1, w)))
        return shade(c, 0.12)
    if deco == "teeth":
        if w >= 5 and h >= 5:
            m = gear_mask(x, y, w, h)
            if m == 2:
                return shade(BRASS, 0.25) if (x + y) % 2 else shade(COPPER_DARK, -0.1)
            if m == 1:
                return shade(mix(c, BRASS, 0.5), 0.12)
            return shade(c, -0.28)
        if (x + y) % 3 == 0:
            return shade(c, 0.2)
    if deco == "disc" and side:
        dx, dy = x + 0.5 - w / 2, y + 0.5 - h / 2
        r = math.hypot(dx, dy) / (min(w, h) / 2)
        if r < 0.3:
            return shade(BRASS, 0.2) if r < 0.15 else shade(c, -0.35)
        if 0.62 < r < 0.78:
            return shade(c, -0.3)
        if (abs(dx) < 0.6 or abs(dy) < 0.6) and r < 0.62:
            return shade(c, 0.18)
        return shade(c, 0.06 * (1 - r))
    if deco == "grille" and side and (x % 2 == 0 or y % 2 == 0):
        return shade(mix(INK, accent, 0.3), -0.05 - 0.2 * (y / max(1, h)))
    if deco == "edge" and side:
        if y == 0:
            return mix(c, WHITE, 0.55)
        if y == 1 and h >= 3:
            return mix(c, WHITE, 0.2)
        if h >= 4 and y == h // 2:
            return shade(c, -0.22)
    if deco == "helm":
        if face == "north" and h >= 5 and y in (h // 2 - 1, h // 2) and 0 < x < w - 1:
            return shade(INK, -0.3) if y == h // 2 - 1 else shade(INK, -0.1)
        if side and w >= 5 and x == w // 2 and y < h // 2 - 1:
            return shade(c, 0.25)
    if deco == "hood":
        return shade(c, -0.18 * (1 - y / max(1, h - 1)) if face != "north" else -0.45)
    if deco == "void":
        return shade(INK, -0.55 + 0.1 * (y / max(1, h)))
    if deco == "mask" and face == "north" and h >= 4:
        if y in (h // 2 - 1, h // 2) and (x in (1, 2) or x in (w - 3, w - 2)):
            return shade(INK, -0.45)
        if x == w // 2 and y > h // 2:
            return shade(c, -0.25)
        if y == h - 1 and x % 2 == 0:
            return shade(c, -0.3)
    if deco == "robe" and side:
        if x % 3 == 1:
            c = shade(c, -0.12)
        if y >= h - 1:
            return COPPER_DARK
        if h >= 6 and y == h - 2:
            return mix(BRASS, WHITE, 0.2) if x % 2 == 0 else shade(BRASS, -0.2)
    if deco == "trim" and side:
        if y == 0 or y == h - 1:
            return shade(BRASS, -0.15)
        return mix(BRASS, WHITE, 0.25) if (x + y) % 2 == 0 else shade(BRASS, 0.0)
    if deco == "filigree" and side and w >= 3 and h >= 3:
        if (x + 2 * y) % 5 == 0 or (2 * x - y) % 7 == 0:
            return mix(BRASS, WHITE, 0.3)
    if deco == "runes" and side and w >= 3 and h >= 3:
        if (x % 3 == 1 and y % 4 != 3) or (y % 4 == 1 and x % 3 != 0):
            return mix(shade(c, -0.25), accent, 0.45)
    if deco == "gauge" and face in ("north", "south") and w == 3 and h == 3:
        if (x, y) == (1, 1):
            return (0xB0, 0x30, 0x20)
        return (0xEA, 0xE0, 0xC8) if (x == 1 or y == 1) else shade(BRASS, 0.15)
    if deco == "gauge" and face in ("north", "south") and w >= 4 and h >= 4:
        dx, dy = x + 0.5 - w / 2, y + 0.5 - h / 2
        r = math.hypot(dx, dy) / (min(w, h) / 2)
        if r > 0.95:
            return c
        if r > 0.75:
            return shade(BRASS, 0.15)
        if abs(dx + dy) < 0.6 and dy < 0:
            return (0xB0, 0x30, 0x20)
        return mix((0xEA, 0xE0, 0xC8), INK, 0.12 * r)
    if deco == "scales" and side:
        row = y // 2
        if (x + (row % 2) * 2) % 4 == 0 or y % 2 == 1 and (x + (row % 2) * 2) % 4 == 2:
            return shade(c, -0.25)
        if y % 2 == 0:
            return shade(c, 0.1)
    if deco == "straps" and side:
        if w >= 3 and abs((x - y) % max(1, w) - w // 2) == 0:
            return shade(LEATHER, 0.05)
        if w >= 3 and abs((x - y) % max(1, w) - w // 2) == 1:
            return shade(LEATHER, -0.2)
    if deco == "stitch" and side and w >= 4 and h >= 4:
        if (x in (1, w - 2) or y in (1, h - 2)) and (x + y) % 2 == 0 and 0 < x < w - 1 and 0 < y < h - 1:
            return mix(c, STITCH, 0.6)
    if deco == "bands" and side and y % 3 == 0:
        return shade(BRASS, 0.1 if y % 6 == 0 else -0.1)
    return c
