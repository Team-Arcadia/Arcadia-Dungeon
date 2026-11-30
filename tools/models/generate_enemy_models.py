"""Génère les ennemis du sanctuaire et leur boss : textures PNG, sources Blockbench (.bbmodel), géométries Java.

Une seule description par modèle (arbre d'os et de cubes, coordonnées Blockbench : pixels, y vers le haut, pieds en
(0, 0, 0), face vers le nord -z, droite de la créature vers +x) produit les trois fichiers. Déterministe : mêmes
entrées, mêmes octets.

  textures  neoforge/src/main/resources/assets/arcadia_dungeon/textures/entity/<id>.png  (box UV)
  géométrie neoforge/src/main/java/com/arcadia/dungeon/client/entity/enemy/<Nom>Geometry.java
  sources   art/blockbench/<id>.bbmodel  (format « Modded Entity », texture embarquée)

Os communs lus par l'animation (client.entity.enemy.EnemyModel) : root, body, head, arm_r, arm_l, leg_r, leg_l, et
selon le modèle weapon, shield, halo, gear, plate_r, plate_l, robe. Les os marqués `glow` ne portent que des cubes
lumineux, dessinés dans une passe émissive (yeux, cœurs, lames, cristaux).

DA « Magie et mécanique » : encre bleutée, cuivre, laiton, acier, lueur d'accent (ambre pour la garde d'airain,
violet pour l'arcaniste, or chaud pour le régent).
Usage : python tools/models/generate_enemy_models.py
"""
import base64
import json
import math
import struct
import uuid
import zlib
from pathlib import Path

from generate_item_models import (BRASS, COPPER, COPPER_DARK, COPPER_LIGHT, GLASS, INK, INK_LIGHT, LEATHER, STEEL,
                                  STEEL_DARK, mix, noise, shade)

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon"
JAVA_DIR = ROOT / "neoforge/src/main/java/com/arcadia/dungeon/client/entity/enemy"
ART = ROOT / "art/blockbench"
NAMESPACE = "arcadia_dungeon"
UUID_NS = uuid.UUID("9d4e2c71-5a3b-4f8e-8c21-3e5d7a9b0c41")

BASES = {
    "ink": INK, "ink_light": INK_LIGHT, "steel": STEEL, "steel_dark": STEEL_DARK, "copper": COPPER,
    "copper_light": COPPER_LIGHT, "copper_dark": COPPER_DARK, "brass": BRASS, "glass": GLASS, "leather": LEATHER,
}
AMBER = (0xFF, 0xB0, 0x4A)
VIOLET = (0xB4, 0x7C, 0xFF)
GOLD = (0xFF, 0xCC, 0x5A)


class Box:
    def __init__(self, name, frm, to, material, deco=None, inflate=0.0):
        self.name, self.frm, self.to, self.material = name, frm, to, material
        self.deco, self.inflate = deco, inflate
        self.size = [to[i] - frm[i] for i in range(3)]
        for s in self.size:
            assert s > 0 and float(s).is_integer(), (name, self.size)
        self.size = [int(s) for s in self.size]
        self.uv = None

    def key(self):
        return (*self.size, self.material, self.deco)

    def region(self):
        w, h, d = self.size
        return 2 * (w + d), d + h


class Bone:
    def __init__(self, name, origin, rotation=(0, 0, 0), boxes=(), children=(), glow=False):
        self.name, self.origin, self.rotation = name, list(origin), list(rotation)
        self.boxes, self.children, self.glow = list(boxes), list(children), glow

    def walk(self):
        yield self
        for c in self.children:
            yield from c.walk()


def mirror(boxes, suffix="_l"):
    """Boîtes symétriques par rapport au plan x = 0 (droite +x vers gauche -x)."""
    out = []
    for b in boxes:
        name = b.name.replace("_r", suffix) if "_r" in b.name else b.name + suffix
        out.append(Box(name, [-b.to[0], b.frm[1], b.frm[2]], [-b.frm[0], b.to[1], b.to[2]], b.material, b.deco,
                       b.inflate))
    return out


# ---------------------------------------------------------------- modèles

