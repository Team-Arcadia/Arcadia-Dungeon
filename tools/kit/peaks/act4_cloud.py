"""Acte 4, signature : la grande corniche des nuages (`cloud_ledge`, 3 x 2 x 2, 48 x 32 x 32).

Esplanade taillée dans la falaise et ouverte à l'ouest sur la mer de nuages : colonnade de piliers carrés gravés
sous une architrave (brisée au sud), chevaliers sur piédestaux face au vide, belvédère en encorbellement où se dresse
la stèle du fragment 4 ; falaise irrégulière au nord et à l'est (strates, alcôves, saillies, filons ambrés, neige) ;
grand escalier axial de 12 de large à balustrades qui monte dans une entaille de la falaise vers la porte haute ;
grands braseros dans le vent, bannières déchirées sous l'architrave, brume en nappes. Deux vagues : piquiers et
molosses sur l'esplanade, puis le golem lanceur de rochers sur le palier haut avec deux molosses.
"""
from .analysis import finish
from .ascent_lib import (big_brazier, bracket_banner, drop, flight, ice, outcrops, roughen, safe_parapet,
                         snow_cover)
from .common import ambush
from .lib import *  # noqa: F401,F403
from .lib import _mix

PILLARS = ((11, 12), (17, 18), (23, 24), (29, 30))
STAIR = (18, 29)


def _front_north(p, x):
    return 10 + int(p.noise(x, 0, 0, 4, 71) * 3)


def _front_east(p, z):
    return 39 + int(p.noise(0, 0, z, 4, 73) * 3)


def cloud_ledge():
    p = Piece("cloud_ledge", "room", "combat", act="ascent", slot="signature", style="ledge", directed=True,
              max_count=1, size=(3, 2, 2))
    p.solid()
    top = p.h - 2
    sx0, sx1 = STAIR
    # -- volumes : esplanade, vide, entaille de l'escalier, crête irrégulière de la falaise
    esplanade = set()
    for x in range(8, 47):
        for z in range(1, 31):
            if x >= _front_east(p, z):
                continue
            if x < sx0 - 1 or x > sx1 + 1:
                if z < _front_north(p, x):
                    continue
            elif z < 7:
                continue
            esplanade.add((x, z))
    void = rect(1, 6, 11, 30)
    balcony = rect(2, 6, 19, 22)
    balcony_rail = {(1, z) for z in range(18, 24)} | {(x, z) for x in range(1, 7) for z in (18, 23)}
    void -= balcony | balcony_rail
    edge = {(7, z) for z in range(11, 31)}
    for x, z in sorted(esplanade | balcony | balcony_rail | edge):
        for y in range(FLOOR + 1, top + 1):
            p.set(x, y, z, AIR)
        p.set(x, p.h - 1, z, BARRIER)
    canyon = rect(sx0 - 1, sx1 + 1, 1, 6)
    for x, z in sorted(canyon):
        for y in range(FLOOR + CELL + 1, top + 1):
            p.set(x, y, z, AIR)
        p.set(x, p.h - 1, z, BARRIER)
    drop(p, void)
    for x in range(1, 47):  # crête de la falaise : dents et cassures sous le ciel
        for z in range(1, 31):
            if (x, z) in esplanade or (x, z) in void or (x, z) in canyon or p.get(x, top, z) == AIR:
                continue
            crest = top - int(p.noise(x, 0, z, 5, 75) * 9) - (3 if (x + z) % 11 == 0 else 0)
            for y in range(crest, top + 1):
                p.set(x, y, z, AIR)
            p.set(x, p.h - 1, z, BARRIER)
    ring = [(x, 0) for x in range(48) if not 16 <= x <= 31] + [(x, 31) for x in range(48)] +         [(47, z) for z in range(32)] + [(0, z) for z in range(11)]
    for x, z in ring:  # bord de la pièce : même crête, fermée par des barrières (la vue passe au-dessus)
        crest = top - int(p.noise(x, 0, z, 5, 75) * 9) - (3 if (x + z) % 11 == 0 else 0)
        for y in range(crest, p.h):
            p.set(x, y, z, BARRIER)
    p.open_sky = True
    p.fill(0, 0, 11, 0, p.h - 1, 30, BARRIER)
    p.floor(esplanade | balcony | edge, FLOOR, _paving)
    p.skin(skin_rock)
    p.exit("south", (1, 0, 1), depth=1)
    p.exit("north", (1, 1, 0), depth=1)
    roughen(p, (9, FLOOR + 3, 1, 46, top, 30), FLOOR + 3, salt=81)
    roughen(p, (1, 1, 1, 46, FLOOR, 30), 1, passes=1, salt=83)
    outcrops(p, (9, FLOOR + 8, 1, 46, top - 1, 30), FLOOR + 8, salt=85, thr=0.72)
    p.skin(skin_rock)
    _runner(p)
    _colonnade(p)
    _balcony(p)
    steps = _grand_stair(p)
    _fires_and_banners(p)
    ice(p, (9, FLOOR + 2, 1, 46, top, 30), chance=0.025, salt=87)
    snow_cover(p, (1, FLOOR + 2, 1, 46, top, 30), chance=0.65, salt=88, blocks=0.3)
    for x, z in sorted(esplanade):  # congères au pied des falaises, poudre près du vide
        r = _mix(p.seed, x, z, 90)
        foot = x >= _front_east(p, z) - 2 or (z <= _front_north(p, x) + 1 and not sx0 - 1 <= x <= sx1 + 1)
        if p.get(x, FLOOR + 1, z) == AIR and not p.near_door(x, z, 1) and (
                (foot and r < 0.55) or (x <= 10 and r < 0.35)):
            p.set(x, FLOOR + 1, z, SNOW_LAYER)
    zone_decor(p, "void_mist", "mist", (1, 1, 11), (6, FLOOR + 2, 30), 3.0)
    zone_decor(p, "edge_mist", "mist", (8, FLOOR + 1, 12), (13, FLOOR + 2, 30), 2.0)
    zone_decor(p, "stair_mist", "mist", (sx0, FLOOR + 1, 22), (sx1, FLOOR + 2, 29), 1.5)
    ambush(p, "cloud_wave", [(12, FLOOR + 1, 21), (35, FLOOR + 1, 21), (23, FLOOR + 1, 27), (27, FLOOR + 1, 25)],
           [("pikeman", 2, 1), ("hound", 2, 1)], extra_links=["cloud_wave_2"])
    ambush(p, "cloud_wave_2", [(21, FLOOR + CELL + 1, 3), (26, FLOOR + CELL + 1, 3), (14, FLOOR + 1, 13)],
           [("golem", 1, 1), ("hound", 2, 1)], trigger="linked")
    return finish(p)


