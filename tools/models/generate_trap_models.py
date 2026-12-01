"""Génère les mécanismes des pièges « magie et mécanique » : textures PNG, sources Blockbench (.bbmodel), géométries Java.

Dix pièges (docs/PIEGES.md), un modèle chacun : boîtiers de cuivre et de laiton rivetés sur acier sombre, un cœur de
cristal (le noyau qu'on frappe pour désarmer) et un voyant qui s'allume au télégraphe. Réutilise les briques de
tools/models/generate_enemy_models.py (Box, Bone, mirror, pack, texture, java, bbmodel) sans changer leurs sorties.

Coordonnées Blockbench : pixels, y vers le haut, sol en y = 0, noyau en (0, 0, 0), avant du piège vers le nord -z
(direction de la ligne du piège). Os lus par l'animation (client/entity/trap/TrapModel) :
  body   boîtier fixe            lamp   voyant (lumineux)        core   cœur de cristal (lumineux)
  rotor  tourne sur y            arm    pièce mobile du piège    blade  tourne dans le plan de la lame (x)
  beam   pivot de la lame pendulaire (déplacé au-dessus de la ligne)

  textures neoforge/src/main/resources/assets/arcadia_dungeon/textures/entity/trap/<id>.png  (box UV)
  géométrie neoforge/src/main/java/com/arcadia/dungeon/client/entity/trap/<Nom>Geometry.java
  sources  art/blockbench/trap_<id>.bbmodel

Usage : python tools/models/generate_trap_models.py
"""
import json

import generate_enemy_models as enemy
from generate_enemy_models import Bone, Box, mirror
from model_parts import gear, rivets

ROOT = enemy.ROOT
ASSETS = enemy.ASSETS
ART = enemy.ART
JAVA_DIR = ROOT / "neoforge/src/main/java/com/arcadia/dungeon/client/entity/trap"
TEXTURE = 64
BOX = (1.0, 1.0)

VIOLET = (0x8C, 0x6B, 0xFF)
AMBER = (0xFF, 0xB3, 0x47)
ORANGE = (0xFF, 0x8A, 0x3D)
RIFT = (0xA0, 0x5C, 0xFF)
STEAM = (0xFF, 0xE2, 0xB0)
TESLA = (0x7F, 0xD8, 0xFF)
GOLD = (0xFF, 0xC8, 0x57)
RED = (0xFF, 0x5A, 0x36)
CRYSTAL = (0xD0, 0x7C, 0xFF)
SAW = (0xFF, 0xD2, 0x7F)


def glow(name, origin, boxes):
    return Bone(name, origin, boxes=[Box(n, a, b, "glow") for n, a, b in boxes], glow=True)


def lamp(x, y, z):
    """Voyant sous un chapeau de cuivre, sur un culot de laiton : s'allume au télégraphe."""
    return [Box("lamp_socket", [x - 1, y, z - 1], [x + 1, y + 1, z + 1], "brass", "rivets"),
            Box("lamp_hat", [x - 1.5, y + 3, z - 1.5], [x + 1.5, y + 4, z + 1.5], "copper_dark")],         glow("lamp", (x, y + 1, z), [("lamp_bulb", [x - 1, y + 1, z - 1], [x + 1, y + 3, z + 1])])


def core(x, y, z, size=2):
    """Cœur de cristal du piège (losange à facettes), dans une cage de laiton à quatre montants et fleuron."""
    s = size
    top = y + 2 * s + 2
    cage = [Box("cage_base", [x - s - 1, y, z - s - 1], [x + s + 1, y + 1, z + s + 1], "brass", "rivets"),
            Box("cage_post_r", [x + s, y + 1, z - s - 1], [x + s + 1, top, z - s], "copper_dark"),
            Box("cage_post_l", [x - s - 1, y + 1, z + s], [x - s, top, z + s + 1], "copper_dark"),
            Box("cage_post_f", [x - s - 1, y + 1, z - s - 1], [x - s, top, z - s], "copper_dark"),
            Box("cage_post_b", [x + s, y + 1, z + s], [x + s + 1, top, z + s + 1], "copper_dark"),
            Box("cage_cap", [x - s, top, z - s], [x + s, top + 1, z + s], "brass", "rivets"),
            Box("cage_finial", [x - 0.5, top + 1, z - 0.5], [x + 0.5, top + 2, z + 0.5], "gold")]
    return cage, Bone("core", (x, y + s + 1, z), (0, 45, 0), [
        Box("crystal", [x - s + 0.5, y + 1.5, z - s + 0.5], [x + s - 0.5, y + 2 * s + 0.5, z + s - 0.5], "glow",
            "facets") if s >= 2 else Box("crystal", [x - s, y + 1, z - s], [x + s, y + 2 * s + 1, z + s], "glow"),
        Box("crystal_tip", [x - 0.5, y + 2 * s + 0.5, z - 0.5], [x + 0.5, y + 2 * s + 1.5, z + 0.5], "glow")],
        glow=True)


