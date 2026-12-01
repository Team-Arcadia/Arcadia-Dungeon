"""Grandes pièces de l'acte 3 : la forge géante (signature), le pont sur le gouffre, la salle du capitaine."""
from math import atan2, cos, pi, sin, sqrt

from .analysis import finish
from .common import ambush, hall
from .ascent_lib import big_brazier, bracket_banner
from .kitb import beam, mannequin, rack, wheel
from .lib import *  # noqa: F401,F403
from .lib import _mix

F = FLOOR


# ---------------------------------------------------------------- pont sur le gouffre
def _bridge_rail(p, walk, top):
    """Garde-corps du pont : sur chaque case de vide qui borde le tablier, une lèvre de pierre, puis une chaîne
    tendue entre des bornes (une sur quatre, lanterne une fois sur deux) ; au-dessus, un garde invisible de deux
    blocs : l'œil plonge dans le gouffre des deux côtés, ni une chute ni une poussée n'y mènent."""
    cand = {(x + dx, z + dz) for x, z in walk for dx in (-1, 0, 1) for dz in (-1, 0, 1)} - set(walk)
    spots = {}
    for x, z in sorted(cand):
        if not (p.is_air(x, top + 1, z) and p.is_air(x, top, z)):
            continue
        side_x = (x - 1, z) in walk or (x + 1, z) in walk
        side_z = (x, z - 1) in walk or (x, z + 1) in walk
        spots[(x, z)] = "z" if side_x and not side_z else ("x" if side_z and not side_x else None)
    for (x, z), axis in sorted(spots.items()):
        post = axis is None or (x + z) % 4 == 0
        p.set(x, top, z, slab("tuff_brick", "top"))
        p.set(x, top + 1, z, wall("tuff_brick") if post else chain(axis))
        lamp = post and axis is not None and (x + z) % 8 == 0
        p.set(x, top + 2, z, LANTERN_STAND if lamp else BARRIER)
        p.set(x, top + 3, z, BARRIER)
    return spots


