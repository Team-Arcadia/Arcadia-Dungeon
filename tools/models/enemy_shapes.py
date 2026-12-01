"""Formes des ennemis du sanctuaire et de leur boss (arbres d'os et de cubes), lues par generate_enemy_models.py.

Coordonnées Blockbench : pixels, y vers le haut, pieds en (0, 0, 0), face vers -z, droite de la créature vers +x.
Os lus par l'animation (EnemyModel) : root, body, head, arm_r, arm_l, leg_r, leg_l, weapon, shield, halo, gear,
plate_r, plate_l, robe, core. Les autres os (engrenages, cristaux, lueurs) sont décoratifs et suivent leur parent.

Personnalités :
  soldat     garde d'airain disciplinée : grand bouclier à engrenage, plumet et tabard rouges, lame ardente ;
  tireur     franc-tireur maigre : capuche à pointe, lunettes à lentille vive, demi-cape, arbalète à chargeur et manivelle ;
  arcaniste  mage en lévitation : col haut, capuche pointue, auréole d'engrenage runique, éclats de cristal en orbite ;
  colosse    chaudière ambulante : poings énormes, foyer grillagé, manomètres, cheminées, grande roue dentée au dos ;
  régent     souverain mécanique : couronne, cape pourpre, épaulières étagées, portes de poitrine sur un cœur cerclé.
"""
from model_parts import Bone, Box, crystal, gear, glow_bone, mirror, mirror_bone, rivets