def soldier():
    leg_r = [Box("thigh_r", [0.5, 6, -2], [4.5, 12, 2], "steel_dark"),
             Box("greave_r", [0.5, 0, -2.5], [4.5, 6, 2.5], "copper", "rivets"),
             Box("knee_r", [1, 5, -3], [4, 7, -2], "brass")]
    arm_r = [Box("pauldron_r", [4.5, 19, -3], [8.5, 23, 3], "copper_light", "rivets"),
             Box("arm_r", [5, 12, -1.5], [8, 19, 1.5], "steel"),
             Box("gauntlet_r", [4.5, 10, -2], [8.5, 13, 2], "copper", "plates")]
    blade_glow = Bone("blade_glow", (6.5, 11, -3), boxes=[Box("edge", [6, 13, -16], [7, 14, -4], "glow")], glow=True)
    weapon = Bone("weapon", (6.5, 11, 0), boxes=[
        Box("grip", [6, 10, -2], [7, 12, 1], "leather"),
        Box("guard", [5, 9, -4], [8, 14, -3], "brass", "rivets"),
        Box("blade", [6, 10, -16], [7, 13, -4], "steel", "edge"),
        Box("tip", [6, 10.5, -17], [7, 12.5, -16], "steel"),
    ], children=[blade_glow])
    shield = Bone("shield", (-9, 15, 0), boxes=[
        Box("shield_plate", [-10, 10, -4], [-9, 19, 4], "copper_dark", "teeth"),
        Box("shield_boss", [-11, 13, -1], [-10, 16, 2], "brass", "rivets"),
    ])
    arm_l = Bone("arm_l", (-6.5, 21, 0), boxes=mirror(arm_r), children=[shield])
    eyes = Bone("eyes", (0, 25, -3), boxes=[Box("eyes", [-2, 25, -4], [2, 26, -3], "glow")], glow=True)
    head = Bone("head", (0, 22, 0), boxes=[
        Box("helm", [-3, 22, -3], [3, 29, 3], "brass", "helm"),
        Box("crest", [-0.5, 29, -3], [0.5, 31, 3], "copper_light"),
        Box("visor", [-2.5, 24, -3.5], [2.5, 27, -2.5], "ink"),
    ], children=[eyes])
    core = Bone("core", (0, 18, -3), boxes=[Box("core", [-1.5, 17, -4], [1.5, 19, -3], "glow")], glow=True)
    body = Bone("body", (0, 12, 0), boxes=[
        Box("belt", [-4.5, 11, -2.5], [4.5, 13, 2.5], "copper_dark", "rivets"),
        Box("tasset", [-4, 8, -3], [4, 12, -2], "copper", "plates"),
        Box("torso", [-4.5, 13, -3], [4.5, 22, 3], "copper", "plates"),
        Box("chest", [-3.5, 15, -3.5], [3.5, 21, -2.5], "brass", "rivets"),
        Box("boiler", [-3, 14, 3], [3, 21, 6], "steel_dark", "vents"),
        Box("pipe", [2, 19, 4], [3, 25, 5], "copper_light"),
    ], children=[head, core, Bone("arm_r", (6.5, 21, 0), boxes=arm_r, children=[weapon]), arm_l])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (2.5, 12, 0), boxes=leg_r), Bone("leg_l", (-2.5, 12, 0), boxes=mirror(leg_r)), body])


