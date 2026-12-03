"""Formes des gardiens des cimes (arbres d'os et de cubes), lues par generate_peaks_models.py.

Coordonnées Blockbench : pixels, y vers le haut, pieds en (0, 0, 0), face vers -z, droite de la créature vers +x.
Os animés : root, body, head, arm_r, arm_l, leg_r, leg_l, weapon, shield, cape, banner, jaw, hind_r, hind_l, tail,
boulder, cloth1-3, halo, plate_r, plate_l ; lumineux : eyes, core, veins_* (et cristaux décoratifs).

DA « roche et bronze » : statues de chevaliers en ardoise, basalte et tuf, armures taillées à arêtes vives, bronze
oxydé (vert-de-gris), étoffes rouge sombre et ocre, filons de cristal ambré qui courent dans la pierre.

  écuyer     chevalier léger : heaume à nasal, épée large, targe ronde, tabard court armorié ;
  pavois     trapu et large : immense pavois cerclé de bronze fendu d'un filon, masse courte, heaume plat ;
  piquier    élancé : chapel à large bord, épaulière unique, très longue pique à fanion ;
  molosse    quadrupède de pierre : gueule large, collier à pointes, échine de cristaux ;
  golem      blocs empilés : épaules énormes, longs bras à poings massifs, tête enfoncée, géodes ;
  capitaine  chevalier orné : cimier, épaulières étagées, cape, bannière portée au dos, épée longue ;
  bannière   hampe plantée dans un socle éclaté, fleuron à cristal, étoffe en trois pans ;
  champion   colosse monumental : couronne de monolithes, épaulières gigantesques, grande cape, épée colossale.
"""
from model_parts import Bone, Box, crystal, glow_bone, mirror, mirror_bone, rivets


def light(name, origin, boxes, rotation=(0, 0, 0)):
    """Os lumineux : (nom, de, à[, matière[, motif[, gonflement]]]) par cube."""
    out = []
    for spec in boxes:
        n, a, b = spec[:3]
        out.append(Box(n, a, b, spec[3] if len(spec) > 3 else "glow", spec[4] if len(spec) > 4 else None,
                       spec[5] if len(spec) > 5 else 0.0))
    return Bone(name, origin, rotation, out, glow=True)


def shard(name, base, size, height, rotation, material="slate", tip="tuff_light"):
    """Éclat de roche dressé : fût, tête rétrécie, pointe ; incliné par ``rotation`` (os décoratif)."""
    x, y, z = base
    s = size
    return Bone(name, base, rotation, [
        Box(f"{name}_a", [x - s / 2, y, z - s / 2], [x + s / 2, y + height, z + s / 2], material, "strata"),
        Box(f"{name}_b", [x - (s - 1) / 2, y + height, z - (s - 1) / 2],
            [x + (s - 1) / 2, y + height + 2, z + (s - 1) / 2], tip),
    ])


# ---------------------------------------------------------------- écuyer

def squire():
    leg_r = [Box("thigh_r", [0.5, 6, -2], [4.5, 12, 2], "basalt", "strata"),
             Box("greave_r", [0.5, 1, -2.5], [4.5, 6, 2.5], "slate", "carved"),
             Box("knee_r", [1, 5, -3.5], [4, 8, -2.5], "bronze", "rivets"),
             Box("sabaton_r", [0.5, 0, -3.5], [4.5, 1, 2.5], "slate_dark"),
             Box("toe_r", [1, 0, -4.5], [4, 1, -3.5], "bronze_dark")]
    arm_r = [Box("pauldron_r", [4.5, 19, -3], [9.5, 23, 3], "slate_dark", "carved"),
             Box("pauldron_lip_r", [4.5, 18, -3.5], [10.5, 19, 3.5], "bronze", "rivets"),
             Box("pauldron_cap_r", [5, 23, -2.5], [9, 24, 2.5], "slate"),
             Box("arm_r", [5, 12, -1.5], [8, 18, 1.5], "basalt", "strata"),
             Box("vambrace_r", [4.5, 13, -2], [8.5, 16, 2], "bronze", "bands"),
             Box("gauntlet_r", [4.5, 10, -2], [8.5, 13, 2], "slate", "carved")]
    weapon = Bone("weapon", (6.5, 11, 0), boxes=[
        Box("pommel", [6, 10, 1], [7, 12, 3], "bronze"),
        Box("grip", [6, 10, -2], [7, 12, 1], "leather"),
        Box("guard", [5.5, 7, -4], [7.5, 15, -3], "bronze", "carved"),
        Box("blade", [6, 9, -17], [7, 13, -4], "slate", "edge"),
        Box("tip", [6, 10, -19], [7, 12, -17], "slate"),
    ], children=[light("blade_vein", (6.5, 11, -10), [("fuller", [6, 10.5, -16], [7, 11.5, -5], "glow", None, 0.1)])])
    shield = Bone("shield", (-9, 15, 0), boxes=[
        Box("targe", [-11, 10, -4], [-10, 20, 4], "tuff", "carved"),
        Box("targe_n", [-11, 11, -5], [-10, 19, -4], "tuff"),
        Box("targe_s", [-11, 11, 4], [-10, 19, 5], "tuff"),
        Box("targe_rim_t", [-11.5, 20, -3], [-10.5, 21, 3], "bronze"),
        Box("targe_rim_b", [-11.5, 9, -3], [-10.5, 10, 3], "bronze"),
        Box("boss", [-12, 14, -1], [-11, 16, 1], "verdigris"),
        Box("strap", [-10, 13, -1], [-9, 17, 1], "leather"),
    ], children=[light("boss_gem", (-12, 15, 0), [("boss_gem", [-12.5, 14.5, -0.5], [-11.5, 15.5, 0.5])])])
    arm_l = Bone("arm_l", (-6.5, 21, 0), boxes=mirror(arm_r), children=[shield])
    eyes = light("eyes", (0, 25, -3), [("eye_r", [0.5, 25, -3.2], [2.5, 26, -2.2]),
                                       ("eye_l", [-2.5, 25, -3.2], [-0.5, 26, -2.2])])
    head = Bone("head", (0, 22, 0), boxes=[
        Box("helm", [-3, 22, -3], [3, 28, 3], "slate", "helm"),
        Box("brow", [-3.5, 26, -3.5], [3.5, 27, 3.5], "slate_dark", "carved"),
        Box("dome", [-2.5, 28, -2.5], [2.5, 29, 2.5], "slate"),
        Box("dome_top", [-1.5, 29, -1.5], [1.5, 30, 1.5], "tuff_light"),
        Box("nasal", [-0.5, 23, -4], [0.5, 27, -3], "bronze"),
        Box("cheek_r", [2.5, 22, -3.5], [3.5, 25, -1.5], "slate_dark"),
        Box("cheek_l", [-3.5, 22, -3.5], [-2.5, 25, -1.5], "slate_dark"),
    ], children=[eyes])
    core = light("core", (0, 18, -4), [("core", [-1, 17, -4.2], [1, 19, -3.2], "glow", "facets")])
    veins = light("veins_torso", (0, 17, 0), [("vein_a", [3.6, 14, -1], [4.6, 19, 0]),
                                              ("vein_b", [3.6, 18, 0], [4.6, 21, 1]),
                                              ("vein_c", [-4.6, 15, 0], [-3.6, 18, 1])])
    body = Bone("body", (0, 12, 0), boxes=[
        Box("belt", [-4.5, 11, -2.5], [4.5, 13, 2.5], "leather", "rivets"),
        Box("buckle", [-1, 11, -3.5], [1, 13, -2.5], "bronze"),
        Box("torso", [-4, 13, -2.5], [4, 22, 2.5], "basalt", "strata"),
        Box("breastplate", [-3.5, 14, -3.5], [3.5, 21, -2.5], "slate", "carved"),
        Box("tabard", [-3, 5, -3.5], [3, 11, -2.5], "banner_red", "heraldry"),
        Box("tabard_back", [-3.5, 6, 2.5], [3.5, 21, 3.5], "banner_red", "tatter"),
        Box("tab_rag_a", [-3, 4, -3.5], [-1, 5, -2.5], "banner_red"),
        Box("tab_rag_b", [0, 3, -3.5], [2, 5, -2.5], "banner_red"),
        Box("gorget", [-3.5, 21, -3.5], [3.5, 23, 3.5], "bronze", "bands"),
    ], children=[head, core, veins, Bone("arm_r", (6.5, 21, 0), boxes=arm_r, children=[weapon]), arm_l])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (2.5, 12, 0), boxes=leg_r), Bone("leg_l", (-2.5, 12, 0), boxes=mirror(leg_r)), body])