def soldier():
    leg_r = [Box("thigh_r", [0.5, 6, -2], [4.5, 12, 2], "steel_dark", "scales"),
             Box("greave_r", [0.5, 1, -2.5], [4.5, 6, 2.5], "copper", "rivets"),
             Box("knee_r", [1, 5, -3.5], [4, 8, -2.5], "brass", "rivets"),
             Box("sabaton_r", [0.5, 0, -3.5], [4.5, 1, 2.5], "copper_dark"),
             Box("toe_r", [1, 0, -4.5], [4, 1, -3.5], "brass")]
    arm_r = [Box("pauldron_r", [4.5, 19, -3], [9.5, 23, 3], "copper_light", "plates"),
             Box("pauldron_top_r", [5, 23, -2.5], [9, 24, 2.5], "brass", "rivets"),
             Box("pauldron_rim_r", [9.5, 18, -3], [10.5, 22, 3], "brass"),
             Box("arm_r", [5, 12, -1.5], [8, 19, 1.5], "steel_dark", "scales"),
             Box("elbow_r", [5, 14, 1.5], [8, 16, 2.5], "brass"),
             Box("vambrace_r", [4.5, 13, -2], [8.5, 15, 2], "copper", "bands"),
             Box("gauntlet_r", [4.5, 10, -2], [8.5, 13, 2], "copper", "knuckles")]
    blade_glow = glow_bone("blade_glow", (6.5, 11, -3), [("edge", [6, 13, -16], [7, 14, -4]),
                                                          ("guard_gem", [5.5, 11, -4.5], [7.5, 12, -3.5])])
    weapon = Bone("weapon", (6.5, 11, 0), boxes=[
        Box("pommel", [6, 10, 1], [7, 12, 3], "brass"),
        Box("grip", [6, 10, -2], [7, 12, 1], "leather"),
        Box("guard", [5.5, 8, -4], [7.5, 15, -3], "brass", "filigree"),
        Box("blade", [6, 10, -17], [7, 13, -4], "steel", "edge"),
        Box("tip", [6, 10.5, -18], [7, 12.5, -17], "steel"),
    ], children=[blade_glow])
    shield = Bone("shield", (-9, 15, 0), boxes=[
        Box("shield_plate", [-11, 8, -5], [-10, 21, 5], "copper_dark", "plates"),
        Box("shield_rim_t", [-11.5, 21, -5.5], [-9.5, 22, 5.5], "brass", "rivets"),
        Box("shield_rim_b", [-11.5, 7, -5.5], [-9.5, 8, 5.5], "brass", "rivets"),
        Box("shield_rim_n", [-11.5, 8, -5.5], [-10.5, 21, -4.5], "brass"),
        Box("shield_rim_s", [-11.5, 8, 4.5], [-10.5, 21, 5.5], "brass"),
        Box("shield_grip", [-10, 13, -1], [-9, 16, 1], "leather"),
    ], children=[gear("shield_cog", (-12, 14.5, 0), 3, 1, "zy", "brass", "copper", hub_glow="glow")])
    arm_l = Bone("arm_l", (-6.5, 21, 0), boxes=mirror(arm_r), children=[shield])
    eyes = glow_bone("eyes", (0, 25, -3), [("eyes", [-2, 25, -4], [2, 26, -3])])
    head = Bone("head", (0, 22, 0), boxes=[
        Box("helm", [-3, 22, -3], [3, 29, 3], "brass", "helm"),
        Box("helm_ring", [-3.5, 28, -3.5], [3.5, 29, 3.5], "copper", "rivets"),
        Box("cheek_r", [2.5, 22, -3.5], [3.5, 26, -1.5], "copper_light"),
        Box("cheek_l", [-3.5, 22, -3.5], [-2.5, 26, -1.5], "copper_light"),
        Box("visor", [-2.5, 24, -3.5], [2.5, 27, -2.5], "ink", "grille"),
        Box("crest", [-0.5, 29, -3], [0.5, 30, 3], "copper_light"),
        Box("plume", [-0.5, 30, -2], [0.5, 32, 4], "cloth_red", "robe"),
        Box("plume_tail", [-0.5, 27, 3], [0.5, 31, 5], "cloth_red"),
    ], children=[eyes])
    core = glow_bone("core", (0, 18, -3.5), [("core", [-1.5, 16.5, -4], [1.5, 19.5, -3], "glow", "facets")])
    body = Bone("body", (0, 12, 0), boxes=[
        Box("belt", [-4.5, 11, -2.5], [4.5, 13, 2.5], "leather", "rivets"),
        Box("buckle", [-1, 11, -3.5], [1, 13, -2.5], "brass"),
        Box("tabard", [-2, 4, -3.5], [2, 11, -2.5], "cloth_red", "robe"),
        Box("tasset_back", [-4, 7, 2], [4, 11, 3], "copper", "plates"),
        Box("torso", [-4.5, 13, -3], [4.5, 22, 3], "copper", "plates"),
        Box("chest", [-3.5, 15, -3.5], [3.5, 21, -2.5], "brass", "rivets"),
        Box("chest_ridge", [-0.5, 20, -4.5], [0.5, 21, -3.5], "copper_light"),
        Box("gorget", [-3.5, 21, -3.5], [3.5, 23, 3.5], "steel", "bands"),
        Box("boiler", [-3, 14, 3], [3, 21, 6], "steel_dark", "vents"),
        Box("boiler_cap", [-3.5, 21, 2.5], [3.5, 22, 6.5], "brass", "rivets"),
        Box("pipe_r", [2, 19, 4], [3, 26, 5], "copper_light", "bands"),
        Box("pipe_l", [-3, 19, 4], [-2, 24, 5], "copper_light", "bands"),
    ], children=[head, core, gear("back_cog", (0, 17.5, 6), 3, 1, "xy", "brass", "copper_dark", hub="steel"),
                 Bone("arm_r", (6.5, 21, 0), boxes=arm_r, children=[weapon]), arm_l])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (2.5, 12, 0), boxes=leg_r), Bone("leg_l", (-2.5, 12, 0), boxes=mirror(leg_r)), body])


