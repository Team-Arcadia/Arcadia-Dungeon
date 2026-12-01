"""Génère les coffres de donjon « Magie et mécanique » : textures PNG, sources Blockbench (.bbmodel), géométries Java.

Cinq allures (docs/BUTIN.md, core.gear.ChestStyle) : commun (bois et fer), rare (laiton, cuivre, cristal bleu), épique
(acier sombre à runes, cristaux violets), légendaire (or massif, engrenages de flanc, couronne et cristal), boss (plus
grand, engrenage arrière, trois cristaux). Formes dans chest_shapes.py ; peinture de entity_paint.py plus quatre motifs
propres aux coffres : planches (joints, clous, usure claire aux arêtes), panneau en relief (cadre clair, creux sombre,
reflet), cadran à trou de serrure, pièce frappée. Réutilise les briques de generate_enemy_models.py (pack, texture,
java, bbmodel) sans changer leurs sorties. Déterministe : mêmes entrées, mêmes octets.

  textures neoforge/src/main/resources/assets/arcadia_dungeon/textures/entity/chest/<id>.png  (box UV)
  géométrie neoforge/src/main/java/com/arcadia/dungeon/client/chest/<Nom>ChestGeometry.java
  sources  art/blockbench/chest_<id>.bbmodel

Usage : python tools/models/generate_chest_models.py
"""
import json
import math

import entity_paint
import generate_enemy_models as enemy
from chest_shapes import chest
from generate_item_models import BRASS, INK, mix, noise, shade

ROOT = enemy.ROOT
ASSETS = enemy.ASSETS
ART = enemy.ART
JAVA_DIR = ROOT / "neoforge/src/main/java/com/arcadia/dungeon/client/chest"
WHITE = (255, 255, 255)
NAIL = (0x3A, 0x3E, 0x46)

MODELS = [
    # id, classe Java, lueur d'accent, boîte (largeur, hauteur)
    ("common", "CommonChestGeometry", (0xFF, 0xB0, 0x4A), (1.0, 1.0)),
    ("rare", "RareChestGeometry", (0x6F, 0xA8, 0xFF), (1.0, 1.1)),
    ("epic", "EpicChestGeometry", (0xB4, 0x7C, 0xFF), (1.1, 1.1)),
    ("legendary", "LegendaryChestGeometry", (0xF2, 0xB5, 0x44), (1.2, 1.3)),
    ("boss", "BossChestGeometry", (0xF2, 0xB5, 0x44), (1.7, 1.7)),
]
REQUIRED = ("root", "body", "lid", "lock_dial", "lock_gear_r", "lock_gear_l", "latch_r", "latch_l", "inner", "gem",
            "coin", "fly_gear")

_base = enemy.face_pixel


def chest_pixel(material, deco, face, x, y, w, h, seed, accent):
    """Motifs des coffres ; les autres passent par la peinture commune."""
    side = face not in ("up", "down")
    if deco == "planks":
        c = entity_paint.paint(material, None, face, x, y, w, h, seed, accent)
        along = y if side else x
        across = x if side else y
        span = w if side else h
        if along % 3 == 2:
            return shade(c, -0.38)
        grain = 0.10 * math.sin(across * 0.9 + (along // 3) * 2.3 + seed) + noise(across, along // 3, seed) * 0.08
        c = shade(c, grain)
        if along % 3 == 0:
            c = shade(c, 0.07)
        if span >= 6 and along % 3 == 1 and across in (1, span - 2):
            return mix(NAIL, WHITE, 0.35) if (along + across) % 2 == 0 else NAIL
        if (x == 0 or y == 0) and noise(x, y, seed + 3) > 0.1:
            return shade(c, 0.18)
        return c
    if deco == "panel":
        c = entity_paint.paint(material, None, face, x, y, w, h, seed, accent)
        if w >= 5 and h >= 4:
            edge = x in (1, w - 2) and 1 <= y <= h - 2 or y in (1, h - 2) and 1 <= x <= w - 2
            if edge:
                return shade(c, 0.22 if (x == 1 or y == 1) else -0.18)
            if 1 < x < w - 2 and 1 < y < h - 2:
                c = shade(c, -0.10)
                if abs((x - y) - (w - h) / 2) < 0.8:
                    return shade(c, 0.20)
        return c
    if deco == "keyhole":
        c = entity_paint.paint(material, None, face, x, y, w, h, seed, accent)
        if face in ("north", "south") and w >= 3 and h >= 3:
            cx = w // 2
            if (x, y) == (cx, h // 2 - 1 if h > 3 else 0) or (x == cx and y >= h // 2):
                return shade(INK, -0.4)
            if x in (0, w - 1) and y in (0, h - 1):
                return mix(BRASS, WHITE, 0.4)
        return c
    if deco == "coin":
        c = entity_paint.paint(material, None, face, x, y, w, h, seed, accent)
        if side and w >= 3 and h >= 3:
            if x in (0, w - 1) or y in (0, h - 1):
                return shade(c, -0.25)
            return mix(c, WHITE, 0.35)
        return c
    return _base(material, deco, face, x, y, w, h, seed, accent)


def main():
    enemy.face_pixel = chest_pixel
    JAVA_DIR.mkdir(parents=True, exist_ok=True)
    ART.mkdir(parents=True, exist_ok=True)
    (ASSETS / "textures/entity/chest").mkdir(parents=True, exist_ok=True)
    for model_id, cls, accent, box in MODELS:
        root = chest(model_id)
        names = [b.name for b in root.walk()]
        assert len(names) == len(set(names)), f"{model_id} : noms d'os en double"
        for required in REQUIRED:
            assert required in names, f"{model_id} : os {required} absent"
        for bone in root.walk():
            assert not bone.glow or all(entity_paint.is_glow(b.material) for b in bone.boxes), bone.name
        tex = 64
        while True:
            try:
                enemy.pack(root, tex)
                break
            except AssertionError:
                tex *= 2
        png_bytes = enemy.texture(root, tex, accent)
        (ASSETS / f"textures/entity/chest/{model_id}.png").write_bytes(png_bytes)
        source = enemy.java(model_id, cls, root, tex)
        source = (source.replace("package com.arcadia.dungeon.client.entity.enemy;",
                                 "package com.arcadia.dungeon.client.chest;")
                  .replace("generate_enemy_models.py", "generate_chest_models.py")
                  .replace(f"art/blockbench/{model_id}.bbmodel", f"art/blockbench/chest_{model_id}.bbmodel")
                  .replace(f"Géométrie de {model_id}.", f"Géométrie du coffre {model_id}."))
        (JAVA_DIR / f"{cls}.java").write_text(source, encoding="utf-8", newline="\n")
        model = enemy.bbmodel("chest_" + model_id, cls, root, png_bytes, tex, box)
        model["modded_entity_entity_class"] = "ChestBlockEntity"
        model["textures"][0]["name"] = f"{model_id}.png"
        model["textures"][0]["folder"] = "entity/chest"
        model["textures"][0]["relative_path"] = (
            f"../../neoforge/src/main/resources/assets/{enemy.NAMESPACE}/textures/entity/chest/{model_id}.png")
        (ART / f"chest_{model_id}.bbmodel").write_text(json.dumps(model, indent=2, ensure_ascii=False) + "\n",
                                                       encoding="utf-8", newline="\n")
        boxes = sum(len(b.boxes) for b in root.walk())
        print(f"{model_id}: {len(names)} os, {boxes} cubes, texture {tex}x{tex}")


if __name__ == "__main__":
    main()
