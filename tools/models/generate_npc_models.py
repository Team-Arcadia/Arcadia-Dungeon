"""Génère les personnages du lieu central : textures PNG, sources Blockbench (.bbmodel), géométries Java.

Même méthode et même format que tools/models/generate_enemy_models.py (arbre d'os et de cubes en coordonnées
Blockbench, box UV, os lumineux dessinés en passe émissive), avec des matières de plus (peau, barbe, étoffes) et des
lueurs de plusieurs couleurs (sceaux des classes). Déterministe.

  textures  neoforge/src/main/resources/assets/arcadia_dungeon/textures/entity/<id>.png
  géométrie neoforge/src/main/java/com/arcadia/dungeon/client/entity/npc/<Nom>Geometry.java
  sources   art/blockbench/<id>.bbmodel

Os lus par l'animation (client.entity.npc.NpcModel) : root, body, head, arm_r, arm_l, et selon le personnage
leg_r, leg_l, robe, weapon, orrery, sigils, sigil_guardian, sigil_mage, sigil_engineer, sigil_hunter, pack, lantern, scale.

DA « Magie et mécanique » : encre bleutée, cuivre, laiton, lueur chaude ; un visage lisible et des étoffes de couleur
pour qu'on ne les confonde pas avec les gardiens du sanctuaire.
Usage : python tools/models/generate_npc_models.py
"""
import json
from pathlib import Path

import generate_enemy_models as gem
from generate_enemy_models import Bone, Box, mirror
from generate_item_models import BRASS, mix, shade

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon"
JAVA_DIR = ROOT / "neoforge/src/main/java/com/arcadia/dungeon/client/entity/npc"
ART = ROOT / "art/blockbench"

gem.BASES.update({
    "skin": (0xC8, 0x94, 0x74), "beard": (0xD6, 0xD2, 0xC8), "hair": (0x2C, 0x24, 0x22),
    "cloth_teal": (0x1F, 0x5C, 0x5E), "cloth_wine": (0x5E, 0x24, 0x30), "cloth_blue": (0x24, 0x38, 0x6C),
    "parchment": (0xD9, 0xC8, 0x9C),
})
GLOWS = {"glow_gold": (0xF2, 0xB5, 0x44), "glow_blue": (0x6F, 0xA8, 0xFF), "glow_green": (0x5C, 0xF2, 0xB0),
         "glow_coral": (0xFF, 0x7A, 0x6B)}
WARM = (0xFF, 0xB8, 0x5A)
WHITE = (0xFF, 0xF4, 0xE0)
_face_pixel = gem.face_pixel


