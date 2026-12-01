"""Formes des coffres de donjon « Magie et mécanique » (lu par generate_chest_models.py).

Coordonnées Blockbench : pixels, y vers le haut, bas du coffre en y = 0, centre en (0, 0, 0), serrure vers le nord -z.
Un coffre : socle, corps (âme, rebord autour du fond lumineux, montants d'angle, bandes, sangles), plaque de serrure
mécanique (cadran à trou de serrure et deux engrenages qui tournent), couvercle bombé en gradins (base, deux étages,
lèvre, arceaux) qui pivote sur son arête arrière, deux loquets portés par le couvercle, une gemme sur le devant du
couvercle, et selon l'allure : cristaux de crête et d'angle, engrenages de flanc, couronne, runes. Os lus par
client/chest/ChestModel :
  root, body, lid, lock_dial, lock_gear_r, lock_gear_l, latch_r, latch_l, inner (lumineux, fond du coffre),
  gem (lumineux), coin et fly_gear (pièces volantes de l'ouverture, cachées au repos) ; facultatifs : side_gear_r,
  side_gear_l, back_gear (tournent), crest (lumineux).
"""
from model_parts import Bone, Box, crystal, gear, glow_bone, mirror

# Allures : demi-largeur, demi-profondeur, hauteur du corps, matières (âme, garniture, couvercle, serrure), lueur.
SPECS = {
    "common": dict(hx=7, hz=6, h=10, core="wood", core_deco="planks", trim="iron", trim_deco="rivets",
                   lid="wood", lid_deco="planks", lock="brass", strap="iron", glow="glow_amber", gem="glow_amber"),
    "rare": dict(hx=7, hz=6, h=10, core="wood", core_deco="planks", trim="brass", trim_deco="rivets",
                 lid="copper", lid_deco="panel", lock="brass", strap="brass", glow="glow_blue", gem="glow_blue"),
    "epic": dict(hx=8, hz=6, h=10, core="ink_light", core_deco="runes", trim="steel_dark", trim_deco="rivets",
                 lid="steel_dark", lid_deco="panel", lock="steel", strap="iron", glow="glow_violet",
                 gem="glow_violet"),
    "legendary": dict(hx=8, hz=7, h=11, core="gold", core_deco="panel", trim="steel_dark", trim_deco="rivets",
                      band="gold", lid="gold", lid_deco="filigree", lock="gold", strap="brass", glow="glow_gold",
                      gem="glow_white"),
    "boss": dict(hx=12, hz=9, h=14, core="steel_dark", core_deco="plates", trim="gold", trim_deco="rivets",
                 lid="gold", lid_deco="filigree", lock="gold", strap="brass", glow="glow_gold", gem="glow_white"),
}


def body(p):
    hx, hz, h, trim, td = p["hx"], p["hz"], p["h"], p["trim"], p["trim_deco"]
    band = p.get("band", trim)
    out = [
        Box("plinth", [-hx - 1, 0, -hz - 1], [hx + 1, 1, hz + 1], trim, "plates"),
        Box("core", [-hx + 1, 1, -hz + 1], [hx - 1, h - 3, hz - 1], p["core"], p["core_deco"]),
        Box("rim_f", [-hx + 1, h - 3, -hz + 1], [hx - 1, h, -hz + 2], p["core"], p["core_deco"]),
        Box("rim_b", [-hx + 1, h - 3, hz - 2], [hx - 1, h, hz - 1], p["core"], p["core_deco"]),
        Box("rim_r", [hx - 2, h - 3, -hz + 2], [hx - 1, h, hz - 2], p["core"]),
        Box("rim_l", [-hx + 1, h - 3, -hz + 2], [-hx + 2, h, hz - 2], p["core"]),
        # bandes hautes et basses, devant et derrière, puis flancs
        Box("band_top_f", [-hx + 2, h - 2, -hz], [hx - 2, h - 1, -hz + 1], band, "bands"),
        Box("band_low_f", [-hx + 2, 1, -hz], [hx - 2, 2, -hz + 1], band, "bands"),
        Box("band_top_b", [-hx + 2, h - 2, hz - 1], [hx - 2, h - 1, hz], band, "bands"),
        Box("band_low_b", [-hx + 2, 1, hz - 1], [hx - 2, 2, hz], band, "bands"),
        Box("band_top_r", [hx - 1, h - 2, -hz + 2], [hx, h - 1, hz - 2], band, "bands"),
        Box("band_low_r", [hx - 1, 1, -hz + 2], [hx, 2, hz - 2], band, "bands"),
        # plaque de serrure
        Box("lock_plate", [-4, h - 6, -hz - 1], [4, h, -hz], p["lock"], "rivets"),
    ]
    out += mirror([b for b in out if b.name in ("band_top_r", "band_low_r")])
    # montants d'angle (saillants d'un pixel), sabots au pied
    for i, (sx, sz) in enumerate(((1, 1), (-1, 1), (1, -1), (-1, -1))):
        x0 = hx - 2 if sx > 0 else -hx
        z0 = hz - 2 if sz > 0 else -hz
        out.append(Box(f"post_{i}", [x0, 1, z0], [x0 + 2, h, z0 + 2], trim, td))
        fx = hx - 2 if sx > 0 else -hx - 1
        fz = hz - 2 if sz > 0 else -hz - 1
        out.append(Box(f"foot_{i}", [fx, 0, fz], [fx + 3, 2, fz + 3], p["strap"], "rivets"))
    # sangles verticales du devant, de part et d'autre de la serrure
    s = hx - 4
    out.append(Box("strap_r", [s - 1, 2, -hz], [s + 1, h - 2, -hz + 1], p["strap"], "rivets"))
    out += mirror([out[-1]])
    if hx >= 10:
        out.append(Box("panel_f", [-3, 3, -hz], [3, h - 7, -hz + 1], p["lock"], "gauge"))
    return Bone("body", (0, 0, 0), boxes=out)