# ---------------------------------------------------------------- porte-pavois

def bulwark():
    leg_r = [Box("thigh_r", [0.5, 5, -2.5], [5.5, 10, 2.5], "basalt", "strata"),
             Box("greave_r", [0, 1, -3], [6, 5, 3], "slate", "carved"),
             Box("knee_r", [1, 4, -4], [5, 7, -3], "bronze_dark", "rivets"),
             Box("sabaton_r", [0, 0, -4], [6, 1, 3], "slate_dark")]
    arm_r = [Box("pauldron_r", [5.5, 16, -4], [12.5, 22, 4], "slate_dark", "carved"),
             Box("pauldron_lip_r", [5.5, 15, -4.5], [13.5, 16, 4.5], "bronze_dark", "rivets"),
             Box("arm_r", [7, 9, -2], [11, 16, -2 + 4], "basalt", "strata"),
             Box("gauntlet_r", [6.5, 6, -2.5], [11.5, 10, 2.5], "slate", "carved")]
    weapon = Bone("weapon", (9, 7.5, 0), boxes=[
        Box("haft", [8.5, 7, -10], [9.5, 8, 2], "bronze_dark", "bands"),
        Box("haft_end", [8, 6.5, 2], [10, 8.5, 3], "bronze"),
        Box("mace_head", [7, 5, -15], [11, 10, -10], "basalt", "veins"),
        Box("flange_t", [8.5, 10, -14.5], [9.5, 11, -10.5], "bronze"),
        Box("flange_b", [8.5, 4, -14.5], [9.5, 5, -10.5], "bronze"),
        Box("flange_r", [11, 7, -14.5], [12, 8, -10.5], "bronze"),
        Box("flange_l", [6, 7, -14.5], [7, 8, -10.5], "bronze"),
        Box("mace_cap", [8, 6.5, -16], [10, 8.5, -15], "verdigris"),
    ])
    rift = light("veins_shield", (-8, 16, -9), [
        ("rift_a", [-8.5, 19, -9.2], [-7.5, 23, -8.2]), ("rift_b", [-9.5, 16, -9.2], [-8.5, 19, -8.2]),
        ("rift_c", [-8.5, 11, -9.2], [-7.5, 16, -8.2]), ("rift_d", [-7.5, 7, -9.2], [-6.5, 11, -8.2]),
        ("rift_e", [-8.5, 3, -9.2], [-7.5, 7, -8.2]), ("rift_f", [-6.5, 18, -9.2], [-5.5, 19, -8.2]),
        ("rift_g", [-10.5, 9, -9.2], [-9.5, 10, -8.2])])
    shield = Bone("shield", (-9, 8, 0), boxes=[
        Box("pavise", [-15, 3, -8], [-1, 23, -6], "tuff", "strata"),
        Box("pavise_rim_t", [-15.5, 23, -8.5], [-0.5, 25, -5.5], "bronze", "rivets"),
        Box("pavise_rim_b", [-15.5, 1, -8.5], [-0.5, 3, -5.5], "bronze", "rivets"),
        Box("pavise_rim_r", [-1, 3, -8.5], [0, 23, -5.5], "bronze"),
        Box("pavise_rim_l", [-16, 3, -8.5], [-15, 23, -5.5], "bronze"),
        Box("pavise_crest", [-10, 25, -8], [-6, 26, -6], "verdigris"),
        Box("pavise_band", [-15, 13, -9], [-1, 14, -8], "bronze_dark"),
        Box("pavise_grip", [-10, 10, -6], [-8, 16, -4], "leather"),
    ], children=[rift])
    arm_l = Bone("arm_l", (-9, 19, 0), boxes=mirror(arm_r), children=[shield])
    eyes = light("eyes", (0, 23, -3.5), [("eyes", [-2.5, 23, -3.7], [2.5, 24, -2.7])])
    head = Bone("head", (0, 20, 0), boxes=[
        Box("helm", [-3.5, 20, -3.5], [3.5, 26, 3.5], "slate", "carved"),
        Box("helm_top", [-4, 26, -4], [4, 27, 4], "slate_dark"),
        Box("slit_bar", [-3, 22, -4], [3, 23, -3.5 + 0.5], "bronze_dark"),
        Box("breath_r", [1, 20.5, -4], [3, 21.5, -3], "basalt"),
        Box("breath_l", [-3, 20.5, -4], [-1, 21.5, -3], "basalt"),
    ], children=[eyes])
    core = light("core", (0, 15, -4.5), [("core", [-1.5, 13.5, -5], [1.5, 16.5, -4], "glow", "facets")])
    body = Bone("body", (0, 10, 0), boxes=[
        Box("waist", [-5.5, 9, -3], [5.5, 12, 3], "bronze_dark", "rivets"),
        Box("faulds", [-5, 5, -3.5], [5, 9, 3.5], "slate", "carved"),
        Box("torso", [-6, 12, -4], [6, 21, 4], "basalt", "strata"),
        Box("breastplate", [-5, 12, -5], [5, 19, -4], "slate", "carved"),
        Box("gorget", [-4.5, 19, -4.5], [4.5, 21, 4.5], "bronze", "bands"),
        Box("back_tabard", [-4, 4, 4], [4, 18, 5], "banner_ochre", "tatter"),
    ], children=[head, core, Bone("arm_r", (9, 19, 0), boxes=arm_r, children=[weapon]), arm_l])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (3, 10, 0), boxes=leg_r), Bone("leg_l", (-3, 10, 0), boxes=mirror(leg_r)), body])