def marksman():
    leg_r = [Box("thigh_r", [0.5, 6, -1.5], [3.5, 12, 1.5], "steel_dark"),
             Box("boot_r", [0.5, 0, -2], [3.5, 6, 2], "copper", "rivets")]
    arm_r = [Box("arm_r", [3.5, 10, -1.5], [6.5, 21, 1.5], "steel"),
             Box("bracer_r", [3.5, 10, -2], [6.5, 14, 2], "copper", "plates")]
    bolt_glow = Bone("bolt_glow", (5, 11, -5), boxes=[Box("loaded_bolt", [4.5, 11, -12], [5.5, 12, -3], "glow")],
                     glow=True)
    weapon = Bone("weapon", (5, 10, 0), boxes=[
        Box("stock", [4.5, 9, -11], [5.5, 11, 2], "copper_dark", "edge"),
        Box("crank", [3.5, 7, -6], [6.5, 10, -2], "brass", "rivets"),
        Box("prod", [-1, 10, -10], [11, 11, -9], "steel_dark"),
        Box("prod_tip_r", [10, 10, -9], [11, 11, -7], "brass"),
        Box("prod_tip_l", [-1, 10, -9], [0, 11, -7], "brass"),
    ], children=[bolt_glow])
    eye = Bone("eyes", (1, 25, -4), boxes=[Box("lens", [0, 24, -5], [2, 26, -4], "glow")], glow=True)
    head = Bone("head", (0, 21, 0), boxes=[
        Box("hood", [-3, 21, -3], [3, 28, 3], "ink", "hood"),
        Box("mask", [-2, 22, -4], [2, 26, -3], "steel", "mask"),
        Box("brim", [-3.5, 26, -4], [3.5, 27, -2], "ink_light"),
    ], children=[eye])
    quiver_glow = Bone("quiver_glow", (1.5, 22, 3), boxes=[Box("fletch", [0.5, 22, 2.5], [2.5, 24, 3.5], "glow")],
                       glow=True)
    body = Bone("body", (0, 12, 0), boxes=[
        Box("torso", [-3.5, 12, -2], [3.5, 21, 2], "ink_light", "straps"),
        Box("coat", [-3.5, 7, 1], [3.5, 12, 3], "ink", "robe"),
        Box("bandolier", [-3.5, 15, -3], [3.5, 16, -2], "brass"),
        Box("quiver", [0, 13, 2], [3, 22, 4], "leather", "rivets"),
    ], children=[head, quiver_glow, Bone("arm_r", (5, 20, 0), boxes=arm_r, children=[weapon]),
                 Bone("arm_l", (-5, 20, 0), boxes=mirror(arm_r))])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (2, 12, 0), boxes=leg_r), Bone("leg_l", (-2, 12, 0), boxes=mirror(leg_r)), body])


def arcanist():
    sleeve_r = [Box("sleeve_r", [3.5, 10, -2], [6.5, 21, 2], "ink_light", "robe"),
                Box("cuff_r", [3.5, 10, -2.5], [6.5, 12, 2.5], "copper", "trim"),
                Box("hand_r", [4, 8, -1], [6, 10, 1], "steel")]
    crystal = Bone("crystal", (5, 26.5, 0), boxes=[Box("crystal", [4, 25, -1], [6, 28, 1], "glow")], glow=True)
    staff = Bone("weapon", (5, 9, 0), boxes=[
        Box("shaft", [4.5, -2, -0.5], [5.5, 24, 0.5], "copper_dark", "edge"),
        Box("ferrule", [4, -3, -1], [6, -1, 1], "brass"),
        Box("prong_e", [6, 24, -0.5], [7, 29, 0.5], "brass"),
        Box("prong_w", [3, 24, -0.5], [4, 29, 0.5], "brass"),
        Box("prong_n", [4.5, 24, -2], [5.5, 29, -1], "brass"),
        Box("prong_s", [4.5, 24, 1], [5.5, 29, 2], "brass"),
    ], children=[crystal])
    halo = Bone("halo", (0, 26, 4.5), boxes=[
        Box("halo_top", [-3, 29, 4], [3, 30, 5], "glow"), Box("halo_bottom", [-3, 22, 4], [3, 23, 5], "glow"),
        Box("halo_e", [3, 23, 4], [4, 29, 5], "glow"), Box("halo_w", [-4, 23, 4], [-3, 29, 5], "glow"),
    ], glow=True)
    eyes = Bone("eyes", (0, 24.5, -4), boxes=[Box("eyes", [-2, 24, -4.5], [2, 25, -3.5], "glow")], glow=True)
    head = Bone("head", (0, 21, 0), boxes=[
        Box("hood", [-3, 21, -3], [3, 28, 3], "ink", "hood"),
        Box("peak", [-2, 28, -1], [2, 30, 3], "ink_light"),
        Box("void", [-2, 22, -4], [2, 26, -3], "ink", "void"),
    ], children=[eyes, halo])
    core = Bone("core", (0, 17, -2.5), boxes=[Box("rune_core", [-1, 16, -3], [1, 18, -2], "glow")], glow=True)
    body = Bone("body", (0, 12, 0), boxes=[
        Box("torso", [-3.5, 12, -2], [3.5, 21, 2], "ink", "robe"),
        Box("sash", [-3.5, 12, -2.5], [3.5, 14, 2.5], "copper", "trim"),
        Box("mantle", [-4.5, 19, -3], [4.5, 22, 3], "copper_dark", "rivets"),
    ], children=[head, core, Bone("arm_r", (5, 20, 0), boxes=sleeve_r, children=[staff]),
                 Bone("arm_l", (-5, 20, 0), boxes=mirror(sleeve_r))])
    robe = Bone("robe", (0, 12, 0), boxes=[
        Box("skirt", [-4, 2, -3], [4, 12, 3], "ink_light", "robe"),
        Box("hem", [-4.5, 0, -3.5], [4.5, 2, 3.5], "copper_dark", "trim"),
    ])
    return Bone("root", (0, 0, 0), children=[robe, body])