def lock(p):
    """Cadran à trou de serrure (tourne au déverrouillage) et ses deux engrenages."""
    hz, h = p["hz"], p["h"]
    big = p["hx"] >= 10
    r = 2
    dial = Bone("lock_dial", (0, h - 3, -hz - 1), boxes=[
        Box("dial", [-1.5, h - 4.5, -hz - 2], [1.5, h - 1.5, -hz - 1], p["lock"], "keyhole")],
        children=[glow_bone("dial_glow", (0, h - 3, -hz - 1),
                            [("keyhole_light", [-0.5, h - 3.5, -hz - 2.5], [0.5, h - 2.5, -hz - 1.5], p["gem"])])])
    gy = h - 4.5 if not big else h - 5
    gr = gear("lock_gear_r", (3.5, gy, -hz - 2), r, 1, "xy", "brass", "copper_dark", hub="brass")
    gl = gear("lock_gear_l", (-3.5, gy, -hz - 2), r, 1, "xy", "brass", "copper_dark", hub="brass")
    return [dial, gr, gl]


def lid(p, name):
    hx, hz, h = p["hx"], p["hz"], p["h"]
    m, d, trim = p["lid"], p["lid_deco"], p["strap"]
    boxes = [
        Box("lid_base", [-hx, h, -hz], [hx, h + 2, hz], m, d),
        Box("lid_lip", [-hx, h, -hz - 1], [hx, h + 1, -hz], trim, "rivets"),
        Box("lid_lip_b", [-hx, h, hz], [hx, h + 1, hz + 1], trim),
        Box("dome_1", [-hx, h + 2, -hz + 2], [hx, h + 4, hz - 2], m, d),
        Box("dome_2", [-hx, h + 4, -hz + 4], [hx, h + 5, hz - 4], m, d),
        Box("gem_seat", [-2, h, -hz - 1.5], [2, h + 3, -hz - 0.5], p["lock"], "rivets"),
    ]
    s = hx - 4
    for i, x in enumerate((s, -s)):
        boxes += [Box(f"arch_{i}_a", [x - 1, h, -hz - 0.5], [x + 1, h + 3, hz + 0.5], trim, "rivets"),
                  Box(f"arch_{i}_b", [x - 1, h + 2, -hz + 1.5], [x + 1, h + 5, hz - 1.5], trim),
                  Box(f"arch_{i}_c", [x - 1, h + 4, -hz + 3.5], [x + 1, h + 6, hz - 3.5], trim)]
    # bords du dôme : flancs en garniture
    boxes.append(Box("cap_r", [hx, h, -hz + 1], [hx + 1, h + 3, hz - 1], trim, "rivets"))
    boxes.append(Box("cap_r2", [hx, h + 3, -hz + 3], [hx + 1, h + 5, hz - 3], trim))
    boxes += mirror([b for b in boxes if b.name in ("cap_r", "cap_r2")])
    gem = glow_bone("gem", (0, h + 1.5, -hz - 1), [("gem_core", [-1, h + 0.5, -hz - 2], [1, h + 2.5, -hz - 1],
                                                     p["gem"], "facets")])
    latches = []
    for side, x in (("r", 3), ("l", -3)):
        latches.append(Bone(f"latch_{side}", (x, h + 1, -hz - 1.5), boxes=[
            Box(f"hasp_{side}", [x - 1, h - 2, -hz - 2], [x + 1, h + 1, -hz - 1], "steel", "rivets")]))
    children = [gem] + latches
    children += extras(p, name)
    return Bone("lid", (0, h, hz), boxes=boxes, children=children)


