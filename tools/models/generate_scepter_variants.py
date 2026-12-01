"""Sceptre de brume, deux variantes à comparer : « lanterne du palais » (lantern) et « clé de la porte » (key).

Silhouette commune (corps) : long manche fin en laiton sombre, bagues gravées de runes, pommeau à étages, collet et
anneau d'attache de la chaînette. La tête et la chaînette sont animées : dessinées en maillage par le jeu
(client/mist/ScepterHeadLantern, ScepterHeadKey, ScepterItemRenderer), aux mêmes cotes que les cubes de repos écrits
ici. Fichiers écrits par variante V :

    models/item/mist_scepter_V.json       modèle « builtin/entity » (rendu par le code), cadrages des vues
    models/item/mist_scepter_V_body.json  corps fixe, dessiné par le rendu de l'objet
    textures/item/mist_scepter_V.png      texture à cases de matériaux (la tête en maillage y puise aussi)
    art/blockbench/mist_scepter_V.bbmodel sceptre entier au repos (corps + tête), pour Blockbench

Le choix entre les variantes se fait par l'objet (composant arcadia_dungeon:scepter_style, propriété de modèle
arcadia_dungeon:style, branchée dans generate_scepter_model.py). Pour retirer une variante : l'ôter de VARIANTS.

    python tools/models/generate_scepter_variants.py
"""
import math

import generate_item_models as base

GRIP = [8, 1.5, 8]


def ring_band(name, y, height, material, half=0.8):
    return base.Cube(name, [8 - half, y, 8 - half], [8 + half, y + height, 8 + half], material)


def body():
    """Corps commun : pommeau à étages, manche fin, poignée, bagues gravées, collet, anneau de la chaînette."""
    return [
        base.Cube("pommel_drop", [7.6, -10.2, 7.6], [8.4, -9.4, 8.4], "accent"),
        base.Cube("pommel_tier1", [6.7, -9.4, 6.7], [9.3, -8.4, 9.3], "brass"),
        base.Cube("pommel_tier2", [7.0, -8.4, 7.0], [9.0, -7.5, 9.0], "copper_dark"),
        base.Cube("pommel_tier3", [7.3, -7.5, 7.3], [8.7, -6.8, 8.7], "brass"),
        base.Cube("shaft", [7.55, -6.8, 7.55], [8.45, 14.0, 8.45], "copper_dark"),
        base.Cube("grip", [7.35, -1.2, 7.35], [8.65, 3.4, 8.65], "leather"),
        ring_band("band_rune_low", -2.4, 0.8, "rune"),
        ring_band("band_lip_low", -1.6, 0.3, "brass", 0.85),
        ring_band("band_rune_mid", 4.0, 0.8, "rune"),
        ring_band("band_rune_high", 8.8, 0.8, "rune"),
        ring_band("band_lip_high", 9.6, 0.3, "brass", 0.85),
        ring_band("band_rune_top", 12.0, 0.7, "rune", 0.75),
        base.Cube("collar_low", [6.9, 13.6, 6.9], [9.1, 14.4, 9.1], "brass"),
        base.Cube("collar_high", [7.2, 14.4, 7.2], [8.8, 15.0, 8.8], "copper_dark"),
        base.Cube("chain_eye", [9.1, 13.7, 7.75], [9.7, 14.3, 8.25], "brass"),
    ]


# ---------------------------------------------------------------- tête A : lanterne du palais

LANTERN_COLUMN_R = 1.85
LANTERN_COLUMN_Y = (15.9, 20.5)
LANTERN_DOME_Y = 21.1


def lantern_head():
    """Tête au repos (mêmes cotes que ScepterHeadLantern) : socle, quatre colonnettes, entablement, coupole."""
    cubes = [
        base.Cube("plate", [5.7, 15.0, 5.7], [10.3, 15.6, 10.3], "brass"),
        base.Cube("plate_under", [6.4, 14.7, 6.4], [9.6, 15.0, 9.6], "copper_dark"),
        base.Cube("plate_step", [6.6, 15.6, 6.6], [9.4, 15.9, 9.4], "copper_dark"),
    ]
    y0, y1 = LANTERN_COLUMN_Y
    for k in range(4):
        a = math.radians(45 + 90 * k)
        cx, cz = 8 + LANTERN_COLUMN_R * math.cos(a), 8 + LANTERN_COLUMN_R * math.sin(a)
        cubes.append(base.Cube(f"column_{k}", [cx - 0.25, y0, cz - 0.25], [cx + 0.25, y1, cz + 0.25],
                               "copper_light"))
    side = LANTERN_COLUMN_R * math.sqrt(2) / 2
    cubes += [
        base.Cube("entablature_n", [8 - side - 0.3, y1, 8 - side - 0.3], [8 + side + 0.3, y1 + 0.6, 8 - side + 0.3],
                  "brass"),
        base.Cube("entablature_s", [8 - side - 0.3, y1, 8 + side - 0.3], [8 + side + 0.3, y1 + 0.6, 8 + side + 0.3],
                  "brass"),
        base.Cube("entablature_w", [8 - side - 0.3, y1, 8 - side + 0.3], [8 - side + 0.3, y1 + 0.6, 8 + side - 0.3],
                  "brass"),
        base.Cube("entablature_e", [8 + side - 0.3, y1, 8 - side + 0.3], [8 + side + 0.3, y1 + 0.6, 8 + side - 0.3],
                  "brass"),
        # Coupole en trois tambours (le jeu la dessine en huit pétales qui s'ouvrent).
        base.Cube("dome_1", [6.2, LANTERN_DOME_Y, 6.2], [9.8, LANTERN_DOME_Y + 0.7, 9.8], "brass"),
        base.Cube("dome_2", [6.7, LANTERN_DOME_Y + 0.7, 6.7], [9.3, LANTERN_DOME_Y + 1.3, 9.3], "brass"),
        base.Cube("dome_3", [7.3, LANTERN_DOME_Y + 1.3, 7.3], [8.7, LANTERN_DOME_Y + 1.8, 8.7], "brass"),
        base.Cube("finial", [7.65, LANTERN_DOME_Y + 1.8, 7.65], [8.35, LANTERN_DOME_Y + 2.6, 8.35], "accent"),
        base.Cube("orb", [7.05, 17.4, 7.05], [8.95, 19.3, 8.95], "glow"),
    ]
    return cubes


