"""Signature de l'acte 2 : le grand puits de mine (48 x 32 x 48).

On entre en bas (porte sud, sol 4) sur un palier taillé au bord du vide ; une rampe à garde-corps monte le long des
parois ouest puis nord en un demi-tour (sol 4 -> 20) jusqu'au pont de treuil et à la porte haute nord. À mi-hauteur,
une passerelle suspendue à des chaînes traverse le vide vers un éperon de roche où se dresse la stèle du fragment 2.
Le fond du puits est un puisard d'eau noire éclairé d'ambre par en dessous ; la chute est rendue impossible par des
garde-corps sur tout bord de vide (et l'eau amortirait). Charpente de plafond, cages pendues, étais géants, treuil.
"""
from .analysis import finish
from .common import ambush
from .kitb import beam, cage, corbels, guard, ramp, timber
from .lib import *  # noqa: F401,F403
from .lib import _mix

X0, X1, Z0, Z1 = 4, 43, 4, 43   # intérieur du puits
TOP = 29                        # dernier bloc d'air sous la voûte
BEAM_Y = 28


def _walls_relief(p, surf):
    """Parois en relief : bosses de roche seedées loin des passages, bandeaux de boisage."""
    def clear(x, y, z):
        for (sx, sz), lv in surf.items():
            if abs(sx - x) <= 2 and abs(sz - z) <= 2 and lv - 3 <= y <= lv + 5:
                return False
        return True
    for y in range(2, TOP + 1):
        for x in range(X0, X1 + 1):
            for z in range(Z0, Z1 + 1):
                if not (x in (X0, X1) or z in (Z0, Z1)) or not p.is_air(x, y, z):
                    continue
                if p.near_door(x, z, 2) or not clear(x, y, z):
                    continue
                n = p.noise(x, y, z, 4, 41)
                if n > 0.58:
                    p.set(x, y, z, mine_rock(p, x, y, z))
                    ix = x + (1 if x == X0 else -1 if x == X1 else 0)
                    iz = z + (1 if z == Z0 else -1 if z == Z1 else 0)
                    if n > 0.74 and p.is_air(ix, y, iz) and clear(ix, y, iz):
                        p.set(ix, y, iz, mine_rock(p, ix, y, iz))