def marksman():
    leg_r = [Box("thigh_r", [0.5, 6, -1.5], [3.5, 12, 1.5], "leather", "stitch"),
             Box("knee_r", [1, 6, -2.5], [3, 8, -1.5], "copper", "rivets"),
             Box("boot_r", [0.5, 0, -2], [3.5, 5, 2], "leather", "straps"),
             Box("cuff_r", [0, 5, -2.5], [4, 6, 2.5], "copper_dark"),
             Box("toe_r", [0.5, 0, -3], [3.5, 1, -2], "copper_dark")]
    arm_r = [Box("arm_r", [3.5, 10, -1.5], [6.5, 20, 1.5], "ink_light", "robe"),
             Box("shoulder_r", [3.5, 18, -2], [6.5, 21, 2], "copper", "plates"),
             Box("bracer_r", [3.5, 10, -2], [6.5, 14, 2], "leather", "straps")]
    bolt_glow = glow_bone("bolt_glow", (5, 11, -5), [("loaded_bolt", [4.5, 11, -12], [5.5, 12, -3]),
                                                      ("scope_lens", [4.5, 12, -4.5], [5.5, 13, -3.5])])
    weapon = Bone("weapon", (5, 10, 0), boxes=[
        Box("stock", [4.5, 9, -11], [5.5, 11, 1], "wood", "edge"),
        Box("butt", [4, 8, 0], [6, 11, 3], "wood"),
        Box("magazine", [4, 11, -8], [6, 14, -5], "brass", "rivets"),
        Box("scope", [4.5, 12, -4], [5.5, 13, 0], "steel_dark"),
        Box("prod", [-1, 10, -11], [11, 11, -10], "steel_dark", "bands"),
        Box("prod_tip_r", [10, 10, -10], [11, 11, -8], "brass"),
        Box("prod_tip_l", [-1, 10, -10], [0, 11, -8], "brass"),
        Box("string", [0, 10, -8], [10, 11, -7], "steel", None, -0.35),
    ], children=[bolt_glow, gear("crank", (6, 8.5, -4), 2, 1, "zy", "brass", "copper_dark")])
    lens = glow_bone("eyes", (1, 25, -4), [("lens", [0, 24, -5], [2, 26, -4])])
    head = Bone("head", (0, 21, 0), boxes=[
        Box("hood", [-3, 21, -3], [3, 28, 3], "ink", "hood"),
        Box("hood_point", [-2, 26, 2], [2, 28, 5], "ink"),
        Box("hood_tip", [-1, 25, 5], [1, 27, 7], "ink_light"),
        Box("scarf", [-3, 21, -3.5], [3, 23, -2.5], "cloth_wine", "robe"),
        Box("mask", [-2, 22, -4], [2, 24, -3], "leather", "stitch"),
        Box("strap", [-3.5, 24.5, -3.5], [3.5, 25.5, 3.5], "leather"),
        Box("goggle_l", [-2, 24, -4.5], [0, 26, -3.5], "glass"),
        Box("barrel", [0, 24, -4.5], [2, 26, -3.5], "brass"),
        Box("brim", [-3.5, 26, -4], [3.5, 27, -2], "ink_light"),
    ], children=[lens])
    quiver_glow = glow_bone("quiver_glow", (1.5, 22, 3), [("fletch", [0.5, 22, 2.5], [2.5, 24, 3.5]),
                                                          ("fletch_b", [1, 23, 3.5], [2, 25, 4.5])])
    bandolier = Bone("bandolier", (0, 16.5, -2.5), (0, 0, -35), boxes=[
        Box("band", [-5, 16, -3], [5, 17, -2], "leather", "stitch")], children=[
        glow_bone("band_bolts", (0, 16.5, -3), [(f"bolt_{i}", [x, 16, -4], [x + 1, 17, -3])
                                                for i, x in enumerate((-3.5, -1, 1.5))])])
    body = Bone("body", (0, 12, 0), boxes=[
        Box("torso", [-3.5, 12, -2], [3.5, 21, 2], "ink_light", "straps"),
        Box("coat", [-3.5, 4, 1], [3.5, 12, 3], "ink", "robe"),
        Box("coat_r", [2.5, 6, -2], [3.5, 12, 1], "ink", "robe"),
        Box("coat_l", [-3.5, 6, -2], [-2.5, 12, 1], "ink", "robe"),
        Box("belt", [-3.5, 11, -2.5], [3.5, 12, 2.5], "leather", "rivets"),
        Box("pouch", [1, 9, -3], [3, 11, -2], "leather"),
        Box("quiver", [0, 13, 2], [3, 22, 4], "leather", "rivets"),
        Box("quiver_cap", [-0.5, 21, 1.5], [3.5, 22, 4.5], "brass"),
        Box("cape", [-4, 9, 2.5], [0, 21, 3.5], "cloth_wine", "robe"),
    ], children=[head, quiver_glow, bandolier, Bone("arm_r", (5, 20, 0), boxes=arm_r, children=[weapon]),
                 Bone("arm_l", (-5, 20, 0), boxes=mirror(arm_r))])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (2, 12, 0), boxes=leg_r), Bone("leg_l", (-2, 12, 0), boxes=mirror(leg_r)), body])


