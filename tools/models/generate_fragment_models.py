"""Génère la stèle et le pupitre des fragments de récit : textures PNG, modèles de bloc, état de bloc.

Bloc du mod arcadia_dungeon:fragment_stele, états facing (4) x style (stele, lectern) x lit (vrai, faux). Deux allures :
  stele    stèle de roche ardoise taillée, socle et chaperon, face gravée de rangées de signes, filon ambré incrusté
           qui luit doucement (éléments émissifs : neoforge_data block_light 15)
  lectern  pupitre de bronze patiné (pied, fût, collier) portant une tablette de roche gravée inclinée, filon ambré
Éteint (lit = false) : le filon est sombre, sans lumière propre (aperçus).

Sorties :
  textures  neoforge/src/main/resources/assets/arcadia_dungeon/textures/block/fragment_*.png
  modèles   neoforge/src/main/resources/assets/arcadia_dungeon/models/block/fragment_{stele,lectern}[_dim].json
  état      neoforge/src/main/resources/assets/arcadia_dungeon/blockstates/fragment_stele.json
  source    art/blockbench/fragment_stele.bbmodel (modèles de bloc, ouvrables dans Blockbench)

Usage : python tools/models/generate_fragment_models.py
"""
import json
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon"
TEX = ASSETS / "textures/block"
MODELS = ASSETS / "models/block"
STATES = ASSETS / "blockstates"
ART = ROOT / "art/blockbench"

SLATE = (0x2C, 0x2E, 0x33)
SLATE_HI = (0x3E, 0x41, 0x47)
SLATE_LO = (0x1C, 0x1D, 0x21)
AMBER = (0xFF, 0xB3, 0x47)
AMBER_HI = (0xFF, 0xE2, 0xB0)
AMBER_DIM = (0x6A, 0x46, 0x1E)
BRONZE = (0x8A, 0x5E, 0x34)
BRONZE_HI = (0xC8, 0x87, 0x4A)
BRONZE_LO = (0x4E, 0x33, 0x1C)
PATINA = (0x4F, 0x7F, 0x6E)


def clamp(c):
    return tuple(max(0, min(255, int(v))) for v in c)


def mix(a, b, t):
    return clamp(a[i] + (b[i] - a[i]) * t for i in range(3))


def stone(seed):
    """Roche ardoise : bruit doux, quelques fissures plus sombres, arêtes un peu plus claires."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            n = rnd.random()
            c = mix(SLATE_LO, SLATE_HI, 0.35 + 0.4 * n)
            if x in (0, 15) or y in (0, 15):
                c = mix(c, SLATE_HI, 0.35)
            img.putpixel((x, y), c + (255,))
    for _ in range(3):
        x, y = rnd.randrange(16), rnd.randrange(16)
        for _ in range(rnd.randrange(3, 7)):
            if 0 <= x < 16 and 0 <= y < 16:
                img.putpixel((x, y), SLATE_LO + (255,))
            x += rnd.choice((-1, 0, 1))
            y += 1
    return img


# Signes gravés : petits traits d'un pixel (creux sombres), deux colonnes de part et d'autre du filon.
GLYPHS = [
    [(0, 0), (1, 0), (2, 0), (0, 1), (2, 1)],
    [(0, 0), (0, 1), (1, 1), (2, 1), (0, 2)],
    [(1, 0), (0, 1), (2, 1), (1, 2)],
    [(0, 0), (2, 0), (1, 1), (1, 2)],
    [(0, 0), (1, 0), (2, 0), (1, 1), (0, 2), (1, 2), (2, 2)],
    [(0, 0), (0, 1), (0, 2), (1, 2), (2, 2), (2, 1)],
]
# Filon ambré qui fend la face de haut en bas (colonnes, de y = 2 à y = 13).
VEIN = [7, 7, 8, 8, 8, 7, 7, 7, 8, 8, 7, 7]


def glyph_face(lit, seed):
    """Face gravée : cadre creusé, deux colonnes de signes, filon ambré qui la fend ; quelques signes incrustés d'ambre."""
    img = stone(seed)
    rnd = random.Random(seed * 7 + 1)
    groove = mix(SLATE_LO, (0, 0, 0), 0.45) + (255,)
    lip = SLATE_HI + (255,)
    for i in range(1, 15):
        for x, y in ((i, 1), (i, 14), (1, i), (14, i)):
            img.putpixel((x, y), groove)
        img.putpixel((i, 2), lip) if 2 <= i <= 13 else None
    inlay = AMBER if lit else AMBER_DIM
    for row, y in enumerate((3, 7, 11)):
        for col, x in enumerate((3, 10)):
            shape = GLYPHS[(row * 2 + col + seed) % len(GLYPHS)]
            amber = (row + col) % 3 == 1
            for dx, dy in shape:
                img.putpixel((x + dx, y + dy), (mix(inlay, SLATE_LO, 0.2) + (255,)) if amber else groove)
    core = AMBER_HI if lit else (0x8A, 0x5C, 0x28)
    edge = AMBER if lit else AMBER_DIM
    for i, x in enumerate(VEIN):
        y = 2 + i
        img.putpixel((x, y), core + (255,))
        side = x + 1 if i % 3 else x - 1
        img.putpixel((side, y), mix(edge, SLATE_LO, 0.3 * rnd.random()) + (255,))
    return img