# ---------------------------------------------------------------- piquier

def pikeman():
    leg_r = [Box("thigh_r", [0.5, 7, -1.5], [3.5, 14, 1.5], "basalt", "strata"),
             Box("greave_r", [0.5, 1, -2], [3.5, 7, 2], "slate", "carved"),
             Box("knee_r", [1, 6, -3], [3, 8, -2], "bronze"),
             Box("sabaton_r", [0.5, 0, -3], [3.5, 1, 2], "slate_dark")]
    arm_r = [Box("arm_r", [3.5, 13, -1.5], [6.5, 22, 1.5], "basalt", "strata"),
             Box("shoulder_r", [3.5, 20, -2], [6.5, 23, 2], "slate", "carved"),
             Box("vambrace_r", [3.5, 14, -2], [6.5, 17, 2], "bronze", "bands"),
             Box("gauntlet_r", [3.5, 11, -2], [6.5, 14, 2], "slate_dark")]
    arm_l = [Box("arm_l", [-6.5, 13, -1.5], [-3.5, 22, 1.5], "basalt", "strata"),
             Box("vambrace_l", [-6.5, 14, -2], [-3.5, 17, 2], "bronze", "bands"),
             Box("gauntlet_l", [-6.5, 11, -2], [-3.5, 14, 2], "slate_dark"),
             Box("spaulder", [-8.5, 19, -3.5], [-3.5, 25, 3.5], "slate_dark", "carved"),
             Box("spaulder_mid", [-9, 17, -3], [-4, 19, 3], "bronze", "rivets"),
             Box("spaulder_low", [-8.5, 15, -2.5], [-4.5, 17, 2.5], "slate"),
             Box("spaulder_fin", [-7, 25, -2], [-5, 27, 2], "tuff_light")]
    pennant = Bone("pennant", (5, 12, -27), boxes=[
        Box("pennant", [4.5, 7, -29], [5.5, 12, -24], "banner_red", "heraldry"),
        Box("pennant_tail_a", [4.5, 5, -29], [5.5, 7, -27], "banner_red"),
        Box("pennant_tail_b", [4.5, 4, -29], [5.5, 5, -28], "banner_red"),
    ])
    weapon = Bone("weapon", (5, 12, 0), boxes=[
        Box("shaft", [4.5, 11.5, -30], [5.5, 12.5, 9], "ashwood"),
        Box("butt_cap", [4, 11, 9], [6, 13, 11], "bronze"),
        Box("collar", [4, 11, -31], [6, 13, -29], "bronze", "bands"),
        Box("pike_head", [4.5, 10.5, -36], [5.5, 13.5, -31], "bronze", "edge"),
        Box("pike_tip", [4.5, 11.5, -39], [5.5, 12.5, -36], "bronze_light"),
        Box("lug_t", [4.5, 13.5, -31], [5.5, 14.5, -30], "verdigris"),
        Box("lug_b", [4.5, 9.5, -31], [5.5, 10.5, -30], "verdigris"),
    ], children=[pennant, light("pike_glow", (5, 12, -33), [("pike_edge", [4.5, 11.5, -36], [5.5, 12.5, -32],
                                                             "glow", None, 0.08)])])
    eyes = light("eyes", (0, 26, -3), [("eyes", [-2, 25, -3.2], [2, 26, -2.2])])
    head = Bone("head", (0, 23, 0), boxes=[
        Box("skull", [-2.5, 23, -2.5], [2.5, 28, 2.5], "basalt", "helm"),
        Box("chapel", [-3, 27, -3], [3, 30, 3], "slate", "carved"),
        Box("brim", [-5.5, 27, -5.5], [5.5, 28, 5.5], "slate_dark", "carved"),
        Box("brim_lip", [-6, 26.5, -6], [6, 27.5, -5], "bronze"),
        Box("chapel_top", [-1.5, 30, -1.5], [1.5, 31, 1.5], "bronze_dark"),
        Box("bevor", [-2.5, 23, -3], [2.5, 25, -2], "bronze", "rivets"),
    ], children=[eyes])
    core = light("core", (0, 19, -2.5), [("core", [-1, 18, -3], [1, 20, -2], "glow", "facets")])
    veins = light("veins_leg", (0, 8, 0), [("vein_shin", [3.4, 2, -1], [4.4, 6, 0]),
                                           ("vein_thigh", [-4.4, 8, 0], [-3.4, 12, 1])])
    body = Bone("body", (0, 14, 0), boxes=[
        Box("belt", [-3.5, 13, -2], [3.5, 15, 2], "leather", "rivets"),
        Box("torso", [-3.5, 15, -2], [3.5, 23, 2], "slate", "carved"),
        Box("gorget", [-3, 22, -2.5], [3, 24, 2.5], "bronze", "bands"),
        Box("skirt", [-3.5, 6, -2.5], [3.5, 13, 2.5], "banner_ochre", "tatter"),
        Box("sash", [-3.5, 17, -2.5], [3.5, 18, 2.5], "banner_red"),
    ], children=[head, core, Bone("arm_r", (5, 22, 0), boxes=arm_r, children=[weapon]),
                 Bone("arm_l", (-5, 22, 0), boxes=arm_l)])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (2, 14, 0), boxes=leg_r, children=[veins]), Bone("leg_l", (-2, 14, 0), boxes=mirror(leg_r)),
        body])