def colossus():
    leg_r = [Box("thigh_r", [2, 7, -3], [8, 14, 3], "steel_dark", "vents"),
             Box("boot_r", [1.5, 0, -4], [8.5, 7, 4], "copper", "rivets")]
    arm_r = [Box("shoulder_r", [9, 28, -5], [16, 34, 5], "copper_light", "rivets"),
             Box("upper_r", [10.5, 18, -3], [14.5, 28, 3], "steel_dark", "vents"),
             Box("fist_r", [9, 8, -5], [17, 18, 5], "copper", "knuckles"),
             Box("piston_r", [11, 17, -4], [14, 22, -3], "brass")]
    furnace = Bone("furnace", (0, 23.5, -7), boxes=[Box("furnace", [-4, 21, -7.5], [4, 26, -6.5], "glow")], glow=True)
    eyes = Bone("eyes", (0, 34.5, -6), boxes=[Box("eyes", [-3, 34, -6.5], [3, 35, -5.5], "glow")], glow=True)
    head = Bone("head", (0, 33, -2), boxes=[
        Box("head", [-4, 32, -6], [4, 38, 0], "brass", "helm"),
    ], children=[eyes])
    body = Bone("body", (0, 14, 0), boxes=[
        Box("pelvis", [-8, 13, -5], [8, 17, 5], "copper_dark", "rivets"),
        Box("boiler", [-10, 17, -6], [10, 33, 6], "copper", "plates"),
        Box("grille", [-5, 20, -7], [5, 27, -6], "ink", "grille"),
        Box("chimney_l", [-8, 30, 2], [-5, 40, 5], "steel_dark", "vents"),
        Box("chimney_r", [5, 30, 2], [8, 38, 5], "steel_dark", "vents"),
    ], children=[head, furnace, Bone("arm_r", (12.5, 30, 0), boxes=arm_r),
                 Bone("arm_l", (-12.5, 30, 0), boxes=mirror(arm_r))])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (5, 14, 0), boxes=leg_r), Bone("leg_l", (-5, 14, 0), boxes=mirror(leg_r)), body])