def chasm_bridge(make_piece):
    """Pont sur le gouffre : grande caverne ouverte sur toute l'emprise (parois à cinq blocs de part et d'autre,
    voûte sombre au plus haut), tablier de deux blocs de large à deux arches sur une pile qui descend jusqu'au fond,
    dix-neuf blocs de vide dessous. On sort d'un portail court sur un palier en saillie : le vide se voit des deux
    côtés dès la porte. Garde-corps bas en chaînes tendues entre des bornes (garde invisible au-dessus), grandes
    chaînes qui plongent de la voûte, aiguilles de roche qui montent du fond, filons ambrés qui luisent tout en
    bas sous la brume (aucune lave) ; piquiers qui tiennent le pont, chute de pierres au milieu."""
    p = make_piece("chasm_bridge", kind="room", size=(1, 2, 2))
    p.solid()
    top = CELL + F                       # sol du pont (20)
    cave(p, rect(1, 14, 3, 28), 0, 29, rough=2, ceiling=1)
    for x, z in rect(1, 14, 3, 28):      # fond sombre : basalte et roche noire, jamais de lave
        p.set(x, 0, z, BLACKSTONE if _mix(p.seed, x, z, 2) < 0.25 else BASALT_SMOOTH)
    for x, z in rect(1, 14, 1, 2) | rect(1, 14, 29, 30):  # culées : la falaise reste pleine sous les portails
        for y in range(1, top + 1):
            if no_collision(p.get(x, y, z)):
                p.set(x, y, z, rock(p, x, y, z))
    p.exit("south", (0, 1, 1), depth=1)
    p.exit("north", (0, 1, 0), depth=1)
    for z0, z1, face in ((1, 2, 2), (29, 30, 29)):  # portails : tunnel court, arc trapu sur la falaise
        p.carve(rect(5, 10, z0, z1), top + 1, top + 6)
        for x, z in rect(5, 10, z0, z1):
            p.set(x, top, z, TUFF_BRICKS if x in (5, 10) else TUFF_POL)
        rib(p, "z", face, 4, 11, top, top + 7)
        for x in (3, 12):
            for y in range(top - 2, top + 9):
                p.set(x, y, face, TUFF_BRICKS_CHISELED if (y - top) % 4 == 0 else BASALT_POL)
    # Paliers en saillie (6 de large, puis 4) et tablier étroit (x 7..8).
    landing = {}
    for z0, step in ((3, 1), (28, -1)):
        for k, (x0, x1) in enumerate(((5, 10), (5, 10), (6, 9))):
            for x in range(x0, x1 + 1):
                landing[(x, z0 + step * k)] = k
    pier, deck = range(14, 18), range(7, 9)
    for (x, z), k in sorted(landing.items()):  # consoles en encorbellement sous les paliers
        for y in range(top - 3 + k, top + 1):
            p.set(x, y, z, TUFF_BRICKS_CHISELED if y == top - 1 else (
                TUFF_POL if y == top and x in (7, 8) else TUFF_BRICKS))
        if x in (5, 10) or k == 2:
            p.set(x, top - 4 + k, z, stairs("tuff_brick", "south" if z < 16 else "north", "top"))
    for z in range(6, 26):
        if z in pier:
            spring = 1
        else:
            c = 9.5 if z < 14 else 21.5
            spring = int(9 + 8 * sqrt(max(0.0, 1 - (abs(z - c) / 4.6) ** 2))) + 1
        for x in deck:
            for y in range(min(spring, top - 1), top):
                if y == spring and z not in pier:
                    state = stairs("tuff_brick", "south" if z < c else "north", "top")
                else:
                    state = TUFF_BRICKS_CHISELED if (y - top) % 6 == 0 else (BASALT_POL if z in pier else TUFF_BRICKS)
                p.set(x, y, z, state)
            p.set(x, top, z, TUFF_BRICKS_CHISELED if z % 6 == 0 else TUFF_POL)
    for z in pier:  # avant-becs de la pile, cerclés de cuivre à mi-hauteur
        for y in range(1, top - 3):
            for x in (6, 9):
                p.set(x, y, z, (CU_OXIDIZED if y == 10 else BASALT_POL) if z in (15, 16)
                      else stairs("tuff_brick", "east" if x == 6 else "west"))
    walk = set(landing) | {(x, z) for x in deck for z in range(6, 26)}
    _bridge_rail(p, walk, top)
    for z in (3, 28):  # braseros aux angles des paliers : l'autre rive se lit de loin
        for x in (5, 10):
            brazier(p, x, top + 1, z)
    # Le fond : aiguilles de roche, filons qui luisent au sol et au bas des parois, brume.
    for i, (x, z, h) in enumerate(((3, 7, 9), (12, 11, 12), (2, 19, 7), (12, 23, 10), (4, 25, 5), (11, 5, 6),
                                   (3, 13, 4), (13, 17, 5))):
        for y in range(1, h + 1):
            wide = 1 if y <= h // 3 else 0
            for dx in range(-wide, wide + 1):
                for dz in range(-wide, wide + 1):
                    if 1 <= x + dx <= 14 and 3 <= z + dz <= 28 and x + dx not in (6, 7, 8, 9) \
                            and (dx == 0 or dz == 0 or y <= h // 5):
                        p.set(x + dx, y, z + dz, rock(p, x + dx, y, z + dz))
        p.set(x, h + 1, z, wall("cobbled_deepslate"))
    for i, (x, z, ln) in enumerate(((1, 5, 6), (5, 9, 5), (10, 20, 6), (14, 14, 5), (2, 22, 5), (11, 26, 4))):
        for k in range(ln):  # filons du fond : lignes brisées en diagonale dans le sol
            cx, cz = x + ((k + 1) // 2) * (1 if i % 2 == 0 else -1), z + k
            if 1 <= cx <= 14 and 3 <= cz <= 28 and p.is_air(cx, 1, cz):
                p.set(cx, 0, cz, AMBER_DENSE if k % 3 == 1 else AMBER)
    for i, (x, y, z, n) in enumerate(((0, 3, 9, (1, 0, 0)), (15, 5, 18, (-1, 0, 0)), (0, 6, 20, (1, 0, 0)),
                                      (15, 9, 7, (-1, 0, 0)), (0, 13, 12, (1, 0, 0)), (15, 14, 22, (-1, 0, 0)))):
        cells = vein_line(p, x, y, z, n, length=8, seed=70 + i)
        if cells:
            vein(p, f"chasm_vein_{i}", cells, n, scale=1.4, variant=i)
    zone_decor(p, "chasm_mist", "mist", (1, 2, 3), (14, 8, 28), 2.0)
    for i, (x0, x1) in enumerate(((1, 5), (10, 14))):  # braises qui montent du fond jusqu'au tablier
        zone_decor(p, f"chasm_embers_{i}", "embers", (x0, 2, 3), (x1, top + 4, 28), 1.6)
        zone_decor(p, f"chasm_haze_{i}", "mist", (x0, top - 8, 4), (x1, top - 3, 27), 1.2)
    for i, (x, z, ln) in enumerate(((2, 8, 27), (13, 13, 27), (2, 21, 26), (13, 24, 27), (4, 15, 12),
                                    (11, 16, 12))):
        y = 26
        while y < p.h - 2 and p.is_air(x, y + 1, z):
            y += 1
        if p.is_air(x, y, z):
            chain_decor(p, f"chasm_chain_{i}", x, y, z, min(ln, y - 1), scale=2.5 if i < 4 else 1.8)
    for z in (1, 30):
        niche_lamp(p, 4, top + 3, z, (1, 0))
        niche_lamp(p, 11, top + 3, z, (-1, 0))
    for i, z in enumerate((9, 22)):
        banner_decor(p, f"bridge_banner_{i}", 6 if i == 0 else 9, top - 1, z, "west" if i == 0 else "east",
                     length=7, variant=1, scale=1.5)
    trap(p, "bridge_rockfall", "rockfall", box=((7, top + 1, 12), (8, top + 1, 19)), trigger="proximity", radius=5)
    ambush(p, "bridge_wave", [(7, top + 1, 9), (8, top + 1, 16), (7, top + 1, 22)], [("pikeman", 3, 1)])
    return finish(p)


# ---------------------------------------------------------------- forge géante
CX, CZ = 23.5, 22.5


def _crucible(p):
    """Creuset monumental : socle à degrés, cuve de bronze à frettes, fenêtres de grille sur le métal en fusion,
    lèvres de coulée, hotte de cuivre oxydé pendue à la voûte et cheminée."""
    for x in range(10, 38):
        for z in range(9, 37):
            r = sqrt((x - CX) ** 2 + (z - CZ) ** 2)
            a = atan2(z - CZ, x - CX)
            if r <= 7.6:
                p.set(x, F + 1, z, stairs("polished_tuff", _outward(a, back=True)) if r > 6.8 else TUFF_BRICKS)
            if r <= 5.6:
                for y in range(F + 2, F + 7):
                    if r > 4.4:
                        window = y in (F + 4, F + 5) and int((a + pi) / (pi / 4) + 0.5) % 2 == 0 and \
                            abs(((a + pi) % (pi / 4)) - pi / 8) > pi / 16
                        band = y in (F + 2, F + 6)
                        p.set(x, y, z, GRATE if window else (CU_WEATHERED if band else BRONZE_BLOCK))
                    elif y <= F + 3:
                        p.set(x, y, z, BASALT_SMOOTH)
                    else:
                        p.set(x, y, z, LAVA)
                if r > 4.4:
                    p.set(x, F + 7, z, stairs("waxed_cut_copper", _outward(a), "top") if r > 5.0 else BRONZE)
                else:  # le métal en fusion reste sous grille : on le voit, on n'y tombe pas
                    p.set(x, F + 7, z, GRATE)
            if 7.6 < r <= 8.6 and (x + z) % 3 == 0:  # bordure de plaques de bronze au sol
                p.set(x, F, z, BRONZE)
    # Hotte : tronc de cône creux de cuivre oxydé (F+12 -> F+20), puis cheminée jusqu'à la voûte.
    for y in range(F + 12, F + 25):
        rad = 8.2 - (y - F - 12) * 0.75 if y <= F + 20 else 2.6
        for x in range(12, 36):
            for z in range(11, 35):
                r = sqrt((x - CX) ** 2 + (z - CZ) ** 2)
                if rad - 1.1 < r <= rad:
                    p.set(x, y, z, GRATE_OX if (y - F) % 4 == 0 else (CU_CHISELED_OX if (x + z + y) % 7 == 0
                                                                       else CU_OXIDIZED))
    for x, z in ((18, 17), (29, 17), (18, 28), (29, 28)):  # suspentes de la hotte
        for y in range(F + 13, F + 25):
            if p.is_air(x, y, z):
                p.set(x, y, z, CHAIN)


def _outward(a, back=False):
    """Côté horizontal qui regarde vers l'extérieur (ou l'intérieur) pour l'angle a."""
    c, s = cos(a), sin(a)
    if abs(c) > abs(s):
        side = "east" if c > 0 else "west"
    else:
        side = "south" if s > 0 else "north"
    return OPPOSITE[side] if back else side


def _colossal_anvil(p, x0, z0):
    """Enclume colossale (10 x 4, 6 de haut) sur billot, bigorne effilée vers l'est, marteau géant posé dessus."""
    for x in range(x0 + 2, x0 + 8):
        for z in range(z0, z0 + 4):
            p.set(x, F + 1, z, BASALT_POL)
            p.set(x, F + 2, z, BASALT_SMOOTH if x in (x0 + 2, x0 + 7) else DEEP_TILES)
    for x in range(x0 + 3, x0 + 7):
        for z in range(z0 + 1, z0 + 3):
            p.set(x, F + 3, z, DEEP_TILES)
            p.set(x, F + 4, z, DEEP_TILES)
    for x in range(x0, x0 + 11):
        for z in range(z0, z0 + 4):
            if x >= x0 + 9 and z in (z0, z0 + 3):
                continue
            state = DEEP_TILES if x < x0 + 9 else stairs("deepslate_tile", "west", "top")
            p.set(x, F + 5, z, state)
            p.set(x, F + 6, z, (TUFF_POL if x < x0 + 9 else stairs("deepslate_tile", "west")) if x >= x0 + 8
                  else BASALT_SMOOTH)
    for x in range(x0 + 1, x0 + 8):  # manche du marteau
        p.set(x, F + 7, z0 + 1, log("spruce", "x"))
    for y in (F + 7, F + 8):
        for z in range(z0, z0 + 3):
            p.set(x0 + 8, y, z, BRONZE_BLOCK if y == F + 7 else CU_WEATHERED)


def _giant_bellows(p, x0, z0, facing):
    """Soufflet géant : caisse de chêne noir à plis de cuir, plateau à charnière, buse de bronze vers le creuset."""
    dx, dz = TOWARD[facing]
    ux, uz = (0, 1) if dx else (1, 0)
    for k in range(5):
        for w in range(-1, 2):
            x, z = x0 + dx * k + ux * w, z0 + dz * k + uz * w
            p.set(x, F + 1, z, DARK_PLANKS)
            p.set(x, F + 2, z, mc("brown_wool") if k % 2 else DARK_PLANKS)
            p.set(x, F + 3, z, mc("brown_wool") if k in (1, 3) else DARK_PLANKS)
            p.set(x, F + 4, z, slab("dark_oak") if k < 4 else DARK_PLANKS)
    for k in range(5, 8):
        p.set(x0 + dx * k, F + 2, z0 + dz * k, BRONZE if k < 7 else BRONZE_CHISELED)
    for w in (-1, 1):
        p.set(x0 - dx + ux * w, F + 1, z0 - dz + uz * w, log("spruce", "y"))
        p.set(x0 - dx + ux * w, F + 2, z0 - dz + uz * w, log("spruce", "y"))
        p.set(x0 - dx + ux * w, F + 3, z0 - dz + uz * w, log("spruce", "y"))
    p.set(x0 - dx, F + 3, z0 - dz, log("spruce", "x" if ux else "z"))


def great_forge(make_piece):
    """Forge géante : creuset monumental au centre (métal en fusion derrière des grilles, hotte de cuivre et
    cheminée), coulées dans des rigoles sous grilles vers les murs, enclume colossale, soufflets géants, grande roue
    et chaînes, braises, colosses forgerons de part et d'autre de la sortie, stèle du fragment 3 au pied du creuset."""
    p = make_piece("great_forge", kind="room", slot="signature", size=(3, 2, 3), directed=True, max_count=1)
    hall(p, [("south", (1, 0, 2)), ("north", (1, 0, 0))], height=24, cells=rect(3, 44, 1, 46))
    _crucible(p)
    # Rigoles : métal en fusion sous grilles, du creuset vers l'est et l'ouest, puis le long des murs.
    for x in list(range(4, 16)) + list(range(32, 44)):
        lava_grate(p, x, F, 22)
        lava_grate(p, x, F, 23)
    for z in range(10, 37):
        if z not in (22, 23):
            for x in (4, 43):
                lava_grate(p, x, F, z)
    _colossal_anvil(p, 6, 31)
    for x in range(5, 18):  # établi de l'enclume
        p.set(x, F, 36, BRONZE if x % 2 else TUFF_BRICKS_CHISELED)
    anvil(p, 19, F + 1, 33, "east")
    anvil(p, 30, F + 1, 12, "west")
    _giant_bellows(p, 11, 14, "east")
    _giant_bellows(p, 36, 14, "west")
    for x, z in ((30, 33), (34, 36), (38, 33)):
        p.set(x, F + 1, z, BLAST_FURNACE)
        p.set(x, F + 2, z, CU_CHISELED_OX)
    wheel(p, 30, F + 11, 44, 6, axis="x")
    for y in range(F + 18, F + 25):
        p.set(44, y, 30, CHAIN)
    for z in range(31, 38):
        p.set(44, F + 4, z, CU_WEATHERED if z % 2 else BRONZE)
    # Colosses forgerons de part et d'autre de la sortie, chevaliers aux murs.
    statue(p, 12, F + 1, 6, "south", colossal=True)
    statue(p, 35, F + 1, 6, "south", colossal=True)
    for z in (16, 29):
        statue(p, 6, F + 1, z, "east")
        statue(p, 41, F + 1, z, "west")
    for x0, z0 in ((15, 40), (30, 40)):
        pillar(p, x0, z0, 3, F + 1, F + 24)
    # Stèle du fragment 3 au pied du creuset, face à l'entrée.
    for x, z in rect(21, 26, 32, 34):
        if z == 33 and 22 <= x <= 25:
            st = TUFF_BRICKS_CHISELED if x in (23, 24) else TUFF_POL
        elif z in (32, 34):
            st = stairs("polished_tuff", "north" if z == 34 else "south")
        else:
            st = stairs("polished_tuff", "east" if x == 21 else "west")
        p.set(x, F + 1, z, st)
    fragment(p, "fragment_3", 3, 23, F + 2, 33, "south")
    for x in (20, 27):
        brazier(p, x, F + 1, 33, "lava")
    # Lumière, bannières, chaînes, braises.
    for z in (9, 17, 28, 37):
        for x, n in ((2, (1, 0)), (45, (-1, 0))):
            for y in (F + 5, F + 13):
                niche_lamp(p, x, y, z, n)
    for i, (x, z, f) in enumerate(((3, 12, "east"), (44, 12, "west"), (3, 34, "east"), (44, 42, "west"))):
        banner_decor(p, f"forge_banner_{i}", x, F + 20, z, f, length=10, variant=i % 3, scale=1.5)
    for i, (x, z, ln) in enumerate(((14, 26, 16), (33, 19, 15), (20, 39, 12), (27, 7, 12), (8, 24, 9))):
        chain_decor(p, f"forge_chain_{i}", x, F + 23, z, ln, scale=2.0)
    for x, z in ((18, 40), (29, 40), (20, 8), (27, 8)):
        hang(p, x, z, F + 25, 9)
    collapse(p, "forge_collapse", (20, F + 1, 5), (27, F + 3, 7), radius=6, height=4, hits=8, clear_seconds=35)
    zone_decor(p, "crucible_embers", "embers", (19, F + 7, 18), (28, F + 22, 27), 2.5)
    zone_decor(p, "forge_embers", "embers", (5, F + 1, 10), (42, F + 8, 38), 1.5)
    # Trois temps : écuyers ; porte-pavois et piquier ; golem et porte-pavois.
    ambush(p, "forge_wave", [(17, F + 1, 35), (30, F + 1, 35), (14, F + 1, 26), (33, F + 1, 26)],
           [("squire", 4, 1)], extra_links=["forge_wave_2"])
    ambush(p, "forge_wave_2", [(23, F + 1, 12), (15, F + 1, 11), (32, F + 1, 11)],
           [("bulwark", 2, 1), ("pikeman", 1, 1)], trigger="linked", extra_links=["forge_wave_3"])
    ambush(p, "forge_wave_3", [(23, F + 1, 10), (14, F + 1, 18), (33, F + 1, 18)],
           [("golem", 1, 1), ("bulwark", 2, 1)], trigger="linked")
    return finish(p)


# ---------------------------------------------------------------- salle du capitaine
def captain_hall(make_piece):
    """Salle du capitaine : piliers gravés en bordure, grande aire de duel au centre (rosace de bronze), estrade et
    trône au nord-ouest sous les bannières, chevaliers en faction, lustres de chaînes."""
    p = make_piece("captain_hall", kind="room", slot="miniboss", size=(2, 1, 2), directed=True, max_count=1)
    p.solid()
    room(p, rect(2, 29, 2, 29), F, 10)
    p.exit("south", (0, 0, 1), depth=2)
    p.exit("north", (1, 0, 0), depth=2)
    for x, z in ((4, 9), (4, 20), (26, 9), (26, 20)):
        pillar(p, x, z, 2, F + 1, F + 10)
    for x, z in sorted(disc(15.5, 16.5, 9)):  # rosace de l'aire de duel
        r = sqrt((x - 15.5) ** 2 + (z - 16.5) ** 2)
        ang = int((atan2(z - 16.5, x - 15.5) + pi) / (pi / 8))
        if r > 8.2:
            p.set(x, F, z, AMBER_DENSE if ang % 4 == 1 and r < 8.9 else CU_OXIDIZED)
        elif 5.5 < r <= 6.3 or r <= 1.2:
            p.set(x, F, z, AMBER if ang % 2 == 0 and r > 2 else BRONZE)  # anneau de roche à filon
        elif int((atan2(z - 16.5, x - 15.5) + pi) / (pi / 8)) % 2 == 0 and r <= 5.5:
            p.set(x, F, z, TUFF_BRICKS_CHISELED)
        else:
            p.set(x, F, z, TUFF_POL)
    for x in range(3, 16):  # estrade à deux degrés
        for z in (2, 3):
            p.set(x, F + 1, z, TUFF_BRICKS)
            p.set(x, F + 2, z, stairs("tuff_brick", "north") if z == 3 else TUFF_POL)
        p.set(x, F + 1, 4, TUFF_POL)
        p.set(x, F + 1, 5, stairs("tuff_brick", "north"))
    for x in (7, 8, 9):  # trône
        p.set(x, F + 3, 2, TUFF_BRICKS_CHISELED if x != 8 else BRONZE_CHISELED)
        p.set(x, F + 4, 2, TUFF_BRICKS_CHISELED if x == 8 else stairs("tuff_brick", "south", "top"))
    p.set(8, F + 3, 3, stairs("waxed_cut_copper", "north"))
    p.set(8, F + 5, 2, CU_CHISELED_OX)
    for x in (3, 15):
        brazier(p, x, F + 3, 2)
    for i, (x, ln) in enumerate(((5, 4), (8, 3), (11, 4))):
        banner_decor(p, f"captain_banner_{i}", x, F + 9, 2, "south", length=ln, variant=0 if x == 8 else 2, scale=1.5)
    for z in (13, 24):  # chevaliers en faction le long des murs
        statue(p, 3, F + 1, z, "east")
        statue(p, 28, F + 1, z, "west")
    for x, z in rect(21, 26, 0, 3):
        p.set(x, F, z, TUFF_BRICKS_CHISELED if x in (21, 26) else TUFF_POL)
    for z in (6, 16, 26):
        niche_lamp(p, 1, F + 5, z, (1, 0))
        niche_lamp(p, 30, F + 5, z, (-1, 0))
    for x, z in ((10, 11), (21, 11), (10, 22), (21, 22), (6, 6), (25, 6), (6, 27), (25, 27)):
        hang(p, x, z, F + 11, 5)  # lustres bas : la salle s'éclaire d'en haut, le sol reste dégagé
    chain_decor(p, "captain_chain", 15, F + 10, 16, 5, scale=2.0)
    for x, n in ((2, (1, 0)), (29, (-1, 0))):  # trophées : râteliers d'armes entre les chevaliers
        rack(p, x, 16, x, 18, F + 1, n)
    for i, (x, z, f) in enumerate(((2, 6, "east"), (29, 6, "west"), (2, 28, "east"), (29, 28, "west"))):
        bracket_banner(p, f"captain_tenture_{i}", x, F + 9, z, f, length=5, variant=(1, 3, 3, 1)[i], scale=1.3)
    for x, z, f in ((3, 28, "north"), (6, 29, "north"), (28, 24, "west")):  # armures d'apparat
        mannequin(p, x, F + 1, z, f, variant=x + z)
    for x, z in ((28, 5), (28, 28)):  # grands braseros aux angles, hors de l'aire de duel
        big_brazier(p, x, F + 1, z, height=2)
    for x in (13, 18):
        p.set(x, F + 1, 29, ANVIL)
    zone_decor(p, "captain_embers", "embers", (6, F + 1, 7), (25, F + 5, 26), 0.8)
    ambush(p, "captain_wave", [(11, F + 2, 4), (12, F + 1, 9), (19, F + 1, 9), (16, F + 1, 13)],
           [("captain", 1, 1), ("squire", 2, 1), ("bulwark", 1, 1)])
    return finish(p)