def extras(p, name):
    """Cristaux, couronne et runes portés par le couvercle selon l'allure."""
    hx, hz, h = p["hx"], p["hz"], p["h"]
    top = h + 5
    out = []
    if name == "rare":
        out.append(crystal("crest", (0, top, 0), 4, 2, p["glow"]))
        out.append(Bone("crest_seat", (0, top, 0), boxes=[Box("crest_ring", [-2, top, -2], [2, top + 1, 2], "brass",
                                                                "teeth")]))
    elif name == "epic":
        out.append(crystal("crest", (0, top, 0), 5, 2, p["glow"]))
        out.append(crystal("spike_r", (hx - 1, h + 3, hz - 2), 4, 1, p["glow"], 30))
        out.append(crystal("spike_l", (-hx + 1, h + 3, hz - 2), 4, 1, p["glow"], 60))
        out.append(glow_bone("runes", (0, h, -hz), [
            ("rune_r", [3, h + 1, -hz - 0.5], [hx - 1, h + 2, -hz + 0.5], p["glow"]),
            ("rune_l", [-hx + 1, h + 1, -hz - 0.5], [-3, h + 2, -hz + 0.5], p["glow"]),
            ("rune_t", [-hx + 2, h + 3.5, -hz + 1.5], [hx - 2, h + 4.5, -hz + 2.5], p["glow"])]))
        out.append(Bone("crest_seat", (0, top, 0), boxes=[Box("crest_ring", [-2, top, -2], [2, top + 1, 2],
                                                                "steel_dark", "rivets")]))
    elif name in ("legendary", "boss"):
        w = 3 if name == "boss" else 2
        out.append(crystal("crest", (0, top + 1, 0), 7 if name == "boss" else 5, w, p["gem"]))
        crown = [Box("crown_base", [-3, top, -3], [3, top + 1, 3], "gold", "teeth")]
        for i, (x, z) in enumerate(((-3, -3), (2, -3), (-3, 2), (2, 2))):
            crown.append(Box(f"crown_tooth_{i}", [x, top + 1, z], [x + 1, top + 3, z + 1], "gold"))
        out.append(Bone("crest_seat", (0, top, 0), boxes=crown))
        if name == "boss":
            out.append(crystal("spike_r", (hx - 2, h + 3, 0), 5, 2, p["glow"], 30))
            out.append(crystal("spike_l", (-hx + 2, h + 3, 0), 5, 2, p["glow"], 60))
    return out


def side_gears(p, radius):
    hx, h = p["hx"], p["h"]
    cy = h / 2 + 0.5
    out = [gear("side_gear_r", (hx + 0, cy, 0), radius, 1, "zy", "brass", "copper_dark", hub="gold",
                hub_glow=p["glow"]),
           gear("side_gear_l", (-hx - 1, cy, 0), radius, 1, "zy", "brass", "copper_dark", hub="gold",
                hub_glow=p["glow"])]
    return out


def flyers():
    """Pièce d'or et petit engrenage projetés à l'ouverture (dessinés à part, cachés au repos)."""
    coin = Bone("coin", (0, 0, 0), boxes=[Box("coin_disc", [-1.5, -1.5, -0.5], [1.5, 1.5, 0.5], "gold", "coin")])
    cog = gear("fly_gear", (0, 0, -0.5), 1.5, 1, "xy", "brass", "copper_dark")
    return [coin, cog]


def chest(name):
    p = SPECS[name]
    children = [body(p)] + lock(p) + [lid(p, name),
                                      glow_bone("inner", (0, p["h"] - 3, 0), [
                                          ("inner_light", [-p["hx"] + 2, p["h"] - 3, -p["hz"] + 2],
                                           [p["hx"] - 2, p["h"] - 2, p["hz"] - 2], p["glow"])])]
    if name == "legendary":
        children += side_gears(p, 3)
    elif name == "boss":
        children += side_gears(p, 4)
        h = p["h"]
        children.append(gear("back_gear", (0, h / 2 + 1, p["hz"] + 1), 5, 1, "xy", "brass", "copper_dark",
                             hub="gold", hub_glow=p["glow"]))
    children += flyers()
    return Bone("root", (0, 0, 0), children=children)