def chain_snare():
    cage, crystal = core(0, 1, 0)
    socket_lamp, bulb = lamp(6, 1, 6)
    plate = [Box("seal", [-8, 0, -8], [8, 1, 8], "steel_dark", "plates")]
    for i, (x, z) in enumerate(((-7, -7), (5, -7), (-7, 5), (5, 5))):
        plate.append(Box(f"portal_{i}", [x, 1, z], [x + 2, 2, z + 2], "copper", "rivets"))
    ring = glow("ring_glow", (0, 1, 0), [("rune_n", [-4, 1, -6], [4, 2, -5]), ("rune_s", [-4, 1, 5], [4, 2, 6]),
                                          ("rune_e", [5, 1, -4], [6, 2, 4]), ("rune_w", [-6, 1, -4], [-5, 2, 4])])
    rotor = Bone("rotor", (0, 1, 0), boxes=[Box("dial", [-3, 1, -3], [3, 2, 3], "brass", "teeth")])
    plate += rivets("seal_rivet", [(x, 1.25, z) for x, z in ((-3, -7.5), (3, -7.5), (-3, 7.5), (3, 7.5),
                                                              (-7.5, 0), (7.5, 0))], "brass", 1, 0.2)
    plate += [Box(f"anchor_{i}", [x - 0.5, 2, z - 0.5], [x + 0.5, 3, z + 0.5], "steel_dark")
              for i, (x, z) in enumerate(((-6, -6), (6, -6), (-6, 6), (6, 6)))]
    body = Bone("body", (0, 0, 0), boxes=plate + cage + socket_lamp, children=[ring, rotor])
    return Bone("root", (0, 0, 0), children=[body, crystal, bulb])


def pendulum():
    cage, crystal = core(0, 8, 2)
    socket_lamp, bulb = lamp(-4, 8, 4)
    body = Bone("body", (0, 0, 0), boxes=[
        Box("gearbox", [-4, 0, 0], [4, 7, 5], "copper", "plates"),
        Box("gearbox_cap", [-5, 7, -1], [5, 8, 6], "brass", "rivets"),
        Box("ratchet", [4, 2, 1], [5, 6, 4], "steel_dark", "teeth"),
        Box("gearbox_band", [-4.5, 2, -0.5], [4.5, 3, 5.5], "brass", "rivets"),
    ] + cage + socket_lamp, children=[gear("box_cog", (-4, 4, 2.5), 3, 1, "zy", "brass", "copper_dark", hub="steel")])
    blade = [Box("rod", [-1, -44, -1], [1, 0, 1], "steel_dark"),
             Box("rod_collar", [-2, -26, -2], [2, -24, 2], "brass", "rivets"),
             Box("blade_core", [-1, -50, -9], [1, -44, 9], "steel", "edge"),
             Box("blade_tip_n", [-1, -48, -12], [1, -45, -9], "steel"),
             Box("blade_tip_s", [-1, -48, 9], [1, -45, 12], "steel"),
             Box("blade_spine", [-2, -45, -6], [2, -43, 6], "copper_dark", "rivets")]
    arm = Bone("arm", (0, 0, 0), boxes=blade, children=[
        glow("edge_glow", (0, -50, 0), [("edge", [-1, -51, -8], [1, -50, 8])])])
    beam = Bone("beam", (0, 0, 0), boxes=[
        Box("axle", [-8, -1, -1], [8, 1, 1], "steel_dark"),
        Box("hub_r", [5, -3, -3], [8, 3, 3], "copper", "rivets"),
        Box("hub_l", [-8, -3, -3], [-5, 3, 3], "copper", "rivets"),
    ], children=[arm])
    return Bone("root", (0, 0, 0), children=[body, crystal, bulb, beam])