def face_pixel(material, deco, face, x, y, w, h, seed, accent):
    if material in GLOWS:
        return _face_pixel("glow", deco, face, x, y, w, h, seed, GLOWS[material])
    c = _face_pixel(material, deco if deco not in ("face", "beard", "brim") else None, face, x, y, w, h, seed, accent)
    if deco == "face" and face == "north" and w >= 6 and h >= 6:
        eyes = h // 2
        if y == eyes and x in (1, 2, w - 3, w - 2):
            return (0x1A, 0x1E, 0x2A) if x in (2, w - 3) else (0xF0, 0xEC, 0xE4)
        if y == eyes - 1 and x in (1, 2, w - 3, w - 2):
            return shade(gem.BASES["hair"], 0.1)
        if y == h - 2 and w // 2 - 1 <= x <= w // 2:
            return shade(c, -0.3)
        if y in (eyes + 1, eyes + 2) and x in (w // 2 - 1, w // 2):
            return shade(c, -0.12 if y == eyes + 2 else 0.08)
    if deco == "beard":
        return shade(c, -0.12 if (x * 3 + y) % 4 == 0 else 0.05)
    if deco == "brim" and face == "up":
        r = max(abs(x + 0.5 - w / 2) / (w / 2), abs(y + 0.5 - h / 2) / (h / 2))
        if r > 0.86:
            return shade(c, 0.2)
        if 0.55 < r < 0.62:
            return shade(BRASS, 0.05)
    return c


gem.face_pixel = face_pixel


# ---------------------------------------------------------------- modèles

def dungeon_master():
    sleeve_r = [Box("sleeve_r", [3.5, 11, -2], [6.5, 21, 2], "cloth_blue", "robe"),
                Box("cuff_r", [3.5, 11, -2.5], [6.5, 13, 2.5], "copper", "trim"),
                Box("hand_r", [4, 9, -1], [6, 11, 1], "skin")]
    core = Bone("orrery_core", (5, 29, 0), boxes=[Box("orrery_core", [4, 28, -1], [6, 30, 1], "glow")], glow=True)
    orrery = Bone("orrery", (5, 29.5, 0), boxes=[
        Box("ring_top", [2, 32, -0.5], [8, 33, 0.5], "brass", "edge"),
        Box("ring_bottom", [2, 26, -0.5], [8, 27, 0.5], "brass"),
        Box("ring_e", [8, 27, -0.5], [9, 32, 0.5], "brass"),
        Box("ring_w", [1, 27, -0.5], [2, 32, 0.5], "brass"),
        Box("ring_n", [4.5, 27, -3], [5.5, 32, -2], "copper_light"),
        Box("ring_s", [4.5, 27, 2], [5.5, 32, 3], "copper_light"),
    ], children=[core])
    staff = Bone("weapon", (5, 10, 0), boxes=[
        Box("shaft", [4.5, -2, -0.5], [5.5, 26, 0.5], "copper_dark", "edge"),
        Box("ferrule", [4, -2, -1], [6, 0, 1], "brass"),
        Box("collar", [4, 24, -1], [6, 26, 1], "brass", "rivets"),
    ], children=[orrery])
    book = Bone("book", (-5, 12, -2), boxes=[
        Box("book_cover", [-7, 10, -4], [-3, 15, -3], "copper_dark", "rivets"),
        Box("book_pages", [-6.5, 10.5, -3], [-3.5, 14.5, -2], "parchment"),
    ])
    sleeve_l = mirror(sleeve_r)
    monocle = Bone("monocle", (1.5, 25.5, -3.5), boxes=[Box("monocle", [1, 25, -4], [2, 26, -3], "glow")], glow=True)
    head = Bone("head", (0, 22, 0), boxes=[
        Box("face", [-3, 22, -3], [3, 29, 3], "skin", "face"),
        Box("beard", [-2.5, 18, -3.5], [2.5, 24, -2.5], "beard", "beard"),
        Box("hair_back", [-3, 23, 2.5], [3, 29, 3.5], "beard", "beard"),
        Box("circlet", [-3.5, 28, -3.5], [3.5, 29, 3.5], "brass", "trim"),
        Box("hood", [-3.5, 22, 1], [3.5, 30, 4], "cloth_blue", "hood"),
    ], children=[monocle])
    amulet = Bone("core", (0, 17.5, -3), boxes=[Box("amulet", [-1, 16, -3.5], [1, 18, -2.5], "glow")], glow=True)
    body = Bone("body", (0, 12, 0), boxes=[
        Box("torso", [-4, 12, -2.5], [4, 22, 2.5], "cloth_blue", "robe"),
        Box("sash", [-4, 12, -3], [4, 14, 3], "copper", "trim"),
        Box("mantle", [-5, 19, -3], [5, 23, 3], "copper_dark", "rivets"),
        Box("stole_r", [1, 13, -3.2], [2, 19, -2.2], "copper_light", "trim"),
        Box("stole_l", [-2, 13, -3.2], [-1, 19, -2.2], "copper_light", "trim"),
    ], children=[head, amulet, Bone("arm_r", (5, 21, 0), boxes=sleeve_r, children=[staff]),
                 Bone("arm_l", (-5, 21, 0), boxes=sleeve_l, children=[book])])
    robe = Bone("robe", (0, 12, 0), boxes=[
        Box("skirt", [-4.5, 2, -3.5], [4.5, 12, 3.5], "cloth_blue", "robe"),
        Box("hem", [-5, 0, -4], [5, 2, 4], "copper_dark", "trim"),
    ])
    return Bone("root", (0, 0, 0), children=[robe, body])


def class_master():
    leg_r = [Box("thigh_r", [0.5, 6, -2], [3.5, 12, 2], "leather"),
             Box("boot_r", [0.5, 0, -2.5], [3.5, 6, 2.5], "copper", "rivets")]
    arm_r = [Box("pauldron_r", [4, 19, -3], [8, 23, 3], "brass", "rivets"),
             Box("arm_r", [4.5, 11, -1.5], [7.5, 19, 1.5], "cloth_teal"),
             Box("glove_r", [4.5, 9, -2], [7.5, 12, 2], "leather", "plates")]
    sword = Bone("weapon", (6, 10, 0), boxes=[
        Box("pommel", [5.5, 10, -0.5], [6.5, 12, 0.5], "brass"),
        Box("hilt", [5.5, 8, -0.5], [6.5, 10, 0.5], "leather"),
        Box("crossguard", [4, 7, -1], [8, 8, 1], "brass", "edge"),
        Box("blade", [5.5, -6, -0.5], [6.5, 7, 0.5], "steel", "edge"),
    ])
    sigils = Bone("sigils", (0, 32, 0), glow=True, children=[
        Bone("sigil_guardian", (0, 32, -8), boxes=[Box("sigil_guardian", [-1, 31, -9], [1, 33, -7], "glow_gold")],
             glow=True),
        Bone("sigil_mage", (8, 32, 0), boxes=[Box("sigil_mage", [7, 31, -1], [9, 33, 1], "glow_blue")], glow=True),
        Bone("sigil_engineer", (0, 32, 8), boxes=[Box("sigil_engineer", [-1, 31, 7], [1, 33, 9], "glow_green")],
             glow=True),
        Bone("sigil_hunter", (-8, 32, 0), boxes=[Box("sigil_hunter", [-9, 31, -1], [-7, 33, 1], "glow_coral")],
             glow=True),
    ])
    head = Bone("head", (0, 22, 0), boxes=[
        Box("face", [-3, 22, -3], [3, 29, 3], "skin", "face"),
        Box("hair", [-3.5, 27, -3.5], [3.5, 30, 3.5], "hair", "hood"),
        Box("hair_back", [-3.5, 23, 2.5], [3.5, 28, 3.5], "hair"),
        Box("brow", [-3.5, 26, -3.6], [3.5, 27, -2.6], "brass", "trim"),
    ])
    body = Bone("body", (0, 12, 0), boxes=[
        Box("belt", [-4.5, 11, -2.5], [4.5, 13, 2.5], "leather", "rivets"),
        Box("torso", [-4, 13, -2.5], [4, 22, 2.5], "steel_dark", "plates"),
        Box("breastplate", [-3.5, 15, -3], [3.5, 21, -2], "brass", "rivets"),
        Box("cloak", [-5, 4, 2.5], [5, 22, 3.5], "cloth_teal", "robe"),
        Box("collar", [-4.5, 21, -3], [4.5, 23, 3], "cloth_teal", "trim"),
    ], children=[head, sigils, Bone("arm_r", (6, 21, 0), boxes=arm_r, children=[sword]),
                 Bone("arm_l", (-6, 21, 0), boxes=mirror(arm_r))])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (2.25, 12, 0), boxes=leg_r), Bone("leg_l", (-2.25, 12, 0), boxes=mirror(leg_r)), body])