def regent():
    leg_r = [Box("thigh_r", [1.5, 10, -3.5], [8.5, 20, 3.5], "steel_dark", "vents"),
             Box("greave_r", [1, 0, -4.5], [9, 10, 4.5], "copper", "rivets"),
             Box("knee_r", [1.5, 8, -5.5], [8.5, 12, -4.5], "brass")]
    arm_r = [Box("pauldron_r", [7, 32, -6], [18, 40, 6], "copper_light", "rivets"),
             Box("pauldron_spike_r", [12, 40, -1.5], [15, 43, 1.5], "brass"),
             Box("arm_r", [9, 22, -3.5], [16, 32, 3.5], "steel_dark", "vents"),
             Box("gauntlet_r", [8.5, 15, -4.5], [16.5, 23, 4.5], "copper", "knuckles")]
    mace_glow = Bone("mace_glow", (12.5, 1, -3.5), boxes=[Box("mace_rune", [10.5, -1, -4], [14.5, 3, -3], "glow")],
                     glow=True)
    mace = Bone("weapon", (12.5, 17, 0), boxes=[
        Box("haft", [11.5, 4, -1], [13.5, 17, 1], "copper_dark", "edge"),
        Box("mace_head", [9, -3, -3.5], [16, 5, 3.5], "brass", "rivets"),
        Box("mace_flange_e", [16, -2, -1], [18, 4, 1], "copper_light"),
        Box("mace_flange_w", [7, -2, -1], [9, 4, 1], "copper_light"),
        Box("mace_spike", [11.5, -6, -1], [13.5, -3, 1], "steel"),
    ], children=[mace_glow])
    orb = Bone("orb", (-12.5, 12, 0), boxes=[Box("orb", [-14.5, 10, -2], [-10.5, 14, 2], "glow")], glow=True)
    arm_l = Bone("arm_l", (-12.5, 36, 0), boxes=mirror(arm_r) + [
        Box("orb_cage_l", [-15, 13, -2.5], [-10, 15, 2.5], "brass", "teeth")], children=[orb])
    crown_glow = Bone("crown_glow", (0, 53, -5.5), boxes=[Box("crown_gem", [-1, 52, -6], [1, 54, -5], "glow")],
                      glow=True)
    eyes = Bone("eyes", (0, 45.5, -5), boxes=[Box("eyes", [-3.5, 45, -5.5], [3.5, 46, -4.5], "glow")], glow=True)
    head = Bone("head", (0, 39, 0), boxes=[
        Box("neck", [-2.5, 39, -2.5], [2.5, 41, 2.5], "steel_dark"),
        Box("mask", [-5, 41, -5], [5, 50, 4], "brass", "mask"),
        Box("crown", [-5.5, 50, -5.5], [5.5, 52, 4.5], "copper_light", "teeth"),
        Box("spike_ne", [4, 52, -5], [5, 56, -4], "brass"), Box("spike_nw", [-5, 52, -5], [-4, 56, -4], "brass"),
        Box("spike_se", [4, 52, 3], [5, 55, 4], "brass"), Box("spike_sw", [-5, 52, 3], [-4, 55, 4], "brass"),
        Box("spike_n", [-0.5, 52, -5], [0.5, 57, -4], "brass"),
    ], children=[eyes, crown_glow])
    core = Bone("core", (0, 31, -6.5), boxes=[Box("core", [-3, 28, -7], [3, 34, -6], "glow")], glow=True)
    plate_r = Bone("plate_r", (9, 31, -7), boxes=[Box("plate_r", [0, 25, -7.5], [9, 37, -6.5], "brass", "rivets")])
    plate_l = Bone("plate_l", (-9, 31, -7), boxes=[Box("plate_l", [-9, 25, -7.5], [0, 37, -6.5], "brass", "rivets")])
    gear_glow = Bone("gear_glow", (0, 32, 8.5), boxes=[Box("gear_hub", [-2.5, 29.5, 8], [2.5, 34.5, 9], "glow")],
                     glow=True)
    gear = Bone("gear", (0, 32, 7.5), boxes=[
        Box("gear_disc", [-11, 21, 7], [11, 43, 8], "copper_dark", "teeth"),
        Box("gear_tooth_x", [-14, 31, 7], [14, 33, 8], "brass"),
        Box("gear_tooth_y", [-1, 18, 7], [1, 46, 8], "brass"),
    ], children=[gear_glow])
    body = Bone("body", (0, 20, 0), boxes=[
        Box("waist", [-7, 19, -4.5], [7, 23, 4.5], "copper_dark", "rivets"),
        Box("tasset", [-7, 12, -5.5], [7, 20, -4.5], "copper", "plates"),
        Box("cape", [-9, 6, 6], [9, 38, 7], "ink", "robe"),
        Box("torso", [-10, 23, -6.5], [10, 39, 6.5], "copper", "plates"),
        Box("gorget", [-6, 37, -5], [6, 40, 4], "copper_dark", "rivets"),
    ], children=[head, core, plate_r, plate_l, gear, Bone("arm_r", (12.5, 36, 0), boxes=arm_r, children=[mace]),
                 arm_l])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (5, 20, 0), boxes=leg_r), Bone("leg_l", (-5, 20, 0), boxes=mirror(leg_r)), body])