# ---------------------------------------------------------------- molosse

def hound():
    leg_r = [Box("foreleg_r", [2.5, 1, -7], [6.5, 8, -3], "basalt", "strata"),
             Box("forepaw_r", [2.5, 0, -8.5], [6.5, 2, -3.5], "slate_dark", "carved"),
             Box("foreclaw_r", [3, 0, -9.5], [6, 1, -8.5], "bronze_dark")]
    hind_r = [Box("haunch_r", [2.5, 4, 3], [6.5, 10, 8], "basalt", "strata"),
              Box("hock_r", [3, 1, 5], [6, 5, 8], "slate"),
              Box("hindpaw_r", [2.5, 0, 3], [6.5, 2, 8], "slate_dark")]
    jaw = Bone("jaw", (0, 9, -10), boxes=[
        Box("jaw", [-3.5, 6, -19], [3.5, 9, -10], "slate_dark", "carved"),
        Box("fang_r", [1.5, 9, -18.5], [2.5, 11, -17.5], "tuff_light"),
        Box("fang_l", [-2.5, 9, -18.5], [-1.5, 11, -17.5], "tuff_light"),
        Box("teeth", [-2.5, 9, -17], [2.5, 10, -16], "tuff_light", None, -0.1),
    ])
    eyes = light("eyes", (0, 13.5, -15), [("eye_r", [1, 13, -15.4], [3, 14, -14.4]),
                                          ("eye_l", [-3, 13, -15.4], [-1, 14, -14.4]),
                                        ("maw", [-2.5, 9.5, -16], [2.5, 10.5, -11])])
    head = Bone("head", (0, 11, -8), boxes=[
        Box("skull", [-4.5, 9, -15], [4.5, 15, -8], "tuff", "carved"),
        Box("brow", [-5, 14, -16], [5, 16, -12], "slate_dark", "strata"),
        Box("muzzle", [-3.5, 10, -19], [3.5, 13, -15], "tuff", "strata"),
        Box("nose", [-1.5, 12, -20], [1.5, 13, -19], "basalt"),
        Box("ear_r", [3, 15, -11], [5, 18, -9], "slate_dark"),
        Box("ear_l", [-5, 15, -11], [-3, 18, -9], "slate_dark"),
        Box("cheek_r", [4.5, 8, -14], [5.5, 12, -9], "basalt"),
        Box("cheek_l", [-5.5, 8, -14], [-4.5, 12, -9], "basalt"),
    ], children=[jaw, eyes])
    spikes = rivets("collar_spike", [(x, 15, -8.5) for x in (-4, -1.5, 1.5, 4)] +
                    [(6, 11, -8.5), (-6, 11, -8.5)], "bronze_light", 2, 0.1)
    tail = Bone("tail", (0, 11, 7), boxes=[
        Box("tail", [-1, 8, 7], [1, 12, 11], "basalt", "strata"),
        Box("tail_end", [-1.5, 6, 10], [1.5, 9, 13], "slate_dark"),
    ], children=[crystal("tail_shard", (0, 9, 12), 3, 2)])
    spine = [crystal("spine_a", (0, 14, -5.5), 7, 3), crystal("spine_b", (0, 13, -1.5), 8, 3, turn=30),
             crystal("spine_c", (0, 13, 2.5), 6, 3, turn=60), crystal("spine_d", (0, 12, 6), 4, 2)]
    body = Bone("body", (0, 9, 0), boxes=[
        Box("chest", [-5.5, 5, -9], [5.5, 14, -2], "tuff", "carved"),

        Box("barrel", [-4.5, 6, -2], [4.5, 13, 8], "basalt", "strata"),
        Box("rump", [-5, 7, 4], [5, 12, 9], "slate"),
        Box("collar", [-6, 8, -9.5], [6, 15, -7.5], "bronze", "rivets"),
        Box("belly_plate", [-3.5, 5, -1], [3.5, 6, 6], "bronze_dark"),
    ] + spikes, children=[head, tail, light("core", (0, 10, -9.5), [
        ("core", [-1.5, 9, -10], [1.5, 12, -9], "glow", "facets")])] + spine)
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (4.5, 8, -5), boxes=leg_r), Bone("leg_l", (-4.5, 8, -5), boxes=mirror(leg_r)),
        Bone("hind_r", (4.5, 9, 5), boxes=hind_r), Bone("hind_l", (-4.5, 9, 5), boxes=mirror(hind_r)), body])


# ---------------------------------------------------------------- golem de minerai