def piston_wall():
    cage, crystal = core(6, 5, 6, size=1)
    socket_lamp, bulb = lamp(-6, 16, 6)
    body = Bone("body", (0, 0, 0), boxes=[
        Box("housing", [-8, 0, 4], [8, 16, 8], "copper", "plates"),
        Box("frame_top", [-8, 16, 2], [8, 18, 8], "brass", "rivets"),
        Box("frame_bottom", [-8, 0, 2], [8, 2, 4], "brass", "rivets"),
        Box("cylinder", [-5, 3, 2], [5, 13, 4], "steel_dark", "vents"),
        Box("gauge", [2, 13, 8], [5, 16, 9], "brass", "gauge"),
        Box("pipe_r", [7, 2, 8], [8, 16, 9], "copper_light", "bands"),
    ] + cage + socket_lamp, children=[gear("housing_cog", (-3, 8, 8), 4, 1, "xy", "brass", "copper_dark", hub="steel"),
                                      
        glow("vent_glow", (0, 8, 2), [("vent_r", [6, 4, 2], [7, 12, 3]), ("vent_l", [-7, 4, 2], [-6, 12, 3])])])
    arm = Bone("arm", (0, 8, 2), boxes=[
        Box("rod", [-2, 6, -2], [2, 10, 2], "steel"),
        Box("head", [-7, 1, -4], [7, 15, -2], "steel_dark", "rivets"),
        Box("head_rim", [-8, 0, -5], [8, 16, -4], "copper_dark", "plates"),
    ], children=[glow("head_glow", (0, 8, -5), [("seal_glow", [-3, 6, -6], [3, 10, -5])])])
    return Bone("root", (0, 0, 0), children=[body, crystal, bulb, arm])


def collapse_rift():
    cage, crystal = core(0, 1, 0)
    socket_lamp, bulb = lamp(0, 7, 0)
    body = Bone("body", (0, 0, 0), boxes=[
        Box("keystone", [-4, 0, -4], [4, 1, 4], "ink", "plates"),
        Box("key_n", [-1, 0, -7], [1, 1, -4], "copper_dark"),
        Box("key_s", [-1, 0, 4], [1, 1, 7], "copper_dark"),
        Box("key_e", [4, 0, -1], [7, 1, 1], "copper_dark"),
        Box("key_w", [-7, 0, -1], [-4, 1, 1], "copper_dark"),
    ] + cage, children=[glow("crack_glow", (0, 1, 0), [("crack_a", [-6, 1, -1], [6, 2, 0]),
                                                        ("crack_b", [0, 1, -6], [1, 2, 6])])])
    rotor = Bone("rotor", (0, 7, 0), boxes=[Box("orbit_ring", [-3, 6, -3], [3, 7, 3], "brass", "teeth")])
    lamp_bone = Bone("lamp_mount", (0, 0, 0), boxes=socket_lamp)
    return Bone("root", (0, 0, 0), children=[body, crystal, bulb, rotor, lamp_bone])


def steam_vents():
    cage, crystal = core(5, 1, 3, size=1)
    socket_lamp, bulb = lamp(-4, 9, 4)
    body = Bone("body", (0, 0, 0), boxes=[
        Box("boiler", [-6, 0, 1], [3, 8, 7], "copper", "rivets"),
        Box("boiler_band", [-7, 3, 0], [4, 5, 8], "brass"),
        Box("pipe", [-1, 0, -8], [1, 2, 1], "copper_dark"),
        Box("gauge", [-5.5, 8, 1.5], [-2.5, 11, 2.5], "brass", "gauge"),
        Box("chimney", [0, 8, 4], [2, 12, 6], "steel_dark", "bands"),
        Box("chimney_cap", [-0.5, 12, 3.5], [2.5, 13, 6.5], "brass"),
    ] + cage + socket_lamp, children=[glow("firebox", (0, 1, 1), [("fire", [-4, 1, 0], [1, 3, 1])])])
    rotor = Bone("rotor", (0, 9, 5), boxes=[Box("valve", [-1, 8, 3], [1, 10, 7], "brass", "teeth"),
                                            Box("valve_bar", [-2, 9, 4], [2, 10, 6], "steel_dark")])
    return Bone("root", (0, 0, 0), children=[body, crystal, bulb, rotor])


def tesla_coils():
    socket_lamp, bulb = lamp(4, 1, 4)
    body = Bone("body", (0, 0, 0), boxes=[
        Box("base", [-4, 0, -4], [4, 3, 4], "steel_dark", "plates"),
        Box("insulator", [-2, 3, -2], [2, 9, 2], "ink_light", "bands"),
        Box("disc_1", [-3, 4, -3], [3, 5, 3], "glass"),
        Box("disc_2", [-3, 7, -3], [3, 8, 3], "glass"),
        Box("coil_1", [-3, 9, -3], [3, 11, 3], "copper", "bands"),
        Box("coil_2", [-3, 12, -3], [3, 14, 3], "copper", "bands"),
        Box("coil_3", [-3, 15, -3], [3, 17, 3], "copper", "bands"),
        Box("mast", [-1, 9, -1], [1, 20, 1], "brass"),
    ] + socket_lamp)
    rotor = Bone("rotor", (0, 21, 0), boxes=[Box("toroid_n", [-4, 20, -4], [4, 22, -2], "brass", "rivets"),
                                             Box("toroid_s", [-4, 20, 2], [4, 22, 4], "brass", "rivets"),
                                             Box("toroid_e", [2, 20, -2], [4, 22, 2], "brass", "rivets"),
                                             Box("toroid_w", [-4, 20, -2], [-2, 22, 2], "brass", "rivets")])
    crystal = glow("core", (0, 21, 0), [("orb", [-1, 20, -1], [1, 23, 1])])
    return Bone("root", (0, 0, 0), children=[body, rotor, crystal, bulb])