def arcanist():
    sleeve_r = [Box("sleeve_r", [3.5, 10, -2], [6.5, 21, 2], "cloth_violet", "robe"),
                Box("spaulder_r", [3.5, 19, -2.5], [6.5, 22, 2.5], "brass", "filigree"),
                Box("cuff_r", [3, 9, -2.5], [7, 12, 2.5], "copper", "trim"),
                Box("hand_r", [4, 7, -1], [6, 9, 1], "steel_dark")]
    staff = Bone("weapon", (5, 9, 0), boxes=[
        Box("shaft", [4.5, -2, -0.5], [5.5, 24, 0.5], "wood", "edge"),
        Box("ferrule", [4, -3, -1], [6, -1, 1], "brass"),
        Box("band_a", [4, 4, -1], [6, 5, 1], "brass"),
        Box("band_b", [4, 13, -1], [6, 14, 1], "brass"),
        Box("collar", [3.5, 23, -1.5], [6.5, 25, 1.5], "brass", "rivets"),
        Box("prong_e", [6, 24, -0.5], [7, 30, 0.5], "brass"),
        Box("prong_w", [3, 24, -0.5], [4, 30, 0.5], "brass"),
        Box("prong_n", [4.5, 24, -2], [5.5, 30, -1], "copper_light"),
        Box("prong_s", [4.5, 24, 1], [5.5, 30, 2], "copper_light"),
    ], children=[crystal("crystal", (5, 25, 0), 6, 2)])
    halo_glow = glow_bone("halo_glow", (0, 26, 4.5), [
        ("halo_top", [-2, 29.5, 4], [2, 30.5, 5]), ("halo_bottom", [-2, 21.5, 4], [2, 22.5, 5]),
        ("halo_e", [3.5, 24, 4], [4.5, 28, 5]), ("halo_w", [-4.5, 24, 4], [-3.5, 28, 5])])
    halo = Bone("halo", (0, 26, 4.5), boxes=[
        Box("ring_top", [-3, 30, 4.5], [3, 31, 5.5], "brass"), Box("ring_bottom", [-3, 21, 4.5], [3, 22, 5.5], "brass"),
        Box("ring_e", [4, 23, 4.5], [5, 29, 5.5], "brass"), Box("ring_w", [-5, 23, 4.5], [-4, 29, 5.5], "brass"),
    ], children=[halo_glow, Bone("halo_diag", (0, 26, 5), (0, 0, 45), boxes=[
        Box("oct_top", [-2, 30.5, 4.5], [2, 31.5, 5.5], "copper_light"),
        Box("oct_bottom", [-2, 20.5, 4.5], [2, 21.5, 5.5], "copper_light"),
        Box("oct_e", [4.5, 24, 4.5], [5.5, 28, 5.5], "copper_light"),
        Box("oct_w", [-5.5, 24, 4.5], [-4.5, 28, 5.5], "copper_light")])])
    eyes = glow_bone("eyes", (0, 24.5, -4), [("eyes", [-2, 24, -4.5], [2, 25, -3.5])])
    head = Bone("head", (0, 21, 0), boxes=[
        Box("hood", [-3, 21, -3], [3, 28, 3], "cloth_violet", "hood"),
        Box("peak", [-2, 28, -1], [2, 30, 3], "cloth_violet"),
        Box("peak_tip", [-1, 30, 1], [1, 32, 3], "ink_light"),
        Box("hood_rim", [-3.5, 27, -3.5], [3.5, 28, -2.5], "brass", "filigree"),
        Box("void", [-2, 22, -4], [2, 26, -3], "ink", "void"),
    ], children=[eyes, halo])
    core = glow_bone("core", (0, 17, -2.5), [("rune_core", [-1.5, 15.5, -3], [1.5, 18.5, -2], "glow", "rune")])
    body = Bone("body", (0, 12, 0), boxes=[
        Box("torso", [-3.5, 12, -2], [3.5, 21, 2], "cloth_violet", "robe"),
        Box("sash", [-3.5, 12, -2.5], [3.5, 14, 2.5], "copper", "trim"),
        Box("mantle", [-4.5, 19, -3], [4.5, 22, 3], "copper_dark", "rivets"),
        Box("collar_back", [-4, 21, 2], [4, 26, 3], "brass", "filigree"),
        Box("collar_r", [3.5, 21, -2], [4.5, 25, 2], "brass"),
        Box("collar_l", [-4.5, 21, -2], [-3.5, 25, 2], "brass"),
        Box("tome", [-5.5, 9, -1.5], [-3.5, 12, 1.5], "ink", "rivets"),
        Box("reliquary", [-1.5, 14, 2], [1.5, 18, 4], "brass", "gauge"),
    ], children=[head, core, crystal("shard_r", (7.5, 22, 3), 4, 1, "glow", 30),
                 crystal("shard_l", (-7.5, 24, 2), 3, 1, "glow", 60),
                 Bone("arm_r", (5, 20, 0), boxes=sleeve_r, children=[staff]),
                 Bone("arm_l", (-5, 20, 0), boxes=mirror(sleeve_r))])
    robe = Bone("robe", (0, 12, 0), boxes=[
        Box("skirt", [-4, 2, -3], [4, 12, 3], "cloth_violet", "robe"),
        Box("panel", [-1.5, 1, -3.5], [1.5, 11, -2.5], "ink_light", "runes"),
        Box("hem", [-4.5, 0, -3.5], [4.5, 2, 3.5], "copper_dark", "trim"),
        Box("tail", [-3, -2, 2], [3, 2, 3], "cloth_violet", "robe"),
    ])
    return Bone("root", (0, 0, 0), children=[robe, body])


