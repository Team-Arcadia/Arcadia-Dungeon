"""Génère les éboulements des Cimes : textures des gravats (bloc arcadia_dungeon:rubble) et mécanisme du piège rockfall.

Gravats : roche fracturée sombre (ardoise et basalte), éclats clairs aux arêtes des fragments, fissures noires, éclats
ambrés pris dans la pierre ; deux variantes 16 x 16 (le blockstate les tourne au hasard). Piège rockfall : un étai de
pierre trapu cerclé de bronze, fendu, qui retient le plafond ; son cœur d'ambre est le noyau qu'on frappe pour désarmer.
Réutilise les peintres de roche de generate_peaks_models.py et les briques de generate_trap_models.py. Déterministe.

  textures  neoforge/src/main/resources/assets/arcadia_dungeon/textures/block/rubble.png, rubble_alt.png
            neoforge/src/main/resources/assets/arcadia_dungeon/textures/entity/trap/rockfall.png
  géométrie neoforge/src/main/java/com/arcadia/dungeon/client/entity/trap/RockfallGeometry.java
  sources   art/blockbench/trap_rockfall.bbmodel

Usage : python tools/models/generate_rockfall_models.py
"""
import json

import generate_peaks_models  # noqa: F401  (ajoute les matières de roche et le peintre de pierre)
import generate_trap_models as traps
from generate_item_models import mix, noise
from generate_trap_models import Bone, Box, core, enemy, lamp

AMBER = (0xFF, 0xB0, 0x4A)
AMBER_HOT = (0xFF, 0xD8, 0x8A)
SLATE = (0x40, 0x44, 0x4E)
BASALT = (0x26, 0x27, 0x2D)
DUST = (0x6E, 0x66, 0x5A)
BLACK = (0x0C, 0x0B, 0x0F)
SIZE = 16


# ---------------------------------------------------------------- gravats

def fragments(seed):
    """Centres des fragments de roche (pavage de Voronoï périodique, déterministe)."""
    points = []
    for i in range(9):
        x = (noise(i, 1, seed) + 0.5) * SIZE
        y = (noise(i, 2, seed) + 0.5) * SIZE
        points.append((x, y, i))
    return points


def nearest(points, x, y):
    best = second = 1e9
    owner = 0
    for px, py, i in points:
        for ox in (-SIZE, 0, SIZE):
            for oy in (-SIZE, 0, SIZE):
                d = (x - px - ox) ** 2 + (y - py - oy) ** 2
                if d < best:
                    best, second, owner = d, best, i
                elif d < second:
                    second = d
    return owner, best, second


def rubble(seed):
    points = fragments(seed)
    pixels = []
    for y in range(SIZE):
        row = []
        for x in range(SIZE):
            owner, d1, d2 = nearest(points, x + 0.5, y + 0.5)
            edge = d2 ** 0.5 - d1 ** 0.5
            base = mix(SLATE, BASALT, 0.5 + noise(owner, 7, seed))
            # Lumière venue du haut à gauche sur chaque fragment : il a un relief.
            tilt = noise(owner, 11, seed) * 0.5
            c = mix(base, (0xA8, 0xA4, 0x9C), max(0, 0.18 - y * 0.012 + tilt * 0.3))
            c = mix(c, DUST, max(0, noise(x, y, seed + 5)) * 0.35)
            if edge < 0.9:
                c = mix(BLACK, c, 0.25)        # fissure entre deux fragments
            elif edge < 1.6:
                c = mix(c, (0x9A, 0x96, 0x8E), 0.35)   # arête éclairée du fragment
            fleck = noise(x * 3 + 1, y * 5 + 2, seed + 13)
            if edge >= 1.6 and fleck > 0.46:
                c = AMBER_HOT if fleck > 0.49 else AMBER   # éclat ambré pris dans la pierre
            elif edge < 0.9 and noise(owner, x + y, seed + 3) > 0.42:
                c = mix(AMBER, BLACK, 0.45)    # lueur ambrée au fond d'une fissure
            row.append((*c, 255))
        pixels.append(row)
    return enemy.png(pixels, SIZE)