def gear_grinder():
    cage, crystal = core(0, 1, 0)
    socket_lamp, bulb = lamp(6, 1, -6)
    slots = []
    for i, z in enumerate((-6, -1, 4)):
        slots.append(Box(f"slot_{i}", [-7, 0, z], [7, 1, z + 2], "ink"))
    body = Bone("body", (0, 0, 0), boxes=[
        Box("frame_n", [-8, 0, -8], [8, 1, -7], "brass", "rivets"),
        Box("frame_s", [-8, 0, 7], [8, 1, 8], "brass", "rivets"),
        Box("frame_e", [7, 0, -7], [8, 1, 7], "brass", "rivets"),
        Box("frame_w", [-8, 0, -7], [-7, 1, 7], "brass", "rivets"),
    ] + slots + cage + socket_lamp + rivets("frame_rivet", [(x, 1.25, z) for x in (-7.5, 7.5) for z in (-7.5, 7.5)],
                                            "gold", 1, 0.2), children=[
        gear("grind_cog_e", (6, 1, 5), 2, 1, "zy", "brass", None), gear("grind_cog_w", (-7, 1, -5), 2, 1, "zy", "brass", None),
        glow("slot_glow", (0, 0, 0), [("heat_0", [-6, 1, -5], [6, 2, -4]),
                                                                       ("heat_1", [-6, 1, 0], [6, 2, 1])])])
    return Bone("root", (0, 0, 0), children=[body, crystal, bulb])


def bolt_rain():
    cage, crystal = core(0, 6, 0, size=1)
    socket_lamp, bulb = lamp(0, 1, 5)
    leg = [Box("leg_r", [3, 0, -1], [4, 6, 1], "copper_dark")]
    body = Bone("body", (0, 0, 0), boxes=[
        Box("foot", [-5, 0, -5], [5, 1, 5], "steel_dark", "plates"),
        Box("leg_n", [-1, 0, -4], [1, 6, -3], "copper_dark"),
        Box("hub", [-3, 5, -3], [3, 6, 3], "brass", "rivets"),
        Box("magazine", [-4, 1, 1], [-2, 5, 4], "copper", "bands"),
    ] + leg + mirror(leg) + cage + socket_lamp)
    rotor = Bone("rotor", (0, 11, 0), boxes=[Box("focus_ring", [-4, 10, -4], [4, 11, 4], "brass", "teeth")],
                 children=[glow("focus_glow", (0, 11, 0), [("focus", [-2, 11, -2], [2, 12, 2])])])
    return Bone("root", (0, 0, 0), children=[body, crystal, bulb, rotor])


def crystal_turret():
    socket_lamp, bulb = lamp(6, 1, 6)
    body = Bone("body", (0, 0, 0), boxes=[
        Box("hatch", [-7, 0, -7], [7, 1, 7], "steel_dark", "plates"),
        Box("hatch_rim", [-8, 0, -8], [8, 1, -7], "brass", "rivets"),
        Box("hatch_rim_s", [-8, 0, 7], [8, 1, 8], "brass", "rivets"),
    ] + socket_lamp)
    crystal = glow("core", (0, 12, 0), [("spire", [-2, 4, -2], [2, 20, 2]), ("spire_tip", [-1, 20, -1], [1, 24, 1])])
    rings = Bone("rotor", (0, 12, 0), boxes=[
        Box("ring_low", [-4, 6, -4], [4, 8, 4], "copper", "teeth"),
        Box("ring_high", [-3, 14, -3], [3, 16, 3], "brass", "rivets"),
    ])
    arm = Bone("arm", (0, 0, 0), boxes=[Box("pillar", [-3, 1, -3], [3, 6, 3], "copper_dark", "plates"),
                                        Box("emitter", [-1, 16, -4], [1, 18, -2], "steel")],
               children=[crystal, rings])
    return Bone("root", (0, 0, 0), children=[body, bulb, arm])


