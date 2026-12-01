"""Formes des personnages du lieu central, lues par generate_npc_models.py (coordonnées Blockbench, face vers -z).

Os lus par l'animation (NpcModel) : root, body, head, arm_r, arm_l, leg_r, leg_l, robe, weapon, orrery, orrery_core,
book, sigils, sigil_guardian, sigil_mage, sigil_engineer, sigil_hunter, pack, lantern, scale.

Personnalités :
  maître des donjons  vieux sage cartographe : longue barbe, sourcils broussailleux, capuche à liseré, étole brodée
                      d'étoiles, trousseau de clés, étui à cartes, bâton à orrery (anneaux et planètes), grimoire ;
  maître des classes  instructeur martial : chignon, bandeau, épaulières étagées, tabard aux quatre couleurs,
                      fourreau, cape sarcelle, sceaux de classe en cristaux sertis qui tournent autour de lui ;
  marchand            colporteur jovial : ventre rond, moustache, chapeau à lunettes et plume, hotte chargée
                      (caisse rivetée, fioles lumineuses, casserole, rouleau), lanterne, balance, bourse.
"""
from model_parts import Bone, Box, gear, glow_bone, mirror


def dungeon_master():
    sleeve_r = [Box("sleeve_r", [3.5, 11, -2], [6.5, 21, 2], "cloth_blue", "robe"),
                Box("spaulder_r", [3.5, 19, -2.5], [6.5, 22, 2.5], "copper", "filigree"),
                Box("cuff_r", [3, 10, -2.5], [7, 13, 2.5], "brass", "trim"),
                Box("hand_r", [4, 8, -1], [6, 10, 1], "skin")]
    planets = glow_bone("orrery_core", (5, 29.5, 0), [
        ("orrery_core", [4, 28.5, -1], [6, 30.5, 1], "glow", "facets"),
        ("planet_a", [8.5, 29, -0.5], [9.5, 30, 0.5], "glow_blue"),
        ("planet_b", [0.5, 31, -0.5], [1.5, 32, 0.5], "glow_green"),
        ("planet_c", [4.5, 29, -3.5], [5.5, 30, -2.5], "glow_coral")])
    orrery = Bone("orrery", (5, 29.5, 0), boxes=[
        Box("ring_top", [2, 32, -0.5], [8, 33, 0.5], "brass", "edge"),
        Box("ring_bottom", [2, 26, -0.5], [8, 27, 0.5], "brass"),
        Box("ring_e", [8, 27, -0.5], [9, 32, 0.5], "brass"),
        Box("ring_w", [1, 27, -0.5], [2, 32, 0.5], "brass"),
        Box("ring_n", [4.5, 27, -3], [5.5, 32, -2], "copper_light"),
        Box("ring_s", [4.5, 27, 2], [5.5, 32, 3], "copper_light"),
        Box("ring_tilt_e", [2.5, 29, -2.5], [7.5, 30, -1.5], "gold"),
        Box("ring_tilt_w", [2.5, 29, 1.5], [7.5, 30, 2.5], "gold"),
    ], children=[planets])
    staff = Bone("weapon", (5, 10, 0), boxes=[
        Box("shaft", [4.5, -2, -0.5], [5.5, 26, 0.5], "wood", "edge"),
        Box("ferrule", [4, -2, -1], [6, 0, 1], "brass"),
        Box("grip_wrap", [4, 8, -1], [6, 12, 1], "leather", "straps"),
        Box("collar", [3.5, 24, -1.5], [6.5, 26, 1.5], "brass", "rivets"),
    ], children=[orrery])
    book = Bone("book", (-5, 12, -2), boxes=[
        Box("book_cover", [-7.5, 9, -4], [-2.5, 15, -3], "cloth_red", "stitch"),
        Box("book_pages", [-7, 9.5, -3], [-3, 14.5, -2], "parchment"),
        Box("book_clasp", [-5.5, 11, -4.5], [-4.5, 13, -3.5], "gold"),
        Box("book_corner", [-8, 14, -4.5], [-6, 15, -3.5], "brass"),
    ])
    monocle = glow_bone("monocle", (1.5, 25.5, -3.5), [("monocle", [1, 25, -4], [2, 26, -3])])
    head = Bone("head", (0, 22, 0), boxes=[
        Box("face", [-3, 22, -3], [3, 29, 3], "skin", "face"),
        Box("brows", [-3, 26, -3.5], [3, 27, -2.5], "beard", "beard"),
        Box("nose", [-0.5, 24, -4], [0.5, 26, -3], "skin"),
        Box("moustache", [-2.5, 23, -3.6], [2.5, 24, -2.6], "beard", "beard"),
        Box("beard", [-2.5, 16, -3.5], [2.5, 23, -2.5], "beard", "beard"),
        Box("beard_tip", [-1.5, 13, -3.4], [1.5, 16, -2.4], "beard", "beard"),
        Box("hair_back", [-3, 23, 2.5], [3, 29, 3.5], "beard", "beard"),
        Box("circlet", [-3.5, 28, -3.5], [3.5, 29, 3.5], "brass", "trim"),
        Box("hood", [-3.5, 22, 1], [3.5, 30, 4], "cloth_blue", "hood"),
        Box("hood_top", [-3, 29, -3.5], [3, 31, 3.5], "cloth_blue", "hood"),
        Box("hood_rim", [-3.5, 30, -4], [3.5, 31, -3], "gold", "filigree"),
        Box("monocle_chain", [2.5, 21, -3.2], [3.5, 25, -2.2], "gold", None, -0.3),
    ], children=[monocle])
    amulet = glow_bone("core", (0, 17.5, -3), [("amulet", [-1, 18, -4.5], [1, 20, -3.5], "glow", "facets")])
    keys = Bone("keys", (3.5, 11, -2.5), (0, 0, 15), boxes=[
        Box("key_ring", [2.5, 10, -3.5], [4.5, 12, -2.5], "brass"),
        Box("key_a", [3, 7, -3.4], [4, 10, -2.4], "gold"),
        Box("key_b", [4, 8, -3.2], [5, 10, -2.2], "copper_light")])
    body = Bone("body", (0, 12, 0), boxes=[
        Box("torso", [-4, 12, -2.5], [4, 22, 2.5], "cloth_blue", "robe"),
        Box("sash", [-4, 12, -3], [4, 14, 3], "copper", "trim"),
        Box("mantle", [-5, 19, -3], [5, 23, 3], "copper_dark", "rivets"),
        Box("stole_r", [1, 9, -3.2], [3, 19, -2.2], "cloth_violet", "runes"),
        Box("stole_l", [-3, 9, -3.2], [-1, 19, -2.2], "cloth_violet", "runes"),
        Box("map_case", [-2, 12, 2.5], [2, 24, 5.5], "leather", "bands"),
        Box("map_cap", [-2.5, 24, 2], [2.5, 25, 6], "brass", "rivets"),
        Box("map_roll", [-1, 25, 3], [1, 28, 5], "parchment"),
    ], children=[head, amulet, keys, Bone("arm_r", (5, 21, 0), boxes=sleeve_r, children=[staff]),
                 Bone("arm_l", (-5, 21, 0), boxes=mirror(sleeve_r), children=[book])])
    robe = Bone("robe", (0, 12, 0), boxes=[
        Box("skirt", [-4.5, 2, -3.5], [4.5, 12, 3.5], "cloth_blue", "robe"),
        Box("panel", [-1.5, 1, -4], [1.5, 12, -3], "ink_light", "runes"),
        Box("hem", [-5, 0, -4], [5, 2, 4], "copper_dark", "trim"),
        Box("train", [-4, 0, 3.5], [4, 6, 5.5], "cloth_blue", "robe"),
    ])
    return Bone("root", (0, 0, 0), children=[robe, body])


