"""Génère les blocs de filon ambré des Cimes : `arcadia_dungeon:amber_vein` et `amber_vein_dense`.

Roche sombre (ardoise et basalte) fendue de cristal ambré : fissures en lignes brisées diagonales, cœur clair, halo
chaud dans la pierre voisine. Deux textures 16 x 16 par bloc, raccordables sur les quatre bords (les fissures se
referment modulo 16) ; le blockstate les tourne au hasard, si bien qu'une veine posée en diagonale ne répète jamais
le même motif. La variante dense porte plus de fissures et des éclats ; c'est elle qui sert de lampe encastrée.
Lumière émise : 12 (filon), 14 (dense) dans ModBlocks. Déterministe.

  textures     neoforge/src/main/resources/assets/arcadia_dungeon/textures/block/amber_vein*.png
  blockstates  .../blockstates/amber_vein.json, amber_vein_dense.json
  modèles      .../models/block/amber_vein*.json, .../models/item/amber_vein*.json

Usage : python tools/models/generate_amber_vein_block.py
"""
import json

import generate_enemy_models as enemy
from generate_item_models import mix, noise

SIZE = 16
SLATE = (0x3A, 0x3E, 0x48)
BASALT = (0x22, 0x23, 0x29)
TUFF = (0x4C, 0x4D, 0x4A)
BLACK = (0x0C, 0x0B, 0x0F)
EMBER = (0xC8, 0x62, 0x1C)
AMBER = (0xFF, 0xA8, 0x3C)
HOT = (0xFF, 0xE2, 0x9A)


def crack(seed, index):
    """Fissure : ligne brisée en diagonale, de longueur inégale (elle s'éteint dans la roche), bords raccordés."""
    x = (noise(index, 1, seed) + 0.5) * SIZE
    y = (noise(index, 2, seed) + 0.5) * SIZE
    slope = 1 if noise(index, 3, seed) > 0 else -1
    length = 9 + int((noise(index, 5, seed) + 0.5) * 8) if index else SIZE
    points = []
    for step in range(length):
        points.append((x % SIZE, y % SIZE))
        turn = noise(index * 31 + step, 4, seed)
        x += 1 if turn < 0.3 else 0
        y += slope * (1 if turn > -0.25 else 0)
    return points


def distance(px, py, points):
    best = 99.0
    for x, y in points:
        dx = min(abs(px - x), SIZE - abs(px - x))
        dy = min(abs(py - y), SIZE - abs(py - y))
        best = min(best, (dx * dx + dy * dy) ** 0.5)
    return best


def texture(seed, cracks, shards):
    lines = [crack(seed, i) for i in range(cracks)]
    pixels = []
    for y in range(SIZE):
        row = []
        for x in range(SIZE):
            grain = noise(x, y, seed)
            strata = noise(x // 5, (y + x // 3) // 3, seed + 3)
            c = mix(SLATE, BASALT, 0.5 + strata * 0.9)
            c = mix(c, TUFF, max(0.0, grain) * 0.35)
            c = mix(c, BLACK, max(0.0, -grain) * 0.4)
            d = min(distance(x, y, line) for line in lines)
            if d < 0.5:
                c = HOT if noise(x, y, seed + 9) > 0.1 else AMBER
            elif d < 1.2:
                c = mix(c, EMBER, 0.55 + noise(x, y, seed + 11) * 0.4)   # la pierre rougeoie contre le cristal
            elif d < 2.1:
                c = mix(c, EMBER, 0.16)
            if shards and d >= 2.1 and noise(x * 7 + 3, y * 5 + 1, seed + 17) > 0.5 - shards:
                c = AMBER if noise(x, y, seed + 19) > 0 else EMBER
            row.append((*c, 255))
        pixels.append(row)
    return enemy.png(pixels, SIZE)


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def block(name, seeds, cracks, shards):
    ns = enemy.NAMESPACE
    variants = (name, f"{name}_alt")
    for variant, seed in zip(variants, seeds):
        (enemy.ASSETS / "textures/block" / f"{variant}.png").write_bytes(texture(seed, cracks, shards))
        write_json(enemy.ASSETS / "models/block" / f"{variant}.json",
                   {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ns}:block/{variant}"}})
    a, b = (f"{ns}:block/{v}" for v in variants)
    write_json(enemy.ASSETS / "blockstates" / f"{name}.json", {"variants": {"": [
        {"model": a}, {"model": b, "y": 90}, {"model": a, "y": 180}, {"model": b, "x": 90},
        {"model": a, "x": 180, "y": 270}, {"model": b, "x": 270, "y": 90}]}})
    write_json(enemy.ASSETS / "models/item" / f"{name}.json", {"parent": a})
    print(f"{name} : 2 textures, blockstate, modèles")


def main():
    (enemy.ASSETS / "textures/block").mkdir(parents=True, exist_ok=True)
    block("amber_vein", (23, 71), cracks=1, shards=0.0)
    block("amber_vein_dense", (5, 113), cracks=3, shards=0.02)


if __name__ == "__main__":
    main()