def golem():
    leg_r = [Box("leg_r", [2, 2, -4.5], [9, 14, 4.5], "basalt", "strata"),
             Box("knee_r", [2.5, 7, -5.5], [8.5, 12, -4.5], "tuff"),
             Box("foot_r", [1, 0, -6], [10, 3, 5], "slate_dark", "carved")]
    arm_r = [Box("shoulder_r", [9, 28, -7], [21, 40, 7], "slate", "strata"),
             Box("shoulder_cap_r", [11, 40, -5], [19, 42, 5], "tuff"),
             Box("upper_r", [12, 18, -4], [19, 27, 4], "basalt", "strata"),
             Box("forearm_r", [11, 9, -5], [20, 18, 5], "slate_dark", "carved"),
             Box("fist_r", [10, 0, -6], [21, 9, 6], "basalt", "veins"),
             Box("knuckle_r", [10.5, 2, -7], [20.5, 7, -6], "tuff_light")]
    geode_r = Bone("geode_r", (15, 42, 0), children=[
        crystal("geode_r1", (14, 42, -1), 6, 3), crystal("geode_r2", (17, 41, 2.5), 4, 2, turn=20),
        crystal("geode_r3", (17, 39, -5), 4, 2, turn=70)])
    vein_arm = light("veins_arm_r", (15, 20, -5), [("vein_arm_a", [15, 19, -5.2], [16, 26, -4.2]),
                                                    ("vein_arm_b", [13, 11, -5.7], [14, 16, -4.7]),
                                                    ("vein_arm_c", [14, 15, -5.7], [15, 17, -4.7])])
    boulder = Bone("boulder", (15.5, 5, -10), boxes=[
        Box("boulder", [11.5, 1, -14], [19.5, 9, -6], "tuff", "veins"),
        Box("boulder_lump_a", [12.5, 3, -15], [17.5, 8, -14], "slate"),
        Box("boulder_lump_b", [13.5, 9, -12], [17.5, 10, -8], "slate_dark"),
    ])
    crag = Bone("crag_r", (19, 38, 3), (8, 0, -16), boxes=[
        Box("crag_r", [17, 36, 0], [22, 43, 6], "tuff", "strata"),
        Box("crag_tip_r", [18, 43, 1], [21, 45, 4], "tuff_light")])
    arm_r_bone = Bone("arm_r", (15, 33, 0), boxes=arm_r, children=[geode_r, crag, vein_arm, boulder])
    arm_l_bone = mirror_bone(Bone("arm_r", (15, 33, 0), boxes=arm_r, children=[geode_r, crag, vein_arm]))
    eyes = light("eyes", (0, 30, -12), [("eye_r", [0.5, 29.5, -12.4], [2.5, 30.5, -11.4]),
                                        ("eye_l", [-2.5, 29.5, -12.4], [-0.5, 30.5, -11.4])])
    head = Bone("head", (0, 30, -6), boxes=[
        Box("head", [-4, 27, -12], [4, 34, -5], "basalt", "carved"),
        Box("brow", [-5, 31, -13], [5, 34, -9], "slate_dark", "strata"),
        Box("jaw", [-3, 26, -11], [3, 28, -6], "tuff"),
    ], children=[eyes])
    core = light("core", (0, 22.5, -8), [("core", [-2.5, 20, -8.6], [2.5, 25, -7.6], "glow", "facets"),
                                         ("core_spark", [-0.5, 25, -8.4], [0.5, 27, -7.4])])
    veins = light("veins_torso", (0, 30, -7), [
        ("vein_t1", [5, 29, -7.6], [6, 34, -6.6]), ("vein_t2", [6, 33, -7.6], [7, 36, -6.6]),
        ("vein_t3", [-7, 30, -7.6], [-6, 35, -6.6]), ("vein_t4", [-6, 28, -7.6], [-5, 31, -6.6]),
        ("vein_back", [-2, 20, 7.2], [-1, 33, 8.2])])
    back = Bone("back_geode", (0, 36, 2), children=[
        crystal("geode_b1", (-3, 36, 1), 6, 3, turn=30), crystal("geode_b2", (3, 36, 2.5), 4, 2),
        crystal("geode_b3", (0, 35, 5), 3, 2, turn=60)])
    body = Bone("body", (0, 14, 0), boxes=[
        Box("pelvis", [-8, 12, -5.5], [8, 19, 5.5], "basalt", "strata"),
        Box("torso", [-9, 18, -6], [9, 32, 7], "tuff", "strata"),
        Box("mantle", [-10, 28, -7], [10, 36, 5], "slate", "strata"),
        Box("chest_slab", [-7, 18, -8], [7, 27, -6], "slate_dark", "carved"),
        Box("back_slab", [-9, 18, 7], [9, 34, 8], "slate_dark", "strata"),
        Box("belly_band", [-8.5, 17, -7], [8.5, 19, 7], "bronze_dark", "rivets"),
    ], children=[head, core, veins, back, arm_r_bone, arm_l_bone])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (5.5, 14, 0), boxes=leg_r), Bone("leg_l", (-5.5, 14, 0), boxes=mirror(leg_r)), body])


# ---------------------------------------------------------------- capitaine