def sigil(name, center, material):
    """Sceau de classe : cristal serti tourné de 45°, petites ailes de lumière."""
    x, y, z = center
    return glow_bone(name, center, [
        (name, [x - 1, y - 1.5, z - 1], [x + 1, y + 1.5, z + 1], material, "facets"),
        (name + "_wing", [x - 2, y - 0.5, z - 0.5], [x + 2, y + 0.5, z + 0.5], material),
        (name + "_tip", [x - 0.5, y + 1.5, z - 0.5], [x + 0.5, y + 2.5, z + 0.5], material)], (0, 45, 0))


def class_master():
    leg_r = [Box("thigh_r", [0.5, 6, -2], [3.5, 12, 2], "leather", "stitch"),
             Box("boot_r", [0.5, 0, -2.5], [3.5, 5, 2.5], "copper", "rivets"),
             Box("boot_cuff_r", [0, 5, -3], [4, 6, 3], "brass"),
             Box("toe_r", [0.5, 0, -3.5], [3.5, 1, -2.5], "copper_dark")]
    arm_r = [Box("pauldron_r", [4, 19, -3], [8, 23, 3], "brass", "plates"),
             Box("pauldron_top_r", [4.5, 23, -2.5], [7.5, 24, 2.5], "copper_light", "rivets"),
             Box("arm_r", [4.5, 11, -1.5], [7.5, 19, 1.5], "cloth_teal", "robe"),
             Box("bracer_r", [4, 12, -2], [8, 15, 2], "copper", "bands"),
             Box("glove_r", [4.5, 9, -2], [7.5, 12, 2], "leather", "knuckles")]
    sword = Bone("weapon", (6, 10, 0), boxes=[
        Box("pommel", [5.5, 10, -0.5], [6.5, 12, 0.5], "gold"),
        Box("hilt", [5.5, 8, -0.5], [6.5, 10, 0.5], "leather"),
        Box("crossguard", [4, 7, -1], [8, 8, 1], "brass", "edge"),
        Box("blade", [5.5, -3, -0.5], [6.5, 7, 0.5], "steel", "edge"),
    ], children=[glow_bone("sword_runes", (6, 0, -0.5), [("sword_rune", [5.5, -2, -1], [6.5, 5, 0], "glow_white")])])
    sigils = Bone("sigils", (0, 32, 0), children=[
        sigil("sigil_guardian", (0, 32, -8), "glow_gold"), sigil("sigil_mage", (8, 32, 0), "glow_blue"),
        sigil("sigil_engineer", (0, 32, 8), "glow_green"), sigil("sigil_hunter", (-8, 32, 0), "glow_coral")])
    head = Bone("head", (0, 22, 0), boxes=[
        Box("face", [-3, 22, -3], [3, 29, 3], "skin", "face"),
        Box("hair", [-3.5, 27, -3.5], [3.5, 30, 3.5], "hair", "hood"),
        Box("hair_back", [-3.5, 23, 2.5], [3.5, 28, 3.5], "hair"),
        Box("topknot", [-1, 30, 0], [1, 32, 2], "hair"),
        Box("topknot_ring", [-1.5, 30, -0.5], [1.5, 31, 2.5], "gold"),
        Box("brow", [-3.5, 26, -3.6], [3.5, 27, -2.6], "cloth_teal", "trim"),
        Box("band_tail", [-1, 22, 3.5], [1, 27, 4.5], "cloth_teal"),
    ])
    gems = glow_bone("class_gems", (0, 18, -3.5), [
        ("gem_guardian", [-2, 18.5, -4], [-1, 19.5, -3], "glow_gold"),
        ("gem_mage", [1, 18.5, -4], [2, 19.5, -3], "glow_blue"),
        ("gem_engineer", [-2, 16.5, -4], [-1, 17.5, -3], "glow_green"),
        ("gem_hunter", [1, 16.5, -4], [2, 17.5, -3], "glow_coral")])
    sheath = Bone("sheath", (-4.5, 11, 0), (0, 0, -20), boxes=[
        Box("sheath", [-5.5, 2, -1], [-4.5, 12, 1], "leather", "bands"),
        Box("sheath_tip", [-6, 1, -1.5], [-4, 2, 1.5], "brass")])
    body = Bone("body", (0, 12, 0), boxes=[
        Box("belt", [-4.5, 11, -2.5], [4.5, 13, 2.5], "leather", "rivets"),
        Box("buckle", [-1, 11, -3.5], [1, 13, -2.5], "gold"),
        Box("torso", [-4, 13, -2.5], [4, 22, 2.5], "steel_dark", "plates"),
        Box("breastplate", [-3.5, 15, -3], [3.5, 21, -2], "brass", "rivets"),
        Box("tabard", [-2, 5, -3], [2, 12, -2], "cloth_teal", "robe"),
        Box("cloak", [-5, 3, 2.5], [5, 22, 3.5], "cloth_teal", "robe"),
        Box("cloak_trim", [-5.5, 2, 2.5], [5.5, 3, 3.5], "gold", "filigree"),
        Box("collar", [-4.5, 21, -3], [4.5, 23, 3], "cloth_teal", "trim"),
    ], children=[head, sigils, gems, sheath, Bone("arm_r", (6, 21, 0), boxes=arm_r, children=[sword]),
                 Bone("arm_l", (-6, 21, 0), boxes=mirror(arm_r))])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (2.25, 12, 0), boxes=leg_r), Bone("leg_l", (-2.25, 12, 0), boxes=mirror(leg_r)), body])