def colossus():
    leg_r = [Box("thigh_r", [2, 7, -3], [8, 14, 3], "iron", "plates"),
             Box("knee_r", [2.5, 7, -4], [7.5, 10, -3], "brass", "rivets"),
             Box("boot_r", [1.5, 0, -4], [8.5, 7, 4], "copper", "rivets"),
             Box("toe_r", [1.5, 0, -6], [8.5, 2, -4], "brass", "knuckles")]
    arm_r = [Box("shoulder_r", [9, 28, -5], [16, 34, 5], "copper_light", "plates"),
             Box("shoulder_cap_r", [10, 34, -4], [15, 35, 4], "brass", "rivets"),
             Box("upper_r", [10.5, 18, -3], [14.5, 28, 3], "steel_dark", "vents"),
             Box("pipe_r", [14.5, 19, -1], [15.5, 28, 0], "copper_light", "bands"),
             Box("fist_r", [9, 8, -5], [17, 18, 5], "copper", "knuckles"),
             Box("knuckle_r", [9.5, 8, -6], [16.5, 11, -5], "brass", "rivets"),
             Box("piston_r", [11, 17, -4], [14, 22, -3], "brass", "bands")]
    arm_r_bone = Bone("arm_r", (12.5, 30, 0), boxes=arm_r,
                      children=[gear("cog_r", (17, 13, 0), 3, 1, "zy", "brass", "copper_dark", hub="steel")])
    furnace = glow_bone("furnace", (0, 23.5, -7), [("furnace", [-4, 21, -7.5], [4, 26, -6.5]),
                                                   ("chimney_ember", [-7.5, 39, 2.5], [-5.5, 40, 4.5], "glow_red")])
    eyes = glow_bone("eyes", (0, 34.5, -6), [("eyes", [-3, 34, -6.5], [3, 35, -5.5])])
    head = Bone("head", (0, 33, -2), boxes=[
        Box("head", [-4, 32, -6], [4, 38, 0], "brass", "helm"),
        Box("brow", [-4.5, 36, -6.5], [4.5, 37, -5.5], "copper_dark", "rivets"),
        Box("jaw", [-3, 32, -6.5], [3, 34, -5.5], "ink", "grille"),
        Box("rod_r", [3.5, 37, -4], [4.5, 41, -3], "steel"),
        Box("rod_l", [-4.5, 37, -4], [-3.5, 40, -3], "steel"),
    ], children=[eyes])
    body = Bone("body", (0, 14, 0), boxes=[
        Box("pelvis", [-8, 13, -5], [8, 17, 5], "copper_dark", "rivets"),
        Box("boiler", [-10, 17, -6], [10, 33, 6], "copper", "plates"),
        Box("band_top", [-10.5, 30, -6.5], [10.5, 31, 6.5], "brass", "rivets"),
        Box("band_low", [-10.5, 18, -6.5], [10.5, 19, 6.5], "brass", "rivets"),
        Box("grille", [-5, 20, -7], [5, 27, -6], "ink", "grille"),
        Box("frame_t", [-6, 27, -7.5], [6, 28, -6.5], "brass", "rivets"),
        Box("frame_b", [-6, 19, -7.5], [6, 20, -6.5], "brass"),
        Box("gauge_r", [6, 27, -7], [9, 30, -6], "brass", "gauge"),
        Box("gauge_l", [-9, 22, -7], [-7, 24, -6], "brass", "gauge"),
        Box("chimney_l", [-8, 30, 2], [-5, 40, 5], "steel_dark", "vents"),
        Box("chimney_r", [5, 30, 2], [8, 38, 5], "steel_dark", "vents"),
        Box("cap_l", [-8.5, 40, 1.5], [-4.5, 41, 5.5], "brass"),
        Box("cap_r", [4.5, 38, 1.5], [8.5, 39, 5.5], "brass"),
        Box("valve", [-1, 31, -7], [1, 33, -6], "copper_light"),
    ], children=[head, furnace, gear("back_cog", (0, 24, 6), 6, 1, "xy", "brass", "copper_dark", hub="steel",
                                     hub_glow="glow"),
                 arm_r_bone, mirror_bone(arm_r_bone)])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (5, 14, 0), boxes=leg_r), Bone("leg_l", (-5, 14, 0), boxes=mirror(leg_r)), body])