def saw_rail():
    cage, crystal = core(0, 1, 5, size=1)
    socket_lamp, bulb = lamp(-5, 9, 5)
    body = Bone("body", (0, 0, 0), boxes=[
        Box("motor", [-6, 0, 2], [6, 8, 8], "copper", "vents"),
        Box("motor_cap", [-7, 8, 1], [7, 9, 8], "brass", "rivets"),
        Box("motor_gauge", [-2, 4, 1], [1, 7, 2], "brass", "gauge"),
        Box("exhaust", [3, 9, 5], [5, 12, 7], "steel_dark", "bands"),
        Box("buffer", [-3, 0, 0], [3, 3, 2], "steel_dark"),
    ] + cage + socket_lamp)
    rotor = Bone("rotor", (5, 4, 5), boxes=[Box("flywheel", [6, 1, 2], [7, 7, 8], "brass", "teeth")])
    blade = Bone("blade", (0, 8, 0), boxes=[
        Box("disc", [-1, 1, -7], [1, 15, 7], "steel", "teeth"),
        Box("disc_v", [-1, 3, -9], [1, 13, 9], "steel", "teeth"),
        Box("disc_h", [-1, -1, -5], [1, 17, 5], "steel", "teeth"),
        Box("hub", [-2, 6, -2], [2, 10, 2], "brass", "rivets"),
    ], children=[glow("blade_glow", (0, 8, 0), [("hot_edge", [-1, 0, -1], [1, 1, 1])])])
    arm = Bone("arm", (0, 0, 0), boxes=[Box("carriage", [-3, 0, -3], [3, 2, 3], "copper_dark", "plates")],
               children=[blade])
    return Bone("root", (0, 0, 0), children=[body, crystal, bulb, rotor, arm])


MODELS = [
    ("chain_snare", "ChainSnareGeometry", chain_snare, VIOLET),
    ("pendulum", "PendulumGeometry", pendulum, AMBER),
    ("piston_wall", "PistonWallGeometry", piston_wall, ORANGE),
    ("collapse_rift", "CollapseRiftGeometry", collapse_rift, RIFT),
    ("steam_vents", "SteamVentsGeometry", steam_vents, STEAM),
    ("tesla_coils", "TeslaCoilsGeometry", tesla_coils, TESLA),
    ("gear_grinder", "GearGrinderGeometry", gear_grinder, GOLD),
    ("bolt_rain", "BoltRainGeometry", bolt_rain, RED),
    ("crystal_turret", "CrystalTurretGeometry", crystal_turret, CRYSTAL),
    ("saw_rail", "SawRailGeometry", saw_rail, SAW),
]


def main():
    JAVA_DIR.mkdir(parents=True, exist_ok=True)
    ART.mkdir(parents=True, exist_ok=True)
    (ASSETS / "textures/entity/trap").mkdir(parents=True, exist_ok=True)
    for model_id, cls, build, accent in MODELS:
        root = build()
        names = [b.name for b in root.walk()]
        assert len(names) == len(set(names)), f"{model_id} : noms d'os en double"
        for required in ("root", "body", "core", "lamp"):
            assert required in names, f"{model_id} : os {required} absent"
        for bone in root.walk():
            assert not bone.glow or all(b.material.startswith("glow") for b in bone.boxes), bone.name
        tex = TEXTURE
        try:
            enemy.pack(root, tex)
        except AssertionError:
            tex = 2 * TEXTURE
            enemy.pack(root, tex)
        png_bytes = enemy.texture(root, tex, accent)
        (ASSETS / f"textures/entity/trap/{model_id}.png").write_bytes(png_bytes)
        source = enemy.java(model_id, cls, root, tex)
        source = (source.replace("package com.arcadia.dungeon.client.entity.enemy;",
                                 "package com.arcadia.dungeon.client.entity.trap;")
                  .replace("generate_enemy_models.py", "generate_trap_models.py")
                  .replace(f"art/blockbench/{model_id}.bbmodel", f"art/blockbench/trap_{model_id}.bbmodel"))
        (JAVA_DIR / f"{cls}.java").write_text(source, encoding="utf-8", newline="\n")
        (ART / f"trap_{model_id}.bbmodel").write_text(
            json.dumps(enemy.bbmodel("trap_" + model_id, cls, root, png_bytes, tex, BOX), indent=2,
                       ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
        boxes = sum(len(b.boxes) for b in root.walk())
        print(f"{model_id}: {len(names)} os, {boxes} cubes")


if __name__ == "__main__":
    main()