def _paving(p, x, z):
    """Dallage de l'esplanade : trame de bandes ciselées tous les 6, dalles de tuf usées entre elles."""
    gx, gz = (x - 2) % 6 == 0, (z - 2) % 6 == 0
    if gx and gz:
        return AMBER_DENSE
    if gx or gz:
        return TUFF_BRICKS_CHISELED if _mix(p.seed, x, z, 91) < 0.85 else DEEP_TILES_CRACKED
    return worn_floor(p, x, z)


def _runner(p):
    """Allée d'honneur de la porte sud au pied de l'escalier, bordée de cuivre oxydé, médaillon gravé au centre."""
    for x in range(20, 28):
        for z in range(22, 31):
            if p.near_door(x, z, 0):
                continue
            border = x in (20, 27)
            st = CU_OXIDIZED if border else (BRONZE if (x + z) % 4 == 0 else TUFF_BRICKS_CHISELED)
            if (x - 2) % 6 == 0 and (z - 2) % 6 == 0:
                st = AMBER_DENSE
            p.set(x, FLOOR, z, st)
    for x in range(21, 27):  # médaillon : rose de cuivre et cœur ambré
        for z in range(24, 30):
            d = abs(x - 23.5) + abs(z - 26.5)
            if d < 1.5:
                p.set(x, FLOOR, z, AMBER_DENSE)
            elif d < 2.5:
                p.set(x, FLOOR, z, BRONZE_CHISELED)
            elif d < 3.5:
                p.set(x, FLOOR, z, CU_CHISELED_OX)