def regent():
    leg_r = [Box("thigh_r", [1.5, 10, -3.5], [8.5, 20, 3.5], "steel_dark", "scales"),
             Box("greave_r", [1, 1, -4.5], [9, 10, 4.5], "copper", "rivets"),
             Box("knee_r", [1.5, 8, -5.5], [8.5, 12, -4.5], "brass", "filigree"),
             Box("knee_spike_r", [4, 9, -7.5], [6, 11, -5.5], "gold"),
             Box("sabaton_r", [1, 0, -6.5], [9, 1, 4.5], "copper_dark", "rivets")]
    arm_r = [Box("pauldron_r", [7, 32, -6], [18, 40, 6], "copper_light", "plates"),
             Box("pauldron_low_r", [8, 29, -5], [17, 32, 5], "brass", "rivets"),
             Box("pauldron_spike_r", [12, 40, -1.5], [15, 43, 1.5], "gold"),
             Box("pauldron_spike_f_r", [10, 40, -5], [12, 42, -3], "brass"),
             Box("pauldron_spike_b_r", [10, 40, 3], [12, 42, 5], "brass"),
             Box("arm_r", [9, 22, -3.5], [16, 32, 3.5], "steel_dark", "vents"),
             Box("gauntlet_r", [8.5, 15, -4.5], [16.5, 23, 4.5], "copper", "knuckles"),
             Box("cuff_r", [8, 21, -5], [17, 23, 5], "gold", "filigree")]
    mace_glow = glow_bone("mace_glow", (12.5, 1, -3.5), [("mace_rune", [10.5, -1, -4], [14.5, 3, -3], "glow", "rune"),
                                                         ("mace_rune_b", [10.5, -1, 3], [14.5, 3, 4], "glow", "rune")])
    mace = Bone("weapon", (12.5, 17, 0), boxes=[
        Box("haft", [11.5, 4, -1], [13.5, 17, 1], "copper_dark", "bands"),
        Box("mace_head", [9, -3, -3.5], [16, 5, 3.5], "brass", "rivets"),
        Box("mace_flange_e", [16, -2, -1], [18, 4, 1], "copper_light"),
        Box("mace_flange_w", [7, -2, -1], [9, 4, 1], "copper_light"),
        Box("mace_flange_n", [11.5, -2, -5.5], [13.5, 4, -3.5], "copper_light"),
        Box("mace_flange_s", [11.5, -2, 3.5], [13.5, 4, 5.5], "copper_light"),
        Box("mace_spike", [11.5, -6, -1], [13.5, -3, 1], "steel"),
        Box("mace_collar", [10.5, 5, -1.5], [14.5, 7, 1.5], "gold", "rivets"),
    ], children=[mace_glow])
    orb = glow_bone("orb", (-12.5, 12, 0), [("orb", [-14.5, 10, -2], [-10.5, 14, 2], "glow", "facets")])
    arm_l = Bone("arm_l", (-12.5, 36, 0), boxes=mirror(arm_r) + [
        Box("orb_cage_l", [-15, 13, -2.5], [-10, 15, 2.5], "brass", "teeth"),
        Box("orb_ring_l", [-15, 9, -0.5], [-10, 10, 0.5], "gold")], children=[orb])
    crown_glow = glow_bone("crown_glow", (0, 53, -5.5), [
        ("crown_gem", [-1, 52, -6], [1, 54, -5], "glow", "facets"),
        ("crown_gem_r", [3.5, 51, -6], [4.5, 52, -5]), ("crown_gem_l", [-4.5, 51, -6], [-3.5, 52, -5])])
    eyes = glow_bone("eyes", (0, 45.5, -5), [("eyes", [-3.5, 45, -5.5], [3.5, 46, -4.5])])
    head = Bone("head", (0, 39, 0), boxes=[
        Box("neck", [-2.5, 39, -2.5], [2.5, 41, 2.5], "steel_dark"),
        Box("mask", [-5, 41, -5], [5, 50, 4], "brass", "mask"),
        Box("jaw", [-4, 41, -5.5], [4, 43, -4.5], "copper_dark", "grille"),
        Box("brow", [-5.5, 46.5, -5.5], [5.5, 47.5, -4.5], "gold"),
        Box("crown", [-5.5, 50, -5.5], [5.5, 52, 4.5], "gold", "filigree"),
        Box("spike_ne", [4, 52, -5], [5, 56, -4], "gold"), Box("spike_nw", [-5, 52, -5], [-4, 56, -4], "gold"),
        Box("spike_se", [4, 52, 3], [5, 55, 4], "brass"), Box("spike_sw", [-5, 52, 3], [-4, 55, 4], "brass"),
        Box("spike_n", [-0.5, 52, -5], [0.5, 57, -4], "gold"),
        Box("spike_e", [4, 52, -1], [5, 54, 0], "brass"), Box("spike_w", [-5, 52, -1], [-4, 54, 0], "brass"),
    ], children=[eyes, crown_glow])
    core = glow_bone("core", (0, 31, -6.5), [("core", [-3, 28, -7], [3, 34, -6], "glow", "facets")])
    plate_r = Bone("plate_r", (9, 31, -7), boxes=[
        Box("plate_r", [0, 25, -7.5], [9, 37, -6.5], "brass", "plates"),
        Box("plate_trim_r", [0, 25, -8.5], [1, 37, -7.5], "gold"),
        Box("plate_boss_r", [3, 29, -8.5], [6, 33, -7.5], "copper_light", "rivets")])
    plate_l = Bone("plate_l", (-9, 31, -7), boxes=[
        Box("plate_l", [-9, 25, -7.5], [0, 37, -6.5], "brass", "plates"),
        Box("plate_trim_l", [-1, 25, -8.5], [0, 37, -7.5], "gold"),
        Box("plate_boss_l", [-6, 29, -8.5], [-3, 33, -7.5], "copper_light", "rivets")])
    chest_ring = gear("chest_ring", (0, 31, -7), 5, 1, "xy", "gold", None)
    gear_bone = gear("gear", (0, 32, 7.5), 11, 1, "xy", "brass", "copper_dark", hub="gold", hub_glow="glow")
    body = Bone("body", (0, 20, 0), boxes=[
        Box("waist", [-7, 19, -4.5], [7, 23, 4.5], "copper_dark", "rivets"),
        Box("belt", [-7.5, 21, -5], [7.5, 23, 5], "gold", "filigree"),
        Box("tasset", [-7, 12, -5.5], [7, 20, -4.5], "copper", "plates"),
        Box("tasset_r", [6.5, 12, -4], [7.5, 20, 4], "copper", "plates"),
        Box("tasset_l", [-7.5, 12, -4], [-6.5, 20, 4], "copper", "plates"),
        Box("cape", [-9, 4, 6], [9, 38, 7], "cloth_red", "robe"),
        Box("cape_trim", [-9.5, 3, 6], [9.5, 5, 7], "gold", "filigree"),
        Box("torso", [-10, 23, -6.5], [10, 39, 6.5], "copper", "plates"),
        Box("gorget", [-6, 37, -5], [6, 40, 4], "copper_dark", "rivets"),
        Box("collar", [-7, 38, 1], [7, 42, 5], "gold", "filigree"),
    ], children=[head, core, chest_ring, plate_r, plate_l, gear_bone,
                 Bone("arm_r", (12.5, 36, 0), boxes=arm_r, children=[mace]), arm_l])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (5, 20, 0), boxes=leg_r), Bone("leg_l", (-5, 20, 0), boxes=mirror(leg_r)), body])
