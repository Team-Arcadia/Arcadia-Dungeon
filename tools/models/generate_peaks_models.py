"""Génère les gardiens des cimes : textures PNG, sources Blockbench (.bbmodel), géométries Java.

Réutilise generate_enemy_models (pack box UV, PNG, Java, bbmodel) et entity_paint ; ajoute les matières du donjon
(roches, bronze, vert-de-gris, étoffes) et un peintre de roche : strates, fissures sombres, éclats clairs aux arêtes,
givre et lichen sur les dessus. Motifs propres : « veins » (filon ambré qui serpente dans la pierre), « carved »
(gravure géométrique en creux), « heraldry » (bande et chevron sur étoffe), « tatter » (bas d'étoffe déchiré),
« strata » (lits de roche accentués). Formes dans peaks_shapes.py. Déterministe.

Usage : python tools/models/generate_peaks_models.py
"""
import json
import math

import entity_paint
import generate_enemy_models as gem
from generate_item_models import mix, noise, shade
from peaks_shapes import banner, bulwark, captain, champion, golem, hound, pikeman, squire

AMBER = (0xFF, 0xB0, 0x4A)
AMBER_HOT = (0xFF, 0xC8, 0x70)
WHITE = (255, 255, 255)
SHADOW = (0x0E, 0x0C, 0x12)
FROST = (0xD8, 0xE2, 0xEA)
LICHEN = (0x7E, 0x8C, 0x6A)

ROCK = {"slate": (0x55, 0x5C, 0x68), "slate_dark": (0x36, 0x3B, 0x45), "basalt": (0x2B, 0x2C, 0x33),
        "tuff": (0x86, 0x7E, 0x70), "tuff_light": (0xA8, 0xA0, 0x8E)}
METALS = {"bronze": (0xA6, 0x70, 0x38), "bronze_dark": (0x6A, 0x46, 0x26), "bronze_light": (0xC8, 0x92, 0x52),
          "verdigris": (0x4E, 0x96, 0x80)}
CLOTH = {"banner_red": (0x76, 0x1C, 0x22), "banner_ochre": (0xB8, 0x80, 0x2C)}
OTHER = {"ashwood": (0x58, 0x40, 0x30)}

entity_paint.BASES.update(ROCK)
entity_paint.BASES.update(METALS)
entity_paint.BASES.update(CLOTH)
entity_paint.BASES.update(OTHER)
entity_paint.METAL.update(METALS)
entity_paint.COPPERY.update({"bronze", "bronze_dark", "bronze_light"})
_kind = entity_paint.kind


def kind(material):
    if material in CLOTH:
        return "cloth"
    if material in ROCK:
        return "stone"
    if material == "ashwood":
        return "wood"
    return _kind(material)


entity_paint.kind = kind

MODELS = [
    # id, classe Java, modèle, taille de texture, lueur, boîte (largeur, hauteur)
    ("peaks_squire", "PeaksSquireGeometry", squire, 128, AMBER, (0.7, 2.0)),
    ("peaks_bulwark", "PeaksBulwarkGeometry", bulwark, 128, AMBER, (0.9, 2.1)),
    ("peaks_pikeman", "PeaksPikemanGeometry", pikeman, 128, AMBER, (0.6, 2.1)),
    ("peaks_hound", "PeaksHoundGeometry", hound, 128, AMBER, (0.9, 1.0)),
    ("peaks_golem", "PeaksGolemGeometry", golem, 256, AMBER, (1.6, 2.9)),
    ("peaks_captain", "PeaksCaptainGeometry", captain, 128, AMBER, (0.8, 2.4)),
    ("peaks_banner", "PeaksBannerGeometry", banner, 128, AMBER, (0.6, 3.0)),
    ("peaks_champion", "PeaksChampionGeometry", champion, 256, AMBER_HOT, (1.5, 3.6)),
]


# ---------------------------------------------------------------- peinture

def lit(c, f):
    return mix(c, WHITE, f) if f > 0 else mix(c, SHADOW, -f)


def crack_at(y, w, seed):
    """Colonne de la fissure à la ligne y (chemin brisé déterministe)."""
    x0 = int((noise(seed, 3, 91) + 0.5) * (w - 2)) + 1
    drift = 0
    for i in range(y):
        drift += 1 if noise(i, seed, 17) > 0.15 else (-1 if noise(i, seed, 17) < -0.25 else 0)
    return x0 + drift