MODELS = [
    # id, classe Java, modèle, taille de texture, couleur de lueur, boîte (largeur, hauteur)
    ("sanctum_soldier", "SoldierGeometry", soldier, 128, AMBER, (0.7, 2.0)),
    ("sanctum_marksman", "MarksmanGeometry", marksman, 128, AMBER, (0.6, 1.9)),
    ("sanctum_arcanist", "ArcanistGeometry", arcanist, 128, VIOLET, (0.6, 1.95)),
    ("sanctum_colossus", "ColossusGeometry", colossus, 128, AMBER, (1.4, 2.6)),
    ("sanctum_regent", "RegentGeometry", regent, 128, GOLD, (1.5, 3.6)),
]


# ---------------------------------------------------------------- texture (box UV)

def pack(root, tex):
    unique = {}
    for bone in root.walk():
        for box in bone.boxes:
            unique.setdefault(box.key(), box)
    order = sorted(unique.values(), key=lambda b: (-b.region()[1], -b.region()[0], b.name))
    x = y = shelf = 0
    placed = {}
    for box in order:
        rw, rh = box.region()
        if x + rw > tex:
            x, y, shelf = 0, y + shelf, 0
        assert x + rw <= tex and y + rh <= tex, f"texture pleine : {box.name}"
        placed[box.key()] = (x, y)
        x += rw
        shelf = max(shelf, rh)
    for bone in root.walk():
        for box in bone.boxes:
            box.uv = placed[box.key()]
    return [(placed[k], b) for k, b in unique.items()]


def faces(box):
    u, v = box.uv
    w, h, d = box.size
    return [("up", u + d, v, w, d), ("down", u + d + w, v, w, d),
            ("east", u, v + d, d, h), ("north", u + d, v + d, w, h),
            ("west", u + d + w, v + d, d, h), ("south", u + 2 * d + w, v + d, w, h)]


