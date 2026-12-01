"""Génère le familier du chasseur : texture PNG, source Blockbench (.bbmodel), géométrie Java.

Chien de chasse d'horlogerie : plaques de cuivre et de laiton sur une ossature d'acier sombre, un engrenage à
l'épaule, un cœur corail au poitrail, des yeux corail, une queue segmentée. Réutilise les briques de
tools/models/generate_enemy_models.py (Box, Bone, mirror, pack, texture, java, bbmodel) sans changer leurs sorties.

Coordonnées Blockbench : pixels, y vers le haut, pieds en (0, 0, 0), face vers le nord -z, droite du chien vers +x.
Os lus par l'animation : root, body, head, jaw, ear_r, ear_l, tail, tail_tip, leg_fr, leg_fl, leg_br, leg_bl, gear,
core, eyes, spine_glow (les os glow ne portent que des cubes lumineux, passe émissive).

  texture   neoforge/src/main/resources/assets/arcadia_dungeon/textures/entity/hunter_familiar.png  (box UV)
  géométrie neoforge/src/main/java/com/arcadia/dungeon/client/entity/FamiliarGeometry.java
  source    art/blockbench/hunter_familiar.bbmodel

Usage : python tools/models/generate_familiar_model.py
"""
import json

import generate_enemy_models as enemy
from generate_enemy_models import Bone, Box, mirror
from model_parts import gear, glow_bone, rivets

ROOT = enemy.ROOT
ASSETS = enemy.ASSETS
ART = enemy.ART
JAVA_DIR = ROOT / "neoforge/src/main/java/com/arcadia/dungeon/client/entity"

MODEL_ID = "hunter_familiar"
CLASS = "FamiliarGeometry"
TEXTURE = 64
CORAL = (0xFF, 0x7A, 0x6B)
BOX = (0.8, 0.9)


def familiar():
    """Chien d'horlogerie : crête et ailerons dorsaux, petite chaudière, collier à médaille, griffes d'acier."""
    front_r = [Box("thigh_f_r", [0.5, 4, -5], [4.5, 7, -1], "copper", "plates"),
               Box("shin_f_r", [1.5, 1, -4], [3.5, 4, -2], "steel_dark", "bands"),
               Box("paw_f_r", [1, 0, -5], [4, 1, -2], "brass")] +         rivets("claw_f_r", [(1.5, 0.5, -5.3), (2.5, 0.5, -5.3), (3.5, 0.5, -5.3)], "steel", 1, 0.2)
    back_r = [Box("thigh_b_r", [1, 3, 2], [4, 7, 5], "copper", "plates"),
              Box("hock_b_r", [1, 3, 5], [4, 5, 6], "brass", "rivets"),
              Box("piston_b_r", [2, 1, 5], [3, 4, 6], "steel"),
              Box("shin_b_r", [1.5, 1, 3], [3.5, 3, 5], "steel_dark", "bands"),
              Box("paw_b_r", [1, 0, 2], [4, 1, 5], "brass")] +         rivets("claw_b_r", [(1.5, 0.5, 1.7), (2.5, 0.5, 1.7), (3.5, 0.5, 1.7)], "steel", 1, 0.2)
    leg_fr = Bone("leg_fr", (2.5, 6, -3), boxes=front_r)
    leg_fl = Bone("leg_fl", (-2.5, 6, -3), boxes=mirror(front_r))
    leg_br = Bone("leg_br", (2.5, 6, 3.5), boxes=back_r)
    leg_bl = Bone("leg_bl", (-2.5, 6, 3.5), boxes=mirror(back_r))

    # Tête : pivot au cou, mâchoire à l'articulation (z -6), oreilles en plaques rivetées, yeux corail.
    jaw = Bone("jaw", (0, 8, -6), boxes=[
        Box("jaw", [-2, 7, -10], [2, 8, -6], "steel_dark", "teeth"),
        Box("fang_r", [1, 8, -9], [2, 9, -8], "steel"),
        Box("fang_l", [-2, 8, -9], [-1, 9, -8], "steel"),
        Box("chin", [-1.5, 6, -9], [1.5, 7, -6], "copper_dark"),
    ])
    ear_plate = [Box("ear_plate_r", [1, 12, -5], [3, 16, -4], "copper_dark", "rivets")]
    ear_r = Bone("ear_r", (2, 12, -4.5), boxes=ear_plate)
    ear_l = Bone("ear_l", (-2, 12, -4.5), boxes=mirror(ear_plate))
    eyes = Bone("eyes", (0, 10.5, -7.5), boxes=[
        Box("eye_r", [1, 10, -8], [3, 11, -7], "glow"), Box("eye_l", [-3, 10, -8], [-1, 11, -7], "glow")],
        glow=True)
    head = Bone("head", (0, 9, -4), boxes=[
        Box("skull", [-3, 8, -7], [3, 12, -3], "copper", "plates"),
        Box("cheek_r", [2.5, 8, -7], [3.5, 10, -4], "brass", "rivets"),
        Box("cheek_l", [-3.5, 8, -7], [-2.5, 10, -4], "brass", "rivets"),
        Box("snout", [-2, 8, -10], [2, 10, -7], "brass", "rivets"),
        Box("snout_ridge", [-1.5, 10, -9], [1.5, 11, -7], "copper_light"),
        Box("nose", [-1, 9, -11], [1, 10, -10], "ink"),
        Box("brow", [-3, 12, -6], [3, 13, -4], "copper_dark", "rivets"),
        Box("crest", [-0.5, 12, -7], [0.5, 14, -3], "copper_light", "edge"),
    ], children=[jaw, ear_r, ear_l, eyes])

    # Queue segmentée en escalier montant, pivot à la base ; lame au bout, fil lumineux.
    tail_tip = Bone("tail_tip", (0, 11, 9), boxes=[
        Box("tail_seg_3", [-1, 11, 8], [1, 13, 10], "brass", "rivets"),
        Box("tail_blade", [-0.5, 13, 8], [0.5, 16, 10], "steel", "edge"),
    ], children=[glow_bone("tail_glow", (0, 14, 10), [("tail_edge", [-0.5, 13, 10], [0.5, 16, 11])])])
    tail = Bone("tail", (0, 9, 5), boxes=[
        Box("tail_seg_1", [-1, 8, 5], [1, 10, 7], "copper_dark", "plates"),
        Box("tail_seg_2", [-1, 9, 7], [1, 11, 9], "copper", "plates"),
    ], children=[tail_tip])

    side_gear = gear("gear", (4, 8, -1.5), 3, 1, "zy", "brass", "copper_dark", hub="steel")
    core = Bone("core", (0, 6, -6.5), boxes=[Box("heart", [-1, 5, -7], [1, 7, -6], "glow", "facets")], glow=True)
    spine_glow = Bone("spine_glow", (0, 10, 0.5), boxes=[
        Box("spine_1", [-0.5, 9.5, -3], [0.5, 10.5, -1], "glow"),
        Box("spine_2", [-0.5, 9.5, 0], [0.5, 10.5, 2], "glow"),
        Box("spine_3", [-0.5, 9.5, 3], [0.5, 10.5, 4], "glow"),
    ], glow=True)
    tag = glow_bone("collar_tag", (0, 6.5, -5.5), [("tag", [-0.5, 5.5, -6.5], [0.5, 6.5, -5.5])])

    flank = [Box("flank_r", [3, 5, -3], [4, 8, 3], "copper_dark", "rivets")]
    body = Bone("body", (0, 7, 0), boxes=[
        Box("torso", [-3, 5, -4], [3, 9, 5], "steel_dark", "vents"),
        Box("back_plate", [-4, 8, -3], [4, 10, 4], "copper", "plates"),
        Box("belly_plate", [-2, 4, -2], [2, 5, 3], "copper_dark", "rivets"),
        Box("chest", [-3, 4, -5], [3, 8, -4], "brass", "rivets"),
        Box("collar", [-3.5, 7, -5.5], [3.5, 10, -3.5], "leather", "rivets"),
        Box("fin_a", [-0.5, 10, -2], [0.5, 12, 0], "copper_light", "edge"),
        Box("fin_b", [-0.5, 10, 1], [0.5, 12, 3], "copper_light", "edge"),
        Box("boiler", [-1.5, 10, 3], [1.5, 12, 5], "brass", "bands"),
        Box("chimney", [-0.5, 12, 3.5], [0.5, 14, 4.5], "steel_dark"),
    ] + flank + mirror(flank), children=[head, tail, side_gear, core, spine_glow, tag])
    return Bone("root", (0, 0, 0), children=[leg_fr, leg_fl, leg_br, leg_bl, body])