def captain():
    leg_r = [Box("thigh_r", [0.5, 7, -2], [4.5, 14, 2], "basalt", "strata"),
             Box("greave_r", [0.5, 1, -2.5], [4.5, 7, 2.5], "slate", "carved"),
             Box("knee_r", [1, 6, -3.5], [4, 9, -2.5], "bronze", "rivets"),
             Box("sabaton_r", [0.5, 0, -4], [4.5, 1, 2], "slate_dark"),
             Box("toe_r", [1, 0, -5], [4, 1, -4], "bronze")]
    arm_r = [Box("pauldron_r", [5, 23, -3.5], [11, 28, 3.5], "slate_dark", "carved"),
             Box("pauldron_mid_r", [6, 21, -3.5], [12, 23, 3.5], "bronze", "rivets"),
             Box("pauldron_low_r", [6.5, 19, -3], [12.5, 21, 3], "slate"),
             Box("pauldron_crest_r", [6.5, 28, -2], [9.5, 29, 2], "verdigris"),
             Box("arm_r", [6, 14, -1.5], [9, 21, 1.5], "basalt", "strata"),
             Box("vambrace_r", [5.5, 15, -2], [9.5, 18, 2], "bronze", "bands"),
             Box("gauntlet_r", [5.5, 12, -2], [9.5, 15, 2], "slate", "carved")]
    weapon = Bone("weapon", (7.5, 13, 0), boxes=[
        Box("pommel", [7, 12, 2], [8, 14, 4], "verdigris"),
        Box("grip", [7, 12, -2], [8, 14, 2], "leather"),
        Box("guard", [6.5, 8, -4], [8.5, 18, -3], "bronze", "carved"),
        Box("blade", [7, 11, -24], [8, 15, -4], "slate", "edge"),
        Box("tip", [7, 12, -26], [8, 14, -24], "slate"),
    ], children=[light("blade_vein", (7.5, 13, -14), [("fuller", [7, 12.5, -23], [8, 13.5, -5],
                                                       "glow", None, 0.1)])])
    arm_l = Bone("arm_l", (-7.5, 25, 0), boxes=mirror(arm_r))
    eyes = light("eyes", (0, 30, -3), [("eye_r", [0.5, 29.5, -3.2], [2.5, 30.5, -2.2]),
                                       ("eye_l", [-2.5, 29.5, -3.2], [-0.5, 30.5, -2.2])])
    head = Bone("head", (0, 26, 0), boxes=[
        Box("helm", [-3, 26, -3], [3, 33, 3], "slate", "helm"),
        Box("brow", [-3.5, 31, -3.5], [3.5, 32, 3.5], "bronze", "rivets"),
        Box("bevor", [-3.5, 26, -3.5], [3.5, 28, -2.5], "slate_dark", "carved"),
        Box("crest_fin", [-0.5, 33, -3], [0.5, 37, 4], "bronze_light"),
        Box("crest_base", [-1, 33, -2], [1, 34, 3], "slate_dark"),
        Box("plume", [-0.5, 35, 3], [0.5, 37, 7], "banner_red"),
        Box("plume_tail", [-0.5, 31, 5], [0.5, 35, 7], "banner_red"),
    ], children=[eyes])
    cape = Bone("cape", (0, 27, 3.5), boxes=[
        Box("cape", [-5, 6, 4], [5, 27, 5], "banner_red", "tatter"),
        Box("cape_rag_a", [-5, 4, 4], [-2, 6, 5], "banner_red"),
        Box("cape_rag_b", [0, 3, 4], [2, 6, 5], "banner_red"),
        Box("cape_rag_c", [3, 5, 4], [5, 6, 5], "banner_red"),
        Box("cape_clasp_r", [3, 25, 3], [5, 27, 4], "bronze"),
        Box("cape_clasp_l", [-5, 25, 3], [-3, 27, 4], "bronze"),
    ])
    banner = Bone("banner", (0, 20, 6), boxes=[
        Box("banner_pole", [-4.5, 12, 6], [-3.5, 50, 7], "bronze_dark", "bands"),
        Box("banner_bar", [-11, 47, 5.5], [-3, 48, 7.5], "bronze"),
        Box("banner_cloth", [-10.5, 36, 7], [-3.5, 47, 8], "banner_ochre", "heraldry"),
        Box("banner_rag", [-10.5, 34, 7], [-7.5, 36, 8], "banner_ochre"),
        Box("banner_rag_b", [-6.5, 33, 7], [-3.5, 36, 8], "banner_ochre"),
        Box("banner_cap", [-5, 50, 5.5], [-3, 51, 7.5], "bronze"),
    ], children=[light("banner_gem", (-4, 52, 6.5), [("banner_gem", [-4.5, 51, 6], [-3.5, 53, 7])])])
    core = light("core", (0, 22, -4), [("core", [-1.5, 20.5, -4.5], [1.5, 23.5, -3.5], "glow", "facets")])
    body = Bone("body", (0, 14, 0), boxes=[
        Box("belt", [-5, 13, -3], [5, 15, 3], "leather", "rivets"),
        Box("buckle", [-1.5, 13, -4], [1.5, 15, -3], "verdigris"),
        Box("torso", [-5, 15, -3], [5, 26, 3], "basalt", "strata"),
        Box("breastplate", [-4, 17, -4], [4, 25, -3], "slate", "carved"),
        Box("tabard", [-3.5, 5, -4], [3.5, 13, -3], "banner_red", "heraldry"),
        Box("tassets", [-5, 9, -3.5], [5, 13, 3.5], "slate_dark", "carved"),
        Box("gorget", [-4, 25, -4], [4, 27, 4], "bronze", "bands"),
    ], children=[head, core, cape, banner, Bone("arm_r", (7.5, 25, 0), boxes=arm_r, children=[weapon]), arm_l])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (2.5, 14, 0), boxes=leg_r), Bone("leg_l", (-2.5, 14, 0), boxes=mirror(leg_r)), body])


# ---------------------------------------------------------------- bannière plantée