def glyphs():
    """Signes seuls (fond transparent), posés en plaque lumineuse sur la face gravée allumée."""
    face = glyph_face(True, 5)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            r, g, b, a = face.getpixel((x, y))
            if r > 140 and g > 80 and r > b + 60:
                img.putpixel((x, y), (r, g, b, 255))
    return img


def vein(lit):
    """Filon ambré : cœur clair, bords ambrés, éclats ; éteint : brun sombre."""
    img = Image.new("RGBA", (16, 16))
    rnd = random.Random(11)
    for y in range(16):
        for x in range(16):
            d = abs(x - 7.5) / 7.5
            if lit:
                c = mix(AMBER_HI, AMBER, d)
                if rnd.random() < 0.12:
                    c = AMBER_HI
            else:
                c = mix((0x8A, 0x5C, 0x28), AMBER_DIM, d)
            img.putpixel((x, y), c + (255,))
    return img


def bronze(seed):
    """Bronze patiné : dégradé chaud, taches vert-de-gris, rivets clairs."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = mix(BRONZE_LO, BRONZE_HI, 0.3 + 0.45 * rnd.random() + 0.15 * (1 - y / 15))
            if rnd.random() < 0.1:
                c = mix(c, PATINA, 0.6)
            img.putpixel((x, y), c + (255,))
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        img.putpixel((x, y), BRONZE_HI + (255,))
    return img


def tex(name):
    return f"arcadia_dungeon:block/{name}"


def faces(texture, uv=None, front=None):
    out = {}
    for f in ("north", "south", "east", "west", "up", "down"):
        out[f] = {"texture": "#" + (front if front and f == "north" else texture)}
        if uv:
            out[f]["uv"] = uv
    return out


def box(frm, to, texture, front=None, glow=False, rotation=None):
    e = {"from": frm, "to": to, "faces": faces(texture, front=front)}
    if front:
        e["faces"]["north"]["uv"] = [0, 0, 16, 16]
    if glow:
        e["shade"] = False
        e["neoforge_data"] = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
    if rotation:
        e["rotation"] = rotation
    return e


def stele_model(lit):
    v = "vein" if lit else "vein_dim"
    face = "face" if lit else "face_dim"
    elements = [
        box([1, 0, 3], [15, 2, 13], "stone"),
        box([2, 2, 4.5], [14, 3, 11.5], "stone"),
        box([2.5, 3, 5], [13.5, 14.5, 11], "stone", front=face),
        box([1.5, 14.5, 4], [14.5, 16, 12], "stone"),
        # filon ambré incrusté : bande montante au dos et deux éclats sur les flancs du chaperon
        box([7, 3.5, 10.9], [9, 14, 11.2], v, glow=lit),
        box([1.3, 14.8, 7], [1.6, 15.7, 9], v, glow=lit),
        box([14.4, 14.8, 7], [14.7, 15.7, 9], v, glow=lit),
        box([6, 2.1, 4.3], [10, 2.6, 4.6], v, glow=lit),
    ]
    if lit:
        elements.append({"from": [2.5, 3, 4.95], "to": [13.5, 14.5, 4.97], "shade": False,
                         "neoforge_data": {"block_light": 15, "sky_light": 15, "ambient_occlusion": False},
                         "faces": {"north": {"texture": "#glyphs", "uv": [0, 0, 16, 16]}}})
    return {"parent": "block/block", "ambientocclusion": False,
            "textures": {"particle": tex("fragment_stone"), "stone": tex("fragment_stone"),
                         "face": tex("fragment_face"), "face_dim": tex("fragment_face_dim"),
                         "vein": tex("fragment_vein"), "vein_dim": tex("fragment_vein_dim"), "glyphs": tex("fragment_glyphs")},
            "render_type": "minecraft:cutout", "elements": elements}


def lectern_model(lit):
    v = "vein" if lit else "vein_dim"
    face = "face" if lit else "face_dim"
    tilt = {"origin": [8, 13, 8], "axis": "x", "angle": 22.5}
    elements = [
        box([3, 0, 3], [13, 1.5, 13], "bronze"),
        box([4.5, 1.5, 4.5], [11.5, 3, 11.5], "bronze"),
        box([6.5, 3, 6.5], [9.5, 10.5, 9.5], "bronze"),
        box([5.5, 10.5, 5.5], [10.5, 12, 10.5], "bronze"),
        box([3, 12, 3], [13, 13.2, 13], "bronze", rotation=tilt),
        box([3.5, 13.2, 3.5], [12.5, 14.3, 12.5], "stone", rotation=tilt),
        {"from": [3.5, 14.3, 3.5], "to": [12.5, 14.35, 12.5], "rotation": tilt,
         "faces": {"up": {"texture": "#" + face, "uv": [0, 0, 16, 16]},
                   "down": {"texture": "#" + face, "uv": [0, 0, 16, 16]}}},
        box([3, 13.2, 2.4], [13, 14.6, 3.2], "bronze", rotation=tilt),
        box([7.4, 4, 9.45], [8.6, 10, 9.7], v, glow=lit),
        box([5.3, 10.9, 7.5], [5.6, 11.6, 8.5], v, glow=lit),
        box([10.4, 10.9, 7.5], [10.7, 11.6, 8.5], v, glow=lit),
    ]
    if lit:
        elements.append({"from": [3.5, 14.36, 3.5], "to": [12.5, 14.38, 12.5], "rotation": tilt, "shade": False,
                         "neoforge_data": {"block_light": 15, "sky_light": 15, "ambient_occlusion": False},
                         "faces": {"up": {"texture": "#glyphs", "uv": [0, 0, 16, 16]}}})
    return {"parent": "block/block", "ambientocclusion": False,
            "textures": {"particle": tex("fragment_bronze"), "stone": tex("fragment_stone"),
                         "bronze": tex("fragment_bronze"), "face": tex("fragment_face"),
                         "face_dim": tex("fragment_face_dim"), "vein": tex("fragment_vein"),
                         "vein_dim": tex("fragment_vein_dim"), "glyphs": tex("fragment_glyphs")},
            "render_type": "minecraft:cutout", "elements": elements}


def blockstate():
    variants = {}
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for style in ("stele", "lectern"):
            for lit in ("true", "false"):
                model = f"arcadia_dungeon:block/fragment_{style}" + ("" if lit == "true" else "_dim")
                v = {"model": model}
                if y:
                    v["y"] = y
                variants[f"facing={facing},lit={lit},style={style}"] = v
    return {"variants": variants}


def bbmodel(models):
    """Source Blockbench : les modèles de bloc côte à côte (format java_block)."""
    elements = []
    for i, (name, model) in enumerate(models):
        for e in model["elements"]:
            el = {"name": name, "from": [e["from"][0] + 20 * i, e["from"][1], e["from"][2]],
                  "to": [e["to"][0] + 20 * i, e["to"][1], e["to"][2]], "faces": {}}
            if "rotation" in e:
                r = e["rotation"]
                el["rotation"] = [r["angle"], 0, 0]
                el["origin"] = [r["origin"][0] + 20 * i, r["origin"][1], r["origin"][2]]
            elements.append(el)
    return {"meta": {"format_version": "4.5", "model_format": "java_block", "box_uv": False},
            "name": "fragment_stele", "resolution": {"width": 16, "height": 16}, "elements": elements}


def main():
    TEX.mkdir(parents=True, exist_ok=True)
    MODELS.mkdir(parents=True, exist_ok=True)
    STATES.mkdir(parents=True, exist_ok=True)
    ART.mkdir(parents=True, exist_ok=True)
    stone(3).save(TEX / "fragment_stone.png")
    glyph_face(True, 5).save(TEX / "fragment_face.png")
    glyph_face(False, 5).save(TEX / "fragment_face_dim.png")
    glyphs().save(TEX / "fragment_glyphs.png")
    vein(True).save(TEX / "fragment_vein.png")
    vein(False).save(TEX / "fragment_vein_dim.png")
    bronze(9).save(TEX / "fragment_bronze.png")
    models = []
    for name, model in (("fragment_stele", stele_model(True)), ("fragment_stele_dim", stele_model(False)),
                        ("fragment_lectern", lectern_model(True)), ("fragment_lectern_dim", lectern_model(False))):
        (MODELS / f"{name}.json").write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")
        models.append((name, model))
    (STATES / "fragment_stele.json").write_text(json.dumps(blockstate(), indent=2) + "\n", encoding="utf-8")
    (ART / "fragment_stele.bbmodel").write_text(json.dumps(bbmodel(models), indent=1) + "\n", encoding="utf-8")
    print("fragment : 7 textures, 4 modèles, 1 état de bloc, 1 source")


if __name__ == "__main__":
    main()
