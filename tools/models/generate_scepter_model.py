"""Sceptre de brume (opérateurs) : modèle d'objet, texture et fichier Blockbench, générés comme les armes de classe.

Laiton sombre et poignée de cuir, berceau de quatre griffes, cristal gris-blanc à facettes ; deux couronnes
d'engrenages autour du cristal. Quatre images (spin_0..3) décalent les dents des couronnes : la propriété
arcadia_dungeon:spin les fait défiler en main (plus vite pendant la charge). Pour le geste d'utilisation :
mist_scepter_bare (sans couronnes, détachées et dessinées à part pendant la charge) et mist_scepter_hidden (vide, choisi
par la propriété arcadia_dungeon:gesture quand le sceptre est dessiné par le geste en 3e personne).

    python tools/models/generate_scepter_model.py
"""
import math

import generate_item_models as base

NAME = "mist_scepter"
ACCENT = (0xE4, 0xE6, 0xEE)
FRAMES = 4
GRIP = [8, 1.5, 8]
# Variantes (valeur de la propriété arcadia_dungeon:style, nom) : modèles écrits par generate_scepter_variants.py.
VARIANT_STYLES = [(0.5, "lantern"), (1.0, "key")]


def ring(prefix, radius, y, teeth, phase, size, material):
    cubes = []
    for k in range(teeth):
        a = math.radians(phase + k * 360.0 / teeth)
        cx, cz = 8 + radius * math.cos(a), 8 + radius * math.sin(a)
        h = size / 2
        cubes.append(base.Cube(f"{prefix}_{k}", [round(cx - h, 3), y - h, round(cz - h, 3)],
                               [round(cx + h, 3), y + h, round(cz + h, 3)], material))
    return cubes


def scepter(frame, rings=True):
    cubes = [
        base.Cube("ferrule", [7, -8, 7], [9, -7, 9], "brass"),
        base.Cube("shaft", [7.3, -7, 7.3], [8.7, 14, 8.7], "copper_dark"),
        base.Cube("grip", [7, -1, 7], [9, 4, 9], "leather"),
        base.Cube("band_low", [6.8, 4, 6.8], [9.2, 4.6, 9.2], "brass"),
        base.Cube("band_rune", [7.1, 8.6, 7.1], [8.9, 9.4, 8.9], "glow"),
        base.Cube("collar", [6.5, 13.5, 6.5], [9.5, 15, 9.5], "brass"),
        base.Cube("prong_west", [6, 14.5, 7.5], [7, 19.5, 8.5], "brass", "z", 22.5, [6.5, 14.5, 8]),
        base.Cube("prong_east", [9, 14.5, 7.5], [10, 19.5, 8.5], "brass", "z", -22.5, [9.5, 14.5, 8]),
        base.Cube("prong_south", [7.5, 14.5, 9], [8.5, 19.5, 10], "copper_light", "x", 22.5, [8, 14.5, 9.5]),
        base.Cube("prong_north", [7.5, 14.5, 6], [8.5, 19.5, 7], "copper_light", "x", -22.5, [8, 14.5, 6.5]),
        base.Cube("crystal", [6.7, 15.5, 6.7], [9.3, 22.5, 9.3], "glow", "y", 45, [8, 19, 8]),
        base.Cube("crystal_tip", [7.35, 22.5, 7.35], [8.65, 25, 8.65], "glow", "y", 45, [8, 23.75, 8]),
        base.Cube("crystal_base", [7.3, 15, 7.3], [8.7, 15.6, 8.7], "accent", "y", 45, [8, 15.3, 8]),
    ]
    if not rings:
        return cubes
    cubes += ring("tooth", 3.3, 18.5, 8, frame * 45.0 / FRAMES, 1.0, "brass")
    cubes += ring("rim", 3.0, 18.5, 8, frame * 45.0 / FRAMES + 22.5, 0.7, "copper")
    cubes += ring("gear", 2.4, 21.6, 6, -frame * 60.0 / FRAMES, 0.75, "brass")
    return cubes


def main():
    png_bytes = base.texture(ACCENT)
    (base.ASSETS / "textures/item" / f"{NAME}.png").write_bytes(png_bytes)
    first = scepter(0)
    base.check(NAME, first)
    display = base.weapon_display(first, GRIP)
    overrides = []
    for f in range(1, FRAMES):
        cubes = scepter(f)
        base.check(f"{NAME}_spin_{f}", cubes)
        base.write_json(base.ASSETS / "models/item" / f"{NAME}_spin_{f}.json", base.model_json(NAME, cubes, display))
        overrides.append({"predicate": {f"{base.NAMESPACE}:spin": f / FRAMES},
                          "model": f"{base.NAMESPACE}:item/{NAME}_spin_{f}"})
    bare = scepter(0, rings=False)
    base.check(f"{NAME}_bare", bare)
    base.write_json(base.ASSETS / "models/item" / f"{NAME}_bare.json", base.model_json(NAME, bare, display))
    base.write_json(base.ASSETS / "models/item" / f"{NAME}_hidden.json",
                    {"textures": {"particle": f"{base.NAMESPACE}:item/{NAME}"}, "elements": []})
    overrides.append({"predicate": {f"{base.NAMESPACE}:gesture": 1},
                      "model": f"{base.NAMESPACE}:item/{NAME}_hidden"})
    # Variantes à comparer (generate_scepter_variants.py) : propriété arcadia_dungeon:style, 0,5 lanterne, 1 clé ;
    # la dernière règle qui convient l'emporte, d'où le modèle vide du geste en dernier.
    for value, variant in VARIANT_STYLES:
        overrides.append({"predicate": {f"{base.NAMESPACE}:style": value},
                          "model": f"{base.NAMESPACE}:item/{NAME}_{variant}"})
    overrides.append({"predicate": {f"{base.NAMESPACE}:style": VARIANT_STYLES[0][0], f"{base.NAMESPACE}:gesture": 1},
                      "model": f"{base.NAMESPACE}:item/{NAME}_hidden"})
    base.write_json(base.ASSETS / "models/item" / f"{NAME}.json", base.model_json(NAME, first, display, overrides))
    base.write_json(base.ART / f"{NAME}.bbmodel", base.bbmodel(NAME, first, display, png_bytes))
    print(f"{NAME}: {len(first)} cubes, {FRAMES} images")


if __name__ == "__main__":
    main()