# ---------------------------------------------------------------- tête B : clé de la porte

KEY_HALF = 2.15
KEY_SPRING = 21.0


def key_head():
    """Tête au repos (mêmes cotes que ScepterHeadKey) : seuil, deux piédroits, arc en plein cintre, clé de voûte."""
    cubes = [
        base.Cube("sill", [5.3, 15.0, 7.2], [10.7, 15.7, 8.8], "brass"),
        base.Cube("sill_under", [6.2, 14.6, 7.4], [9.8, 15.0, 8.6], "copper_dark"),
        base.Cube("jamb_w", [8 - KEY_HALF - 0.35, 15.7, 7.45], [8 - KEY_HALF + 0.35, KEY_SPRING, 8.55], "brass"),
        base.Cube("jamb_e", [8 + KEY_HALF - 0.35, 15.7, 7.45], [8 + KEY_HALF + 0.35, KEY_SPRING, 8.55], "brass"),
        base.Cube("veil", [8 - KEY_HALF + 0.35, 15.7, 7.95], [8 + KEY_HALF - 0.35, KEY_SPRING + 1.4, 8.05], "ink"),
    ]
    for k in range(1, 8):
        a = math.radians(180 - k * 22.5)
        cx, cy = 8 + KEY_HALF * math.cos(a), KEY_SPRING + KEY_HALF * math.sin(a)
        cubes.append(base.Cube(f"voussoir_{k}", [cx - 0.4, cy - 0.4, 7.45], [cx + 0.4, cy + 0.4, 8.55],
                               "copper_light" if k == 4 else "brass"))
    return cubes


def scepter_display(cubes):
    """Cadrages : comme les armes, mais tenu droit comme un bâton en 3e personne, et plus petit et penché en
    avant en 1re personne pour que la tête reste dans le champ."""
    display = base.weapon_display(cubes, GRIP)
    g = base.centered(GRIP)
    display["thirdperson_righthand"] = base.matched([0, -90, 55], [0, 4, 0.5], 0.85, base.VANILLA_GRIP,
                                                    [0, -90, -68], g)
    display["firstperson_righthand"] = base.matched([0, -90, 25], [1.13, 3.2, 1.13], 0.52, base.VANILLA_GRIP,
                                                    [0, -90, 12], g)
    display["firstperson_righthand"]["translation"][1] -= 1.5
    return display


VARIANTS = {
    "lantern": {"accent": (0xD8, 0xE8, 0xFF), "head": lantern_head},
    "key": {"accent": (0xB8, 0xC8, 0xFF), "head": key_head},
}


def main():
    for variant, spec in VARIANTS.items():
        name = f"mist_scepter_{variant}"
        png_bytes = base.texture(spec["accent"])
        (base.ASSETS / "textures/item" / f"{name}.png").write_bytes(png_bytes)
        corpus = body()
        whole = corpus + spec["head"]()
        base.check(name, whole)
        display = scepter_display(whole)
        tex = f"{base.NAMESPACE}:item/{name}"
        body_model = base.model_json(name, corpus, display)
        base.write_json(base.ASSETS / "models/item" / f"{name}_body.json", body_model)
        base.write_json(base.ASSETS / "models/item" / f"{name}.json", {
            "credit": "Arcadia Dungeon - tools/models/generate_scepter_variants.py",
            "parent": "minecraft:builtin/entity", "gui_light": "front",
            "textures": {"particle": tex}, "display": display})
        base.write_json(base.ART / f"{name}.bbmodel", base.bbmodel(name, whole, display, png_bytes))
        print(f"{name}: corps {len(corpus)} cubes, entier {len(whole)} cubes")


if __name__ == "__main__":
    main()