def great_shaft(make_piece):
    p = make_piece("great_shaft", kind="room", slot="signature", size=(3, 2, 3), directed=True, max_count=1)
    p.solid(mine_rock)
    p.carve(rect(X0, X1, Z0, Z1), 1, TOP)
    p.skin(skin_mine)
    p.exit("south", (1, 0, 2), depth=4)
    p.exit("north", (1, 1, 0), depth=4)
    lo_y, hi_y = FLOOR, FLOOR + CELL

    # -- puisard : eau noire sur un fond de roche semé de lueurs ambrées
    for x, z in rect(X0, X1, Z0, Z1):
        p.set(x, 0, z, AMBER_DENSE if _mix(p.seed, x, z, 3) < 0.06 else (AMBER if _mix(p.seed, x, z, 4) < 0.05
                                                                     else mine_rock(p, x, 0, z)))
        p.set(x, 1, z, WATER)

    surf = {}
    # -- palier d'entrée (plinthe de roche jusqu'au fond, rive en boisage)
    landing = rect(13, 34, 36, Z1)
    for x, z in landing:
        for y in range(1, lo_y):
            p.set(x, y, z, log("dark_oak", "x", False) if z == 36 and y in (2, 3) else mine_rock(p, x, y, z))
        p.set(x, lo_y, z, TUFF_BRICKS_CHISELED if z == 36 else worn_floor(p, x, z))
        surf[(x, z)] = lo_y
    for x, z in rect(21, 26, 37, Z1):  # allée d'honneur depuis la porte
        p.set(x, lo_y, z, CU_OXIDIZED if x in (21, 26) else (BRONZE if (x + z) % 4 == 0 else TUFF_BRICKS))

    # -- rampe : sud (vers l'ouest), paroi ouest (vers le nord), paroi nord (vers l'est)
    path = [(x, 42) for x in range(12, 5, -1)] + [(5, 42)] + [(5, z) for z in range(41, 5, -1)] + [(5, 5)] + \
           [(x, 5) for x in range(6, 17)]
    band = rect(X0, 12, 41, Z1) | rect(X0, 6, 5, Z1) | rect(X0, 16, Z0, 6)
    rsurf = ramp(p, path, band, lo_y, CELL, material="deepslate_tile", flat=DEEP_TILES, fill=COBBLED, thick=2)
    surf.update(rsurf)
    corbels(p, rsurf, every=6)

    # -- pont du treuil, porte haute
    deck = rect(17, X1, Z0, 8)
    for x, z in deck:
        p.set(x, hi_y, z, SPRUCE_PLANKS if (x // 2 + z) % 3 else DARK_PLANKS)
        p.set(x, hi_y - 1, z, log("dark_oak", "x", False) if z in (Z0, 8) else TUFF_BRICKS)
        surf[(x, z)] = hi_y
    for x, z in rect(21, 26, Z0, 6):
        p.set(x, hi_y, z, TUFF_BRICKS_CHISELED if x in (21, 26) else TUFF_POL)
    for x0 in (19, 30, 41):  # chevalets du pont : étais jusqu'au fond
        timber(p, x0, 7, 1, hi_y - 2, size=2)

    # -- passerelle suspendue vers l'éperon de la stèle (niveau 12, là où passe la rampe)
    mid = FLOOR + 8
    zc = min((z for (x, z), lv in rsurf.items() if x == 6 and lv == mid), key=lambda z: abs(z - 21))
    bz = (zc - 1, zc, zc + 1)
    for x in range(7, 35):
        for z in bz:
            p.set(x, mid, z, (SPRUCE_PLANKS if (x + z) % 2 else DARK_PLANKS) if z == zc else SPRUCE_PLANKS)
            surf[(x, z)] = mid
        p.set(x, mid - 1, zc - 1, log("dark_oak", "x", False))
        p.set(x, mid - 1, zc + 1, log("dark_oak", "x", False))
        if x % 4 == 0:
            p.set(x, mid - 1, zc, log("dark_oak", "z", False))
    spur = rect(35, X1, zc - 5, zc + 5)
    for x, z in spur:
        for y in range(1, mid):
            p.set(x, y, z, mine_rock(p, x, y, z))
        p.set(x, mid, z, worn_floor(p, x, z))
        surf[(x, z)] = mid
    for x, z in rect(35, 36, zc - 1, zc + 1):
        p.set(x, mid, z, TUFF_BRICKS)

    # -- garde-corps partout où l'on marche au bord du vide
    guard(p, surf, rail=wall("cobbled_deepslate"), base_state=TUFF_BRICKS, post=log("dark_oak", "y", False), every=6)

    # -- charpente de plafond : poutres maîtresses, suspentes de la passerelle, cages
    for z in (12, zc - 2, zc + 2, 29):
        beam(p, (X0, z), (X1, z), BEAM_Y)
    for x in (14, 33):
        beam(p, (x, Z0), (x, Z1), BEAM_Y - 1)
    for x in range(10, 35, 6):
        for z in (zc - 2, zc + 2):
            p.set(x, mid + 1, z, log("dark_oak", "y", False))
            p.set(x, mid + 2, z, log("dark_oak", "y", False))
            p.set(x, mid + 3, z, LANTERN_STAND)
            for y in range(mid + 4, BEAM_Y):
                if y != BEAM_Y - 1 or x not in (14, 33):
                    p.set(x, y, z, CHAIN)
    cage(p, 33, 11, 13, BEAM_Y)          # cage remontée, près du pont du treuil
    cage(p, 15, 28, 4, BEAM_Y)           # cage descendue au ras de l'eau
    for x0, z0 in ((9, 10), (9, 32), (37, 31)):  # étais géants dans le vide
        timber(p, x0, z0, 1, BEAM_Y - 1)
    for y in (10, 18):
        beam(p, (11, 32), (36, 32), y)
    beam(p, (10, 12), (10, 31), 7)

    # -- treuil sur le pont : bâtis, tambour, chaîne qui file vers la poulie et la cage
    for x in (31, 37):
        for y in range(hi_y + 1, hi_y + 5):
            p.set(x, y, 6, BASALT_POL if y < hi_y + 4 else CU_CHISELED_OX)
    for x in range(32, 37):
        p.set(x, hi_y + 3, 6, log("dark_oak", "x", False) if x in (32, 36) else CU_WEATHERED)
    p.set(34, hi_y + 4, 6, CHAIN)
    for y in range(hi_y + 5, BEAM_Y):
        p.set(34, y, 6, CHAIN)
    p.set(34, BEAM_Y, 6, BRONZE_CHISELED)
    for z in range(7, 12):
        p.set(34, BEAM_Y, z, chain("z"))
    p.set(34, BEAM_Y, 6, BRONZE_CHISELED)
    for x, z in ((30, 5), (38, 5)):
        p.set(x, hi_y + 1, z, BARREL)

    # -- stèle du fragment 2 sur l'éperon, face au vide et à la passerelle
    for x, z in rect(39, 42, zc - 2, zc + 2):
        edge = x == 39 or z in (zc - 2, zc + 2)
        p.set(x, mid + 1, z, stairs("polished_tuff", "east") if x == 39 and not z in (zc - 2, zc + 2)
              else (TUFF_BRICKS_CHISELED if edge else TUFF_POL))
    fragment(p, "fragment_2", 2, 41, mid + 2, zc, "west")
    for z in (zc - 3, zc + 3):
        brazier(p, 41, mid + 1, z, "lava")
    p.set(43, mid + 1, zc, BASALT_POL)

    # -- lumière : appliques le long de la rampe, braseros du palier, lanternes pendues sous la charpente
    for (x, z), lv in sorted(rsurf.items()):
        if x == X0 and z % 5 == 2:
            niche_lamp(p, X0 - 1, lv + 2, z, (1, 0))
        if z == Z0 and x % 5 == 2 and x > X0:
            niche_lamp(p, x, lv + 2, Z0 - 1, (0, 1))
        if z == Z1 and x % 4 == 0:
            niche_lamp(p, x, lv + 2, Z1 + 1, (0, -1))
    for x in (14, 33):
        brazier(p, x, lo_y + 1, 38)
    for x in (16, 31):
        p.set(x, lo_y + 1, Z1, TUFF_BRICKS_CHISELED)
        p.set(x, lo_y + 2, Z1, LANTERN_STAND)
    for x, z, ln in ((20, 12, 6), (26, 29, 9), (25, zc - 2, 4), (40, 29, 10), (8, 12, 7), (19, 29, 12)):
        if p.is_air(x, BEAM_Y - 1, z):
            hang(p, x, z, BEAM_Y, ln)

    # -- parois : relief, filons ambrés qui pulsent, chaînes géantes dans le vide
    _walls_relief(p, surf)
    veins = [(X1 + 1, 8, 14, (-1, 0, 0)), (X1 + 1, 18, 30, (-1, 0, 0)), (X1 + 1, 24, 10, (-1, 0, 0)),
             (20, 6, Z0 - 1, (0, 0, 1)), (12, 12, Z0 - 1, (0, 0, 1)), (X0 - 1, 25, 20, (1, 0, 0)),
             (30, 14, Z1 + 1, (0, 0, -1)), (14, 22, Z1 + 1, (0, 0, -1)), (X1 + 1, 4, 30, (-1, 0, 0))]
    for i, (x, y, z, n) in enumerate(veins):
        cells = vein_line(p, x, y, z, n, length=10, seed=20 + i)
        if cells:
            vein(p, f"shaft_vein_{i}", cells, n, scale=1.5 + (i % 3) * 0.25, variant=i % 4)
    for i, (x, z, ln) in enumerate(((20, 26, 22), (27, 24, 18), (24, 31, 24), (17, 15, 20), (30, 16, 14),
                                    (12, 26, 23))):
        chain_decor(p, f"shaft_chain_{i}", x, BEAM_Y - 1, z, ln, scale=2.0 if i < 3 else 1.5)
    for x in (18, 29):
        banner_decor(p, f"shaft_banner_{x}", x, hi_y + 7, Z0, "south", length=4, variant=2, scale=1.5)
    zone_decor(p, "shaft_dust", "embers", (12, 3, 12), (34, 18, 33), 1.5)
    zone_decor(p, "shaft_mist", "mist", (X0, 2, Z0), (X1, 4, 34), 2.0)

    # -- combat : molosses sur le palier et piquiers sur la passerelle ; puis golem au pont du treuil
    zone(p, "shaft_entry", (19, lo_y + 1, 39), (28, lo_y + 1, Z1), ["shaft_wave"])
    ambush(p, "shaft_wave", [(16, lo_y + 1, 39), (30, lo_y + 1, 39), (23, lo_y + 1, 37), (14, mid + 1, zc),
                             (26, mid + 1, zc)], [("hound", 3, 1), ("pikeman", 2, 1)], trigger="linked",
           extra_links=["shaft_wave_2"])
    up = sorted(((lv, c) for c, lv in rsurf.items() if c[0] == 5 and lv >= FLOOR + 13 and p.is_air(5, lv + 1, c[1])
                 and "stairs" not in (p.get(5, lv, c[1]) or "")), reverse=True)
    pike = (5, up[0][0] + 1, up[0][1][1]) if up else (5, mid + 1, zc - 4)
    ambush(p, "shaft_wave_2", [(26, hi_y + 1, 6), (22, hi_y + 1, 7), pike, (40, mid + 1, zc + 4)],
           [("golem", 1, 1), ("pikeman", 2, 1), ("squire", 1, 1)], trigger="linked")
    collapse(p, "shaft_collapse", (17, 13, 20), (22, 15, 22), radius=4, clear_seconds=30)
    return finish(p)