def _colonnade(p):
    """Piliers carrés gravés 2 x 2 au bord du vide, parapet entre eux, architrave au nord (brisée au sud),
    chevaliers sur piédestaux face au vide."""
    tops = {(11, 12): FLOOR + 15, (17, 18): FLOOR + 15, (23, 24): FLOOR + 15, (29, 30): FLOOR + 7}
    for (z0, z1), y1 in tops.items():
        pillar(p, 7, z0, 2, FLOOR + 1, y1, band=4)
        for z in (z0, z1):
            for y in range(1, FLOOR + 1):
                p.set(7, y, z, TUFF_BRICKS if y % 4 else TUFF_BRICKS_CHISELED)
                p.set(8, y, z, TUFF_BRICKS if y % 4 else TUFF_BRICKS_CHISELED)
    for z in (29, 30):  # pilier rompu : dents et éclats au pied
        p.set(7, FLOOR + 8, z, TUFF_BRICKS if z == 29 else AIR)
    for x, z, h in ((9, 28, 1), (10, 29, 1), (9, 30, 2), (11, 30, 1)):
        for y in range(FLOOR + 1, FLOOR + 1 + h):
            p.set(x, y, z, COBBLED if y == FLOOR + 1 else TUFF_BRICKS)
    p.set(10, FLOOR + 1, 30, slab("tuff_brick"))
    for z in range(11, 27):  # architrave
        for x in (7, 8):
            if z <= 24 or (x == 7 and z == 25):
                p.set(x, FLOOR + 16, z, TUFF_BRICKS_CHISELED if z % 6 == 5 else TUFF_POL)
                p.set(x, FLOOR + 17, z, TUFF_BRICKS)
        if z <= 24:
            p.set(9, FLOOR + 16, z, stairs("tuff_brick", "west", "top"))
            p.set(6, FLOOR + 16, z, stairs("tuff_brick", "east", "top"))
            p.set(8 if z % 2 else 7, FLOOR + 18, z, wall("tuff_brick"))
    rail = {(7, z) for z in range(13, 29) if not any(a <= z <= b for a, b in PILLARS)} - {(7, z) for z in range(19, 23)}
    safe_parapet(p, rail, FLOOR + 1, broken=0.2, salt=93, post_every=0)
    for x, z in rail:
        p.set(x, FLOOR, z, TUFF_BRICKS)
    for z in (14, 26):  # chevaliers sur piédestaux, face au vide
        for x in range(3, 6):
            for zz in range(z - 1, z + 2):
                for y in range(1, FLOOR + 1):
                    p.set(x, y, zz, TUFF_BRICKS if (y + x + zz) % 5 else TUFF_BRICKS_CHISELED)
        statue(p, 4, FLOOR + 1, z, "west")
    for i, z in enumerate((14, 20, 26)):
        bracket_banner(p, f"colonnade_banner_{i}", 8, FLOOR + 14, z, "east", length=7, variant=(4, 1, 5)[i],
                       scale=1.5 if i == 1 else 1.0)


def _balcony(p):
    """Belvédère en encorbellement sur le vide : parapet, estrade et stèle du fragment 4, lanternes sur plots."""
    for x in range(2, 7):
        for z in range(19, 23):
            p.set(x, FLOOR, z, TUFF_BRICKS_CHISELED if (x + z) % 2 else TUFF_POL)
    for x in range(1, 7):  # encorbellement
        for z in range(18, 24):
            depth = {1: 1, 2: 1, 3: 2, 4: 2, 5: 3, 6: 3}[x]
            for y in range(FLOOR - depth, FLOOR):
                p.set(x, y, z, TUFF_BRICKS)
            p.set(x, FLOOR - depth - 1, z, stairs("tuff_brick", "east", "top"))
    for x, z in sorted({(1, z) for z in range(18, 24)} | {(x, z) for x in range(1, 7) for z in (18, 23)}):
        p.set(x, FLOOR, z, TUFF_BRICKS)
    safe_parapet(p, {(1, z) for z in range(18, 24)} | {(x, z) for x in range(2, 7) for z in (18, 23)}, FLOOR + 1,
                 post_every=3)
    for x in range(2, 5):
        for z in range(19, 22):
            p.set(x, FLOOR + 1, z, TUFF_BRICKS_CHISELED)
    for z in (19, 21):
        p.set(2, FLOOR + 1, z, BRONZE_CHISELED)
    fragment(p, "fragment_4", 4, 3, FLOOR + 2, 20, "east")
    for z in (18, 23):
        p.set(6, FLOOR + 1, z, TUFF_BRICKS_CHISELED)
        p.set(6, FLOOR + 2, z, LANTERN_STAND)


