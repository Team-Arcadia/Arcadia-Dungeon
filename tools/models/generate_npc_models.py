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
import entity_paint
from generate_item_models import BRASS, mix, shade

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon"
JAVA_DIR = ROOT / "neoforge/src/main/java/com/arcadia/dungeon/client/entity/npc"
ART = ROOT / "art/blockbench"

WARM = (0xFF, 0xB8, 0x5A)
WHITE = (0xFF, 0xF4, 0xE0)
BLUSH = (0xD0, 0x70, 0x60)
_face_pixel = gem.face_pixel


def face_pixel(material, deco, face, x, y, w, h, seed, accent):
    """Peinture commune, plus le visage (yeux, sourcils, nez, joues, bouche), la barbe et le bord du chapeau."""
    c = _face_pixel(material, deco if deco not in ("face", "beard", "brim") else None, face, x, y, w, h, seed, accent)
    if deco == "face" and face == "north" and w >= 6 and h >= 6:
        eyes = h // 2
        left, right = (1, 2), (w - 3, w - 2)
        if y == eyes and x in left + right:
            return (0x1A, 0x1E, 0x2A) if x in (2, w - 3) else (0xF0, 0xEC, 0xE4)
        if y == eyes - 1 and x in left + right:
            return shade(gem.BASES["hair"], 0.15)
        if y == eyes + 1 and x in (1, w - 2):
            return mix(c, BLUSH, 0.3)
        if y == eyes + 1 and x in (w // 2 - 1, w // 2):
            return shade(c, -0.14)
        if y == h - 2 and w // 2 - 1 <= x <= w // 2:
            return shade(c, -0.38)
        if y == h - 2 and x in (w // 2 - 2, w // 2 + 1):
            return shade(c, -0.15)
        if y == 0:
            return shade(c, -0.2)
    if deco == "beard":
        return shade(c, -0.14 if (x * 3 + y) % 4 == 0 else 0.06 - 0.12 * (y / max(1, h - 1)))
    if deco == "brim" and face == "up":
        r = max(abs(x + 0.5 - w / 2) / (w / 2), abs(y + 0.5 - h / 2) / (h / 2))
        if r > 0.86:
            return shade(c, 0.2)
        if 0.55 < r < 0.62:
            return shade(BRASS, 0.05)
    return c


gem.face_pixel = face_pixel


# ---------------------------------------------------------------- modèles (formes dans npc_shapes.py)

from npc_shapes import class_master, dungeon_master, merchant  # noqa: E402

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
            assert not bone.glow or all(entity_paint.is_glow(b.material) for b in bone.boxes), bone.name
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