def rock(material, face, x, y, w, h, seed):
    base = ROCK[material]
    side = face not in ("up", "down")
    n = noise(x, y, seed)
    blot = noise(x // 2, y // 3, seed + 11)
    t = y / max(1, h - 1)
    c = lit(base, n * 0.08 + blot * 0.06)
    if side:
        band = y + (1 if noise(x // 3, 0, seed + 3) > 0.2 else 0)
        if band % 4 == 0 and y > 0:
            c = lit(c, -0.12)
        elif band % 4 == 1:
            c = lit(c, 0.04)
    # lumière venue du haut
    if face == "up":
        c = lit(c, 0.14)
    elif face == "down":
        c = lit(c, -0.45)
    else:
        c = lit(c, 0.08 - 0.30 * t)
    # fissure
    if side and w >= 4 and h >= 5 and noise(seed, w, h) > -0.1:
        top = int((noise(seed, 1, 5) + 0.5) * h * 0.4)
        if y >= top:
            cx = crack_at(y - top, w, seed)
            if x == cx:
                return lit(c, -0.5)
            if x == cx + 1:
                c = lit(c, 0.10)
    # éclats et arêtes
    if w >= 2 and h >= 2:
        if x == 0 or y == 0:
            c = lit(c, 0.22 if n > 0.2 else 0.09)
        elif x == w - 1 or y == h - 1:
            c = lit(c, -0.22)
        if (x in (0, w - 1)) and (y in (0, h - 1)) and side:
            c = lit(c, -0.3)
    # givre et lichen sur le haut
    if face == "up" and blot > 0.18:
        c = mix(c, FROST if n > 0 else LICHEN, 0.28)
    elif side and y == 0 and n > 0.28:
        c = mix(c, FROST, 0.3)
    return c


def veins(c, face, x, y, w, h, seed, accent):
    side = face not in ("up", "down")
    if not side:
        return mix(accent, WHITE, 0.3) if noise(x, y, seed + 41) > 0.42 else c
    if w < 3:
        return c
    vx = w * 0.5 + w * 0.3 * math.sin(y * 0.75 + seed * 1.3)
    d = abs(x + 0.5 - vx)
    if d < 0.6:
        return mix(accent, WHITE, 0.35)
    if d < 1.5:
        return mix(c, accent, 0.45)
    if h >= 6 and y % 5 == 2 and abs(x + 0.5 - (vx + 2)) < 1.2:
        return mix(c, accent, 0.55)
    if d < 2.5:
        return mix(c, mix(accent, SHADOW, 0.5), 0.2)
    return c


def carved(c, face, x, y, w, h):
    if face in ("up", "down") or w < 4 or h < 4:
        return c
    inner = 1 <= x <= w - 2 and 1 <= y <= h - 2
    if inner and (x in (1, w - 2) or y in (1, h - 2)):
        return lit(c, -0.32)
    if inner and (x == 2 and y >= 2 or y == 2 and x >= 2) and x < w - 2 and y < h - 2:
        return lit(c, 0.12)
    if w >= 6 and h >= 6:
        cx, cy = (w - 1) / 2, (h - 1) / 2
        r = min(w, h) / 2 - 2.5
        if abs(abs(x - cx) + abs(y - cy) - r) < 0.5:
            return lit(c, -0.28)
    return c


def strata(c, face, x, y, w, h, seed):
    if face in ("up", "down"):
        return c
    off = 1 if noise(x // 4, 1, seed + 7) > 0 else 0
    if (y + off) % 3 == 0 and y > 0:
        return lit(c, -0.16)
    return c


def heraldry(c, material, face, x, y, w, h, chevron_only=False):
    """Bande verticale et chevron de la couleur opposée ; « chevron » : chevron seul, sans galon ni ourlet."""
    if face in ("up", "down") or w < 3:
        return c
    other = CLOTH["banner_ochre"] if material == "banner_red" else CLOTH["banner_red"]
    other = lit(other, 0.06 - 0.25 * y / max(1, h - 1))
    cx = (w - 1) / 2
    if chevron_only:
        cy = 1 + abs(x - cx) * 0.6
        if 0 <= y - cy < 1.6:
            return other
        if 1.6 <= y - cy < 2.4:
            return lit(c, -0.2)
        return c
    if y == 0:
        return shade(METALS["bronze"], 0.1)
    if y == h - 1:
        return lit(c, -0.35)
    band = max(1, w // 5)
    if abs(x - cx) < band / 2 + 0.01 and y < h * 0.55:
        return other
    if h >= 5:
        cy = h * 0.55 + abs(x - cx) * 0.7 - 1
        if 0 <= y - cy < 1.6:
            return other
        if 1.6 <= y - cy < 2.4:
            return lit(c, -0.2)
    return c


def tatter(c, face, x, y, w, h, seed):
    if face in ("up", "down"):
        return c
    depth = int((noise(x, 0, seed + 23) + 0.5) * 4)
    if y >= h - depth:
        return lit(c, -0.62)
    if y == h - depth - 1:
        return lit(c, 0.12)
    if x % 4 == 2 and y > h // 3:
        return lit(c, -0.1)
    return c


def face_pixel(material, deco, face, x, y, w, h, seed, accent):
    if entity_paint.is_glow(material):
        return entity_paint.paint(material, deco, face, x, y, w, h, seed, accent)
    mine = deco in ("veins", "carved", "heraldry", "chevron", "tatter", "strata")
    if material in ROCK:
        c = rock(material, face, x, y, w, h, seed)
        if not mine and deco is not None:
            side = face not in ("up", "down")
            return entity_paint.decorate(c, ROCK[material], "stone", material, deco, face, side, x, y, w, h,
                                         noise(x, y, seed), accent)
    else:
        c = entity_paint.paint(material, None if mine else deco, face, x, y, w, h, seed, accent)
    if deco == "veins":
        return veins(c, face, x, y, w, h, seed, accent)
    if deco == "carved":
        return carved(c, face, x, y, w, h)
    if deco == "strata":
        return strata(c, face, x, y, w, h, seed)
    if deco == "heraldry":
        return heraldry(c, material, face, x, y, w, h)
    if deco == "chevron":
        return heraldry(c, material, face, x, y, w, h, True)
    if deco == "tatter":
        return tatter(c, face, x, y, w, h, seed)
    return c


gem.face_pixel = face_pixel


# ---------------------------------------------------------------- sorties

def build(model_id, cls, make, tex, accent, box):
    root = make()
    names = [b.name for b in root.walk()]
    assert len(names) == len(set(names)), f"{model_id} : noms d'os en double"
    for required in ("root", "body", "head"):
        assert required in names, f"{model_id} : os {required} absent"
    for bone in root.walk():
        assert not bone.glow or all(entity_paint.is_glow(b.material) for b in bone.boxes), bone.name
        assert bone.glow or not any(entity_paint.is_glow(b.material) for b in bone.boxes), bone.name
    png_bytes = gem.texture(root, tex, accent)
    java = gem.java(model_id, cls, root, tex).replace("generate_enemy_models.py", "generate_peaks_models.py")
    return root, png_bytes, java, gem.bbmodel(model_id, cls, root, png_bytes, tex, box)


def main():
    gem.JAVA_DIR.mkdir(parents=True, exist_ok=True)
    gem.ART.mkdir(parents=True, exist_ok=True)
    (gem.ASSETS / "textures/entity").mkdir(parents=True, exist_ok=True)
    for model_id, cls, make, tex, accent, box in MODELS:
        root, png_bytes, java, bb = build(model_id, cls, make, tex, accent, box)
        (gem.ASSETS / f"textures/entity/{model_id}.png").write_bytes(png_bytes)
        (gem.JAVA_DIR / f"{cls}.java").write_text(java, encoding="utf-8", newline="\n")
        (gem.ART / f"{model_id}.bbmodel").write_text(json.dumps(bb, indent=2, ensure_ascii=False) + "\n",
                                                     encoding="utf-8", newline="\n")
        boxes = sum(len(b.boxes) for b in root.walk())
        print(f"{model_id}: {sum(1 for _ in root.walk())} os, {boxes} cubes, texture {tex}x{tex}")


if __name__ == "__main__":
    main()