def _grand_stair(p):
    """Grand escalier axial (12 de large) : volée de 16 marches, balustrades sur joues maçonnées, chevaliers au pied,
    palier haut dans l'entaille de la falaise, façade de la porte haute."""
    sx0, sx1 = STAIR
    path = [(24, z) for z in range(21, 5, -1)]
    steps = flight(p, path, FLOOR, CELL, width=12, under=CELL, fill=lambda x, y, z: rock(p, x, y, z))
    level = {}
    for x, z, y in steps:
        level[z] = y
    for z in range(7, 22):
        for x in (sx0 - 1, sx1 + 1):
            y = level[z]
            for yy in range(FLOOR + 1, y + 1):
                p.set(x, yy, z, TUFF_BRICKS_CHISELED if (yy - FLOOR) % 6 == 0 else TUFF_BRICKS)
            p.set(x, y + 1, z, LANTERN_STAND if z % 5 == 1 else wall("tuff_brick"))
            if z % 5 == 1:
                p.set(x, y + 1, z, TUFF_BRICKS_CHISELED)
                p.set(x, y + 2, z, LANTERN_STAND)
    for x in range(sx0 - 1, sx1 + 2):  # palier haut
        for z in range(1, 6):
            for y in range(FLOOR + 1, FLOOR + CELL):
                p.set(x, y, z, rock(p, x, y, z))
            p.set(x, FLOOR + CELL, z, TUFF_POL if (x + z) % 3 else TUFF_BRICKS_CHISELED)
    for z in range(1, 6):
        for x in (sx0 - 1, sx1 + 1):
            p.set(x, FLOOR + CELL + 1, z, wall("tuff_brick") if z != 3 else TUFF_BRICKS_CHISELED)
        p.set(sx0 - 1, FLOOR + CELL + 2, 3, campfire())
        p.set(sx1 + 1, FLOOR + CELL + 2, 3, campfire())
    for x in (15, 32):  # chevaliers de garde au pied de l'escalier
        statue(p, x, FLOOR + 1, 21, "south")
    for y in range(FLOOR + CELL + 1, FLOOR + CELL + 10):  # façade : pilastres autour de la porte haute
        for x in (18, 19, 28, 29):
            if p.get(x, y, 0) is not None and not no_collision(p.get(x, y, 0)):
                p.set(x, y, 0, BASALT_POL if (y - FLOOR) % 5 else TUFF_BRICKS_CHISELED)
    for x in range(18, 30):
        for y in (FLOOR + CELL + 8, FLOOR + CELL + 9):
            p.set(x, y, 0, TUFF_BRICKS_CHISELED if y == FLOOR + CELL + 8 else TUFF_POL)
        p.set(x, FLOOR + CELL + 10, 1, stairs("tuff_brick", "north", "top") if p.get(x, FLOOR + CELL + 10, 1) == AIR
              else p.get(x, FLOOR + CELL + 10, 1))
    for x, n in ((18, 0), (29, 1)):
        bracket_banner(p, f"gate_banner_{n}", x, FLOOR + CELL + 7, 1, "south", length=5, variant=1, scale=1.0)
    return steps


def _fires_and_banners(p):
    """Grands braseros dans le vent (braises), filons ambrés et bannières sur la falaise."""
    for i, (x, z) in enumerate(((12, 16), (12, 27), (35, 16), (35, 27))):
        big_brazier(p, x, FLOOR + 1, z, height=2)
        zone_decor(p, f"brazier_embers_{i}", "embers", (x - 1, FLOOR + 4, z - 1), (x + 1, FLOOR + 9, z + 1), 0.8)
    for i, z in enumerate((14, 22)):
        x = _front_east(p, z) - 1
        while x < 46 and p.get(x + 1, FLOOR + 6, z) == AIR:
            x += 1
        cells = vein_line(p, x + 1, FLOOR + 5, z - 2, (-1, 0, 0), length=6, seed=i + 3)
        if cells:
            vein(p, f"cliff_vein_{i}", cells, (-1, 0, 0), scale=1.4, variant=i)
    for i, x in enumerate((11, 36)):
        z = _front_north(p, x)
        while z > 1 and p.get(x, FLOOR + 6, z - 1) == AIR:
            z -= 1
        cells = [(x + k, FLOOR + 4 + (k * 2) % 3, z - 1) for k in range(-2, 3)]
        cells = [c for c in cells if full_cube(p.get(*c)) and p.is_air(c[0], c[1], c[2] + 1)]
        if cells:
            vein(p, f"north_vein_{i}", cells, (0, 0, 1), scale=1.2, variant=2 + i)
    for i, z in enumerate((12, 24)):
        x = _front_east(p, z) - 1
        y = FLOOR + 12
        if p.get(x, y, z) == AIR and p.get(x + 1, y + 1, z) is not None:
            bracket_banner(p, f"cliff_banner_{i}", x, y, z, "west", length=6, variant=6 + i)