def merchant():
    leg_r = [Box("thigh_r", [0.5, 5, -2], [4.5, 10, 2], "leather"),
             Box("boot_r", [0.5, 0, -2.5], [4.5, 5, 2.5], "copper_dark", "rivets")]
    arm_r = [Box("sleeve_r", [5, 10, -2], [8, 19, 2], "cloth_wine", "robe"),
             Box("cuff_r", [5, 10, -2.5], [8, 12, 2.5], "brass", "trim"),
             Box("hand_r", [5.5, 8, -1], [7.5, 10, 1], "skin")]
    pouch = Bone("weapon", (6.5, 8, 0), boxes=[
        Box("pouch", [5, 4, -1.5], [8, 7, 1.5], "leather", "straps"),
        Box("pouch_tie", [5.5, 7, -1], [7.5, 8, 1], "brass"),
    ])
    pans = Bone("scale_glow", (-6.5, 4, -1), boxes=[Box("scale_gem", [-7, 8, -1.5], [-6, 9, -0.5], "glow")],
                glow=True)
    scale = Bone("scale", (-6.5, 9, -1), boxes=[
        Box("scale_beam", [-10, 8, -1.5], [-3, 9, -0.5], "brass", "edge"),
        Box("scale_pan_r", [-5, 4, -2.5], [-2, 5, 0.5], "copper_light"),
        Box("scale_pan_l", [-11, 4, -2.5], [-8, 5, 0.5], "copper_light"),
        Box("scale_cord_r", [-3.5, 5, -1.5], [-2.5, 8, -0.5], "steel_dark"),
        Box("scale_cord_l", [-10.5, 5, -1.5], [-9.5, 8, -0.5], "steel_dark"),
    ], children=[pans])
    lantern_glow = Bone("lantern_glow", (6.5, 19, 7), boxes=[Box("lantern_light", [5.5, 18, 6], [7.5, 21, 8], "glow")],
                        glow=True)
    lantern = Bone("lantern", (6.5, 22, 7), boxes=[
        Box("lantern_cap", [5, 21, 5.5], [8, 22, 8.5], "brass", "rivets"),
        Box("lantern_base", [5, 17, 5.5], [8, 18, 8.5], "brass"),
    ], children=[lantern_glow])
    pack = Bone("pack", (0, 16, 5), boxes=[
        Box("crate", [-4.5, 11, 3.5], [4.5, 23, 8.5], "copper", "rivets"),
        Box("crate_band", [-5, 15, 3], [5, 17, 9], "copper_dark", "plates"),
        Box("bedroll", [-5.5, 23, 4], [5.5, 26, 8], "cloth_teal", "robe"),
        Box("scroll", [-6, 18, 5], [-5, 26, 6], "parchment"),
    ], children=[lantern])
    head = Bone("head", (0, 20, 0), boxes=[
        Box("face", [-3, 20, -3], [3, 26, 3], "skin", "face"),
        Box("beard", [-3, 18, -3.5], [3, 22, -2.5], "hair", "beard"),
        Box("hat_brim", [-6, 26, -6], [6, 27, 6], "leather", "brim"),
        Box("hat_crown", [-3.5, 27, -3.5], [3.5, 30, 3.5], "leather"),
        Box("hat_band", [-3.5, 27, -3.5], [3.5, 28, 3.5], "brass", "trim", 0.15),
    ])
    body = Bone("body", (0, 10, 0), boxes=[
        Box("belly", [-5, 10, -3.5], [5, 20, 3.5], "cloth_wine", "robe"),
        Box("apron", [-3.5, 6, -4], [3.5, 17, -3], "leather", "straps"),
        Box("belt", [-5.5, 12, -4], [5.5, 14, 4], "brass", "rivets"),
        Box("straps", [-4.5, 14, -3.7], [4.5, 20, -2.7], "leather", "straps"),
    ], children=[head, pack, Bone("arm_r", (6.5, 19, 0), boxes=arm_r, children=[pouch]),
                 Bone("arm_l", (-6.5, 19, 0), boxes=mirror(arm_r), children=[scale])])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (2.5, 10, 0), boxes=leg_r), Bone("leg_l", (-2.5, 10, 0), boxes=mirror(leg_r)), body])