def merchant():
    leg_r = [Box("thigh_r", [0.5, 5, -2], [4.5, 10, 2], "leather", "stitch"),
             Box("boot_r", [0.5, 0, -2.5], [4.5, 5, 2.5], "copper_dark", "rivets"),
             Box("boot_fold_r", [0, 4, -3], [5, 5, 3], "leather"),
             Box("toe_r", [1, 0, -3.5], [4, 1, -2.5], "copper_dark")]
    arm_r = [Box("sleeve_r", [5, 10, -2], [8, 19, 2], "cloth_wine", "robe"),
             Box("shoulder_r", [5, 17, -2.5], [8, 20, 2.5], "leather", "stitch"),
             Box("cuff_r", [5, 10, -2.5], [8, 12, 2.5], "brass", "trim"),
             Box("hand_r", [5.5, 8, -1], [7.5, 10, 1], "skin")]
    pouch = Bone("weapon", (6.5, 8, 0), boxes=[
        Box("pouch", [5, 3, -1.5], [8, 7, 1.5], "leather", "straps"),
        Box("pouch_tie", [5.5, 7, -1], [7.5, 8, 1], "gold"),
        Box("coin", [6, 2, -2], [7, 3, -1], "gold"),
    ])
    pans = glow_bone("scale_glow", (-6.5, 4, -1), [("scale_gem", [-7, 8, -1.5], [-6, 9, -0.5], "glow", "facets")])
    scale = Bone("scale", (-6.5, 9, -1), boxes=[
        Box("scale_beam", [-10, 8, -1.5], [-3, 9, -0.5], "brass", "edge"),
        Box("scale_post", [-7, 9, -1.5], [-6, 11, -0.5], "gold"),
        Box("scale_pan_r", [-5, 4, -2.5], [-2, 5, 0.5], "copper_light"),
        Box("scale_pan_l", [-11, 4, -2.5], [-8, 5, 0.5], "copper_light"),
        Box("scale_cord_r", [-3.5, 5, -1.5], [-2.5, 8, -0.5], "steel_dark"),
        Box("scale_cord_l", [-10.5, 5, -1.5], [-9.5, 8, -0.5], "steel_dark"),
        Box("scale_weight", [-10, 5, -1.5], [-9, 6, -0.5], "gold"),
    ], children=[pans])
    lantern_glow = glow_bone("lantern_glow", (6.5, 19, 7), [("lantern_light", [5.5, 18, 6], [7.5, 21, 8], "glow",
                                                              "facets")])
    lantern = Bone("lantern", (6.5, 22, 7), boxes=[
        Box("lantern_cap", [5, 21, 5.5], [8, 22, 8.5], "brass", "rivets"),
        Box("lantern_hook", [6, 22, 6.5], [7, 24, 7.5], "steel_dark"),
        Box("lantern_base", [5, 17, 5.5], [8, 18, 8.5], "brass"),
        Box("lantern_bar_a", [5, 18, 5.5], [6, 21, 6.5], "copper_dark"),
        Box("lantern_bar_b", [7, 18, 7.5], [8, 21, 8.5], "copper_dark"),
    ], children=[lantern_glow])
    potions = glow_bone("potions", (-5, 13, 6), [
        ("potion_green", [-6.5, 12, 4.5], [-5.5, 15, 5.5], "glow_green"),
        ("potion_blue", [-6.5, 12, 6.5], [-5.5, 14, 7.5], "glow_blue"),
        ("potion_coral", [-6.5, 15.5, 5.5], [-5.5, 17.5, 6.5], "glow_coral")])
    pack = Bone("pack", (0, 16, 5), boxes=[
        Box("crate", [-4.5, 11, 3.5], [4.5, 23, 8.5], "wood", "rivets"),
        Box("crate_band", [-5, 15, 3], [5, 17, 9], "copper_dark", "plates"),
        Box("crate_band_top", [-5, 21, 3], [5, 22, 9], "brass"),
        Box("bedroll", [-5.5, 23, 4], [5.5, 26, 8], "cloth_teal", "robe"),
        Box("bedroll_tie", [-2, 22.5, 3.5], [-1, 26.5, 8.5], "leather"),
        Box("scroll", [-6, 18, 5], [-5, 27, 6], "parchment"),
        Box("pan", [4.5, 11, 4.5], [5.5, 15, 7.5], "steel_dark"),
        Box("pan_handle", [4.5, 15, 5.5], [5.5, 18, 6.5], "wood"),
        Box("shelf", [-7, 11, 4], [-5, 12, 8], "brass"),
    ], children=[lantern, potions, gear("pack_cog", (0, 16, 8.5), 3, 1, "xy", "brass", "copper_dark", hub="gold")])
    head = Bone("head", (0, 20, 0), boxes=[
        Box("face", [-3, 20, -3], [3, 26, 3], "skin", "face"),
        Box("nose", [-1, 21.5, -4], [1, 23.5, -3], "skin"),
        Box("moustache", [-3, 21, -3.7], [3, 22, -2.7], "hair", "beard"),
        Box("beard", [-3, 18, -3.5], [3, 21, -2.5], "hair", "beard"),
        Box("hat_brim", [-6, 26, -6], [6, 27, 6], "leather", "brim"),
        Box("hat_crown", [-3.5, 27, -3.5], [3.5, 30, 3.5], "leather", "stitch"),
        Box("hat_band", [-3.5, 27, -3.5], [3.5, 28, 3.5], "brass", "trim", 0.15),
        Box("goggle_r", [0.5, 28, -4.5], [2.5, 30, -3.5], "glass"),
        Box("goggle_l", [-2.5, 28, -4.5], [-0.5, 30, -3.5], "glass"),
        Box("feather", [3.5, 27, -1], [4.5, 33, 0], "cloth_red", "robe"),
    ])
    body = Bone("body", (0, 10, 0), boxes=[
        Box("belly", [-5, 10, -3.5], [5, 20, 3.5], "cloth_wine", "robe"),
        Box("vest_r", [1.5, 13, -4], [5.5, 20, -3], "leather", "stitch"),
        Box("vest_l", [-5.5, 13, -4], [-1.5, 20, -3], "leather", "stitch"),
        Box("apron", [-3.5, 5, -4.5], [3.5, 13, -3.5], "leather", "straps"),
        Box("apron_pocket", [-2.5, 6, -5.5], [2.5, 9, -4.5], "leather", "stitch"),
        Box("belt", [-5.5, 12, -4], [5.5, 14, 4], "brass", "rivets"),
        Box("straps", [-4.5, 14, -3.7], [4.5, 20, -2.7], "leather", "straps"),
        Box("coin_purse", [4.5, 10, -2], [6.5, 13, 0], "cloth_red"),
    ], children=[head, pack, Bone("arm_r", (6.5, 19, 0), boxes=arm_r, children=[pouch]),
                 Bone("arm_l", (-6.5, 19, 0), boxes=mirror(arm_r), children=[scale])])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (2.5, 10, 0), boxes=leg_r), Bone("leg_l", (-2.5, 10, 0), boxes=mirror(leg_r)), body])