def banner():
    cloth3 = Bone("cloth3", (0, 25, 1.5), boxes=[
        Box("cloth_low", [-7, 19, 1], [7, 25, 2], "banner_red", "tatter"),
        Box("rag_a", [-7, 15, 1], [-4, 19, 2], "banner_red"),
        Box("rag_b", [-3, 16, 1], [0, 19, 2], "banner_red"),
        Box("rag_c", [1, 14, 1], [3, 19, 2], "banner_red"),
        Box("rag_d", [4, 17, 1], [7, 19, 2], "banner_red"),
    ])
    cloth2 = Bone("cloth2", (0, 33, 1.5), boxes=[
        Box("cloth_mid", [-7, 25, 1], [7, 33, 2], "banner_red", "chevron")
], children=[cloth3])
    cloth1 = Bone("cloth1", (0, 41, 1.5), boxes=[
        Box("cloth_top", [-7, 33, 1], [7, 41, 2], "banner_red", "heraldry"),
        Box("cloth_hem", [-7.5, 40, 0.5], [7.5, 41, 2.5], "banner_ochre")], children=[cloth2])
    core = light("core", (0, 47, 0), [("core", [-1, 47, -1], [1, 51, 1], "glow", "facets"),
                                      ("core_tip", [-0.5, 51, -0.5], [0.5, 53, 0.5])])
    head = Bone("head", (0, 44, 0), boxes=[
        Box("finial_base", [-1.5, 44, -1.5], [1.5, 46, 1.5], "bronze", "bands"),
        Box("finial_cup", [-2.5, 46, -2.5], [2.5, 47, 2.5], "verdigris"),
        Box("prong_r", [1.5, 47, -0.5], [2.5, 50, 0.5], "bronze_light"),
        Box("prong_l", [-2.5, 47, -0.5], [-1.5, 50, 0.5], "bronze_light"),
        Box("prong_n", [-0.5, 47, -2.5], [0.5, 49, -1.5], "bronze_light"),
        Box("prong_s", [-0.5, 47, 1.5], [0.5, 49, 2.5], "bronze_light"),
    ], children=[core])
    veins = light("veins_base", (0, 2, 0), [("vein_a", [-3, 3, -5.2], [-2, 4, -4.2]),
                                            ("vein_b", [-2, 2, -5.2], [1, 3, -4.2]),
                                            ("vein_c", [5.2, 1, -1], [6.2, 4, 0])])
    body = Bone("body", (0, 3, 0), boxes=[
        Box("pole", [-1, 3, -1], [1, 44, 1], "bronze_dark", "bands"),
        Box("bar", [-8, 41, -1], [8, 42, 1], "bronze", "rivets"),
        Box("bar_end_r", [8, 40.5, -1.5], [9, 42.5, 1.5], "verdigris"),
        Box("bar_end_l", [-9, 40.5, -1.5], [-8, 42.5, 1.5], "verdigris"),
        Box("socket", [-2, 3, -2], [2, 7, 2], "bronze", "rivets"),
        Box("plinth", [-5, 0, -5], [5, 3, 5], "basalt", "veins"),
        Box("chunk_a", [-7, 0, -3], [-5, 2, 2], "tuff", "strata"),
        Box("chunk_b", [4, 0, 2], [7, 4, 6], "slate", "strata"),
        Box("chunk_c", [-4, 0, -7], [1, 2, -5], "slate_dark"),
    ], children=[head, cloth1, veins, shard("shard_a", (3.5, 2, -3.5), 2, 4, (12, 0, -18)),
                 shard("shard_b", (-4, 2, 3.5), 2, 3, (-14, 0, 16), "basalt")])
    return Bone("root", (0, 0, 0), children=[body])


# ---------------------------------------------------------------- champion des cimes