# ---------------------------------------------------------------- piège : étai fendu

def rockfall():
    cage, crystal = core(0, 6, 0)
    socket_lamp, bulb = lamp(5, 12, 0)
    body = Bone("body", (0, 0, 0), boxes=[
        Box("footing", [-6, 0, -6], [6, 2, 6], "basalt", "strata"),
        Box("plinth", [-5, 2, -5], [5, 6, 5], "slate_dark", "carved"),
        Box("band_low", [-5.5, 4, -5.5], [5.5, 5, 5.5], "bronze", "rivets"),
        Box("post_a", [-4, 6, -4], [-2, 16, -2], "slate", "carved"),
        Box("post_b", [2, 6, 2], [4, 16, 4], "slate", "carved"),
        Box("post_c", [2, 6, -4], [4, 14, -2], "slate_dark", "strata"),
        Box("post_d", [-4, 6, 2], [-2, 13, 4], "slate_dark", "strata"),
        Box("lintel", [-5, 16, -5], [5, 18, 5], "basalt", "strata"),
        Box("band_high", [-5.5, 14, -5.5], [5.5, 15, 5.5], "bronze_dark", "bands"),
        Box("chock_a", [-7, 0, -2], [-6, 3, 2], "slate", "strata"),
        Box("chock_b", [6, 0, -2], [7, 2, 2], "slate", "strata"),
        Box("lamp_arm", [3, 11, -1], [5, 12, 1], "bronze", "rivets"),
    ] + cage, children=[traps.glow("crack_glow", (0, 6, 0), [
        ("crack_a", [-6, 3, -1], [-5, 6, 0]),
        ("crack_b", [5, 2, 0], [6, 5, 1]),
        ("crack_c", [-1, 16, -6], [1, 17, -5])])])
    rotor = Bone("rotor", (0, 12, 0), boxes=[Box("crown", [-2.5, 12, -2.5], [2.5, 13, 2.5], "bronze", "teeth")])
    lamp_bone = Bone("lamp_mount", (0, 0, 0), boxes=socket_lamp)
    return Bone("root", (0, 0, 0), children=[body, crystal, bulb, rotor, lamp_bone])


def trap_model():
    model_id, cls = "rockfall", "RockfallGeometry"
    root = rockfall()
    names = [b.name for b in root.walk()]
    assert len(names) == len(set(names)), "noms d'os en double"
    for required in ("root", "body", "core", "lamp"):
        assert required in names, f"os {required} absent"
    tex = traps.TEXTURE
    try:
        enemy.pack(root, tex)
    except AssertionError:
        tex = 2 * traps.TEXTURE
        enemy.pack(root, tex)
    png_bytes = enemy.texture(root, tex, AMBER)
    (traps.ASSETS / f"textures/entity/trap/{model_id}.png").write_bytes(png_bytes)
    source = enemy.java(model_id, cls, root, tex)
    source = (source.replace("package com.arcadia.dungeon.client.entity.enemy;",
                             "package com.arcadia.dungeon.client.entity.trap;")
              .replace("generate_enemy_models.py", "generate_rockfall_models.py")
              .replace(f"art/blockbench/{model_id}.bbmodel", f"art/blockbench/trap_{model_id}.bbmodel"))
    (traps.JAVA_DIR / f"{cls}.java").write_text(source, encoding="utf-8", newline="\n")
    (traps.ART / f"trap_{model_id}.bbmodel").write_text(
        json.dumps(enemy.bbmodel("trap_" + model_id, cls, root, png_bytes, tex, traps.BOX), indent=2,
                   ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
    print(f"{model_id}: {len(names)} os, {sum(len(b.boxes) for b in root.walk())} cubes, texture {tex}")


def main():
    block = traps.ASSETS / "textures/block"
    block.mkdir(parents=True, exist_ok=True)
    (block / "rubble.png").write_bytes(rubble(41))
    (block / "rubble_alt.png").write_bytes(rubble(97))
    print("rubble.png, rubble_alt.png")
    trap_model()


if __name__ == "__main__":
    main()