def face_pixel(material, deco, face, x, y, w, h, seed, accent):
    if material == "glow":
        r = math.hypot((x + 0.5 - w / 2) / max(1, w / 2), (y + 0.5 - h / 2) / max(1, h / 2)) / 1.42
        return mix(mix(accent, (255, 255, 255), 0.75), accent, min(1.0, r ** 1.1))
    c = shade(BASES[material], noise(x, y, seed) * 0.12)
    side = face not in ("up", "down")
    # Lumière venue du haut : faces hautes plus claires, dessous sombre, arêtes marquées.
    if face == "up":
        c = shade(c, 0.12)
    elif face == "down":
        c = shade(c, -0.35)
    elif side:
        c = shade(c, 0.1 - 0.25 * (y / max(1, h - 1)))
    if w >= 2 and h >= 2:
        if x == 0 or y == 0:
            c = shade(c, 0.18)
        elif x == w - 1 or y == h - 1:
            c = shade(c, -0.28)
    if deco in ("rivets", "knuckles") and side and w >= 3 and h >= 3:
        corners = ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2))
        if (x, y) in corners or deco == "knuckles" and y == 1 and x % 2 == 1:
            return mix(BRASS, (255, 255, 255), 0.35)
    if deco == "plates" and side and y > 0 and y % 4 == 0:
        return shade(c, -0.35)
    if deco == "plates" and side and y > 0 and y % 4 == 1:
        return shade(c, 0.15)
    if deco == "vents" and side and 1 <= x <= w - 2 and y % 2 == 1 and y < h - 1:
        return shade(INK, -0.2)
    if deco == "teeth" and (x + y) % 3 == 0:
        return shade(c, 0.2)
    if deco == "grille" and side and (x % 2 == 0 or y % 2 == 0):
        return shade(mix(INK, accent, 0.25), -0.1)
    if deco == "edge" and side and y == 0:
        return mix(c, (255, 255, 255), 0.5)
    if deco == "helm" and face == "north" and h >= 5 and y in (h // 2 - 1, h // 2) and 0 < x < w - 1:
        return shade(INK, -0.3)
    if deco == "hood":
        return shade(c, -0.15 * (1 - y / max(1, h - 1)) if face != "north" else -0.4)
    if deco == "void":
        return shade(INK, -0.5)
    if deco == "mask" and face == "north" and h >= 4:
        if y in (h // 2 - 1, h // 2) and (x in (1, 2) or x in (w - 3, w - 2)):
            return shade(INK, -0.4)
        if x == w // 2 and y > h // 2:
            return shade(c, -0.25)
    if deco == "robe" and side:
        if x % 3 == 1:
            c = shade(c, -0.12)
        if y >= h - 1:
            return COPPER_DARK
    if deco == "trim" and side and (x + y) % 2 == 0:
        return shade(BRASS, 0.1)
    if deco == "straps" and side and abs((x - y) % max(1, w) - w // 2) <= 0:
        return LEATHER
    return c


def texture(root, tex, accent):
    pixels = [[(0, 0, 0, 0)] * tex for _ in range(tex)]
    for index, ((u, v), box) in enumerate(pack(root, tex)):
        for face, fx, fy, fw, fh in faces(box):
            for y in range(fh):
                for x in range(fw):
                    r, g, b = face_pixel(box.material, box.deco, face, x, y, fw, fh, index * 7 + len(face), accent)
                    pixels[fy + y][fx + x] = (r, g, b, 255)
    return png(pixels, tex)


def png(pixels, tex):
    raw = b"".join(b"\x00" + bytes(v for p in row for v in p) for row in pixels)

    def chunk(tag, data):
        body = tag + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", tex, tex, 8, 6, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


# ---------------------------------------------------------------- Java (LayerDefinition)

def f(v):
    v = round(v, 4)
    if v == 0:
        v = 0.0
    return f"{v}F"


def java(model_id, cls, root, tex):
    """Conversion Blockbench → Minecraft : x et y inversés, racine décalée de 24 pixels ; rotations x, y inversées."""
    lines, names, glow = [], [], []

    def emit(bone, parent_var, parent_origin):
        o, p = bone.origin, parent_origin
        off = (-(o[0] - p[0]), -(o[1] - p[1]), o[2] - p[2])
        rot = (-math.radians(bone.rotation[0]), -math.radians(bone.rotation[1]), math.radians(bone.rotation[2]))
        cubes = "CubeListBuilder.create()"
        for b in bone.boxes:
            x, y, z = o[0] - b.to[0], o[1] - b.to[1], b.frm[2] - o[2]
            deform = f", new CubeDeformation({f(b.inflate)})" if b.inflate else ""
            cubes += (f"\n                .texOffs({b.uv[0]}, {b.uv[1]}).addBox({f(x)}, {f(y)}, {f(z)}, "
                      f"{f(b.size[0])}, {f(b.size[1])}, {f(b.size[2])}{deform})")
        var = "p_" + bone.name
        lines.append(f"        PartDefinition {var} = {parent_var}.addOrReplaceChild(\"{bone.name}\", {cubes},\n"
                     f"                PartPose.offsetAndRotation({', '.join(f(v) for v in off)}, "
                     f"{', '.join(f(v) for v in rot)}));")
        names.append(bone.name)
        glow.append(bone.glow)
        for c in bone.children:
            emit(c, var, o)

    emit(root, "mesh.getRoot()", (0, 24, 0))
    paths = []

    def path(bone, prefix):
        here = prefix + [bone.name]
        paths.append(here)
        for c in bone.children:
            path(c, here)

    path(root, [])
    lookups = "\n".join("        parts[{}] = root{};".format(
        i, "".join(f".getChild(\"{n}\")" for n in p)) for i, p in enumerate(paths))
    name_list = ", ".join(f"\"{n}\"" for n in names)
    glow_list = ", ".join("true" if g else "false" for g in glow)
    body = "\n".join(lines)
    return f"""package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de {model_id}. FICHIER GÉNÉRÉ par tools/models/generate_enemy_models.py (source Blockbench :
 * art/blockbench/{model_id}.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class {cls} {{

    public static final int TEXTURE_SIZE = {tex};
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {{{name_list}}};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {{{glow_list}}};

    private {cls}() {{}}

    public static LayerDefinition createBodyLayer() {{
        MeshDefinition mesh = new MeshDefinition();
{body}
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }}

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {{
        ModelPart[] parts = new ModelPart[NAMES.length];
{lookups}
        return parts;
    }}
}}
"""


# ---------------------------------------------------------------- Blockbench (Modded Entity)

def bbmodel(model_id, cls, root, png_bytes, tex, box):
    def uid(*parts):
        return str(uuid.uuid5(UUID_NS, "/".join((model_id,) + parts)))

    elements = []

    def group(bone):
        children = []
        for b in bone.boxes:
            u, v = b.uv
            element = {
                "name": b.name, "box_uv": True, "rescale": False, "locked": False, "render_order": "default",
                "allow_mirror_modeling": True, "from": b.frm, "to": b.to, "autouv": 0,
                "color": 4 if b.material == "glow" else 1, "inflate": b.inflate, "origin": bone.origin,
                "rotation": [0, 0, 0], "uv_offset": [u, v],
                "faces": {name: {"uv": [x, y, x + w, y + h], "texture": 0} for name, x, y, w, h in faces(b)},
                "type": "cube", "uuid": uid("cube", bone.name, b.name),
            }
            elements.append(element)
            children.append(element["uuid"])
        children += [group(c) for c in bone.children]
        return {"name": bone.name, "origin": bone.origin, "color": 4 if bone.glow else 0,
                "rotation": bone.rotation, "uuid": uid("bone", bone.name), "export": True, "mirror_uv": False,
                "isOpen": True, "locked": False, "visibility": True, "autouv": 0, "children": children}

    outliner = [group(root)]
    return {
        "meta": {"format_version": "4.10", "model_format": "modded_entity", "box_uv": True},
        "name": model_id, "model_identifier": model_id, "modded_entity_entity_class": cls.replace("Geometry", "Entity"),
        "modded_entity_version": "Official 1.17+", "modded_entity_flip_y": True, "visible_box": [box[0], box[1], 0],
        "variable_placeholders": "", "variable_placeholder_buttons": [], "unhandled_root_fields": {},
        "resolution": {"width": tex, "height": tex},
        "elements": elements, "outliner": outliner,
        "textures": [{
            "path": "", "name": f"{model_id}.png", "folder": "entity", "namespace": NAMESPACE, "id": "0",
            "width": tex, "height": tex, "uv_width": tex, "uv_height": tex, "particle": False,
            "render_mode": "default", "render_sides": "auto", "frame_time": 1, "frame_order_type": "loop",
            "frame_order": "", "frame_interpolate": False, "visible": True, "internal": True, "saved": True,
            "uuid": uid("texture"),
            "relative_path": f"../../neoforge/src/main/resources/assets/{NAMESPACE}/textures/entity/{model_id}.png",
            "source": "data:image/png;base64," + base64.b64encode(png_bytes).decode("ascii"),
        }],
        "animations": [],
    }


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
            assert not bone.glow or all(b.material == "glow" for b in bone.boxes), bone.name
        png_bytes = texture(root, tex, accent)
        (ASSETS / f"textures/entity/{model_id}.png").write_bytes(png_bytes)
        (JAVA_DIR / f"{cls}.java").write_text(java(model_id, cls, root, tex), encoding="utf-8", newline="\n")
        (ART / f"{model_id}.bbmodel").write_text(
            json.dumps(bbmodel(model_id, cls, root, png_bytes, tex, box), indent=2, ensure_ascii=False) + "\n",
            encoding="utf-8", newline="\n")
        boxes = sum(len(b.boxes) for b in root.walk())
        print(f"{model_id}: {len(names)} os, {boxes} cubes, texture {tex}x{tex}")


if __name__ == "__main__":
    main()