def champion():
    leg_r = [Box("thigh_r", [1, 12, -4], [8, 22, 4], "basalt", "strata"),
             Box("greave_r", [0.5, 2, -4.5], [8.5, 12, 4.5], "slate", "carved"),
             Box("knee_r", [1.5, 10, -6], [7.5, 15, -5], "bronze", "rivets"),
             Box("knee_spike_r", [3.5, 12, -7], [5.5, 14, -6], "verdigris"),
             Box("sabaton_r", [0.5, 0, -6.5], [8.5, 2, 4.5], "slate_dark", "carved"),
             Box("toe_r", [2, 0, -7.5], [7, 2, -6.5], "bronze_dark")]
    leg_vein = light("veins_leg_r", (4.5, 7, -4.8), [("vein_shin_r", [3.5, 3, -4.8], [4.5, 9, -3.8]),
                                                      ("vein_shin_r2", [4.5, 8, -4.8], [5.5, 11, -3.8]),
                                                      ("vein_thigh_r", [8.2, 14, -1], [9.2, 20, 0])])
    arm_r = [Box("arm_r", [11, 23, -3.5], [17, 36, 3.5], "basalt", "strata"),
             Box("couter_r", [11.5, 27, 3.5], [16.5, 31, 4.5], "bronze"),
             Box("vambrace_r", [10.5, 22, -4], [17.5, 28, 4], "bronze", "bands"),
             Box("gauntlet_r", [10, 17, -4.5], [18, 23, 4.5], "slate", "carved"),
             Box("knuckles_r", [10, 18, -5.5], [18, 21, -4.5], "bronze_dark", "rivets")]
    plate_r = Bone("plate_r", (14, 40, 0), boxes=[
        Box("plate_r", [9, 36, -7.5], [21, 45, 7.5], "slate_dark", "carved"),
        Box("plate_tier_r", [11, 32, -7], [22, 36, 7], "slate", "strata"),
        Box("plate_rim_r", [10, 35, -8], [22, 36, 8], "bronze", "rivets"),
        Box("plate_crown_r", [11, 45, -5], [19, 47, 5], "tuff"),
    ], children=[shard("plate_spire_r", (15, 47, 0), 3, 5, (0, 0, -14), "basalt"),
                 shard("plate_spire_r2", (12.5, 46, 3), 2, 3, (10, 0, 8))])
    arm_vein = light("veins_arm_r", (14, 30, -3.8), [("vein_arm_r", [13, 29, -3.8], [14, 35, -2.8]),
                                                       ("vein_arm_r2", [14, 25, -3.8], [15, 29, -2.8]),
                                                       ("vein_arm_r3", [17.2, 30, 0], [18.2, 35, 1])])
    blade_edge = light("blade_edge", (13, 20, -28), [
        ("edge_top", [12.5, 23.5, -50], [13.5, 24.5, -9]), ("edge_bot", [12.5, 15.5, -50], [13.5, 16.5, -9]),
        ("edge_tip", [12.5, 17.5, -55], [13.5, 22.5, -54]), ("guard_gem", [12, 19, -8.6], [14, 21, -7.6])])
    weapon = Bone("weapon", (13, 20, 0), boxes=[
        # Poignée à deux mains : le poing droit au pivot (z 0), le gauche 9,5 plus loin vers le pommeau.
        Box("pommel", [11.5, 18.5, 14], [14.5, 21.5, 17], "verdigris"),
        Box("grip", [12, 19, -6], [14, 21, 14], "leather"),
        Box("guard", [11.5, 13, -8], [14.5, 27, -6], "bronze", "carved"),
        Box("guard_tip_t", [12, 27, -8.5], [14, 29, -5.5], "bronze_light"),
        Box("guard_tip_b", [12, 11, -8.5], [14, 13, -5.5], "bronze_light"),
        Box("ricasso", [12, 16.5, -12], [14, 23.5, -8], "bronze_dark", "bands"),
        Box("blade", [12.5, 16, -50], [13.5, 24, -12], "basalt", "veins"),
        Box("blade_tip", [12.5, 17, -54], [13.5, 23, -50], "slate"),
    ], children=[blade_edge])
    arm_r_bone = Bone("arm_r", (14, 40, 0), boxes=arm_r, children=[plate_r, arm_vein, weapon])
    arm_l_bone = mirror_bone(Bone("arm_r", (14, 40, 0), boxes=arm_r, children=[plate_r, arm_vein]))
    halo = Bone("halo", (0, 51, 0), children=[
        shard("mono_n", (0, 50, -3.5), 3, 6, (-14, 0, 0), "slate_dark"),
        shard("mono_ne", (3.5, 50, -2), 2, 5, (-8, 0, -18)),
        shard("mono_nw", (-3.5, 50, -2), 2, 5, (-8, 0, 18)),
        shard("mono_e", (4, 50, 2), 2, 4, (8, 0, -24), "basalt"),
        shard("mono_w", (-4, 50, 2), 2, 4, (8, 0, 24), "basalt"),
        shard("mono_s", (0, 50, 3.5), 2, 3, (16, 0, 0), "slate_dark"),
        light("halo_glow", (0, 51, 0), [("halo_gem", [-1, 51, -5.2], [1, 54, -4.2], "glow", "facets"),
                                        ("halo_spark_r", [3, 54, -3], [4, 55, -2]),
                                        ("halo_spark_l", [-4, 54, -3], [-3, 55, -2])]),
    ])
    eyes = light("eyes", (0, 46, -4.5), [("eye_r", [0.5, 46, -4.7], [3.5, 47, -3.7]),
                                         ("eye_l", [-3.5, 46, -4.7], [-0.5, 47, -3.7])])
    head = Bone("head", (0, 42, 0), boxes=[
        Box("helm", [-4.5, 42, -4.5], [4.5, 50, 4.5], "slate", "helm"),
        Box("brow", [-5, 47, -5], [5, 48, 5], "bronze", "rivets"),
        Box("crown_ring", [-5, 50, -5], [5, 52, 5], "slate_dark", "carved"),
        Box("bevor", [-4, 42, -5.5], [4, 45, -4.5], "basalt", "carved"),
        Box("nasal", [-0.5, 43, -5.5], [0.5, 48, -4.5], "bronze_light"),
        Box("cheek_r", [4, 42, -5], [5, 47, -1], "slate_dark"),
        Box("cheek_l", [-5, 42, -5], [-4, 47, -1], "slate_dark"),
    ], children=[eyes, halo])
    core = light("core", (0, 34, -7), [("core", [-2.5, 31.5, -8.6], [2.5, 36.5, -7.6], "glow_white", "facets"),
                                       ("core_ray_t", [-0.5, 36.5, -8.5], [0.5, 39.5, -7.5]),
                                       ("core_ray_b", [-0.5, 28.5, -8.5], [0.5, 31.5, -7.5]),
                                       ("core_ray_r", [2.5, 33.5, -8.5], [5.5, 34.5, -7.5]),
                                       ("core_ray_l", [-5.5, 33.5, -8.5], [-2.5, 34.5, -7.5])])
    cape = Bone("cape", (0, 42, 6), boxes=[
        Box("cape", [-9, 10, 6], [9, 42, 7], "banner_red", "heraldry"),
        Box("cape_low", [-9, 5, 6], [9, 10, 7], "banner_red", "tatter"),
        Box("cape_rag_a", [-9, 1, 6], [-5, 5, 7], "banner_red"),
        Box("cape_rag_b", [-3, 2, 6], [1, 5, 7], "banner_red"),
        Box("cape_rag_c", [3, 0, 6], [6, 5, 7], "banner_red"),
        Box("cape_rag_d", [7, 3, 6], [9, 5, 7], "banner_red"),
        Box("cape_mantle", [-9.5, 39, 5.5], [9.5, 42, 7.5], "banner_ochre", "heraldry"),
    ])
    body = Bone("body", (0, 22, 0), boxes=[
        Box("faulds", [-8, 15, -5], [8, 24, 5], "slate", "carved"),
        Box("tasset_front", [-6, 12, -5.5], [6, 17, -4.5], "slate_dark", "carved"),
        Box("belt", [-8.5, 22, -5.5], [8.5, 25, 5.5], "bronze_dark", "rivets"),
        Box("torso", [-9, 25, -6], [9, 42, 6], "basalt", "strata"),
        Box("breastplate", [-8, 26, -7], [8, 40, -6], "slate", "carved"),
        Box("chest_rim", [-6, 30, -8], [6, 38, -7], "bronze", None),
        Box("gorget", [-6, 40, -6.5], [6, 43, 6.5], "bronze", "bands"),
        Box("tabard", [-4, 6, -6], [4, 15, -5], "banner_red", "heraldry"),
        Box("tabard_rag", [-4, 3, -6], [0, 6, -5], "banner_red"),
        Box("tabard_rag_b", [1, 4, -6], [4, 6, -5], "banner_red"),
        Box("backplate", [-8, 26, 5], [8, 39, 6], "slate_dark", "carved"),
    ], children=[head, core, cape, arm_r_bone, arm_l_bone])
    return Bone("root", (0, 0, 0), children=[
        Bone("leg_r", (4.5, 22, 0), boxes=leg_r, children=[leg_vein]),
        mirror_bone(Bone("leg_r", (4.5, 22, 0), boxes=leg_r, children=[leg_vein])), body])