MODELS = [
    # id, classe Java, modèle, taille de texture, lueur, boîte (largeur, hauteur)
    ("dungeon_master", "DungeonMasterGeometry", dungeon_master, 128, WARM, (0.7, 2.1)),
    ("class_master", "ClassMasterGeometry", class_master, 128, WHITE, (0.7, 2.0)),
    ("merchant", "MerchantGeometry", merchant, 128, WARM, (0.8, 1.9)),
]


def java(model_id, cls, root, tex):
    text = gem.java(model_id, cls, root, tex)
    text = text.replace("package com.arcadia.dungeon.client.entity.enemy;", "package com.arcadia.dungeon.client.entity.npc;")
    return text.replace("tools/models/generate_enemy_models.py", "tools/models/generate_npc_models.py")


def main():
    JAVA_DIR.mkdir(parents=True, exist_ok=True)
    ART.mkdir(parents=True, exist_ok=True)
    (ASSETS / "textures/entity").mkdir(parents=True, exist_ok=True)
    for model_id, cls, build, tex, accent, box in MODELS:
        root = build()
        names = [b.name for b in root.walk()]
        assert len(names) == len(set(names)), f"{model_id} : noms d'os en double"
        for required in ("root", "body", "head", "arm_r", "arm_l"):
            assert required in names, f"{model_id} : os {required} absent"
        for bone in root.walk():
            assert not bone.glow or all(b.material == "glow" or b.material in GLOWS for b in bone.boxes), bone.name
        png_bytes = gem.texture(root, tex, accent)
        (ASSETS / f"textures/entity/{model_id}.png").write_bytes(png_bytes)
        (JAVA_DIR / f"{cls}.java").write_text(java(model_id, cls, root, tex), encoding="utf-8", newline="\n")
        (ART / f"{model_id}.bbmodel").write_text(
            json.dumps(gem.bbmodel(model_id, cls, root, png_bytes, tex, box), indent=2, ensure_ascii=False) + "\n",
            encoding="utf-8", newline="\n")
        boxes = sum(len(b.boxes) for b in root.walk())
        print(f"{model_id}: {len(names)} os, {boxes} cubes, texture {tex}x{tex}")


if __name__ == "__main__":
    main()