def main():
    JAVA_DIR.mkdir(parents=True, exist_ok=True)
    ART.mkdir(parents=True, exist_ok=True)
    (ASSETS / "textures/entity").mkdir(parents=True, exist_ok=True)
    root = familiar()
    names = [b.name for b in root.walk()]
    assert len(names) == len(set(names)), "noms d'os en double"
    for required in ("root", "body", "head", "jaw", "ear_r", "ear_l", "tail", "tail_tip", "leg_fr", "leg_fl",
                     "leg_br", "leg_bl", "gear", "core", "eyes", "spine_glow"):
        assert required in names, f"os {required} absent"
    for bone in root.walk():
        assert not bone.glow or all(b.material.startswith("glow") for b in bone.boxes), bone.name
    png_bytes = enemy.texture(root, TEXTURE, CORAL)
    (ASSETS / f"textures/entity/{MODEL_ID}.png").write_bytes(png_bytes)
    source = enemy.java(MODEL_ID, CLASS, root, TEXTURE)
    source = (source.replace("package com.arcadia.dungeon.client.entity.enemy;",
                             "package com.arcadia.dungeon.client.entity;")
              .replace("generate_enemy_models.py", "generate_familiar_model.py"))
    (JAVA_DIR / f"{CLASS}.java").write_text(source, encoding="utf-8", newline="\n")
    (ART / f"{MODEL_ID}.bbmodel").write_text(
        json.dumps(enemy.bbmodel(MODEL_ID, CLASS, root, png_bytes, TEXTURE, BOX), indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8", newline="\n")
    boxes = sum(len(b.boxes) for b in root.walk())
    print(f"{MODEL_ID}: {len(names)} os, {boxes} cubes, texture {TEXTURE}x{TEXTURE}")
    print("NAMES:", ", ".join(names))


if __name__ == "__main__":
    main()
