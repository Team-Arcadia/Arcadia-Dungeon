"""Cage d'escalier monumentale (pièces verticales 1 x 2 x 1 : S niveau 0 -> N niveau 1), commune aux actes 2 à 5.

Plan « impérial » taillé dans la masse : vestibule sous un arc (z 13-14), grande volée centrale qui monte vers le
nord (x 5-10), palier médian contre le mur nord (y = 12), deux volées latérales qui reviennent vers le sud le long
des murs (x 1-4 et 11-14), galerie haute au-dessus de l'entrée (y = 20), puis pont en arc qui repasse au-dessus de
la volée centrale jusqu'à la porte haute, posé sur un pilier engagé dans le mur nord. Chaque volée repose sur un
massif plein jusqu'au sol (aucune dalle en l'air) ; muret continu partout où l'on domine un vide de 3 blocs ou plus.
Un thème (dict) choisit les matières et le décor : `mine`, `forge`, `cliff` (à ciel ouvert), `summit`.
"""
from math import pi, sin

from .analysis import walk
from .ascent_lib import drifts  # noqa: F401
from .kitb import N8
from .lib import *  # noqa: F401,F403
from .lib import _mix

F = FLOOR
TOP = F + CELL            # sol de la porte haute (20)
MID = F + 8               # palier médian (12)
CENTRAL = range(5, 11)    # colonnes x de la volée centrale et du pont
WEST, EAST = range(1, 5), range(11, 15)


def central_level(z):
    """Volée centrale : marches z 12 -> 6 (y 5 -> 11), palier à z <= 5."""
    return MID if z <= 5 else F + 13 - z


def side_level(z):
    """Volées latérales : marches z 6 -> 12 (y 13 -> 19), galerie à z >= 13."""
    return TOP if z >= 13 else (MID if z <= 5 else MID + z - 5)


def soffit(z):
    """Dessous du pont (z 3..12) : arc segmentaire, 4 d'épaisseur aux appuis, 2 au milieu."""
    return TOP - 3 + round(2 * sin(pi * (z - 2.5) / 10))


def surfaces():
    """{(x, z): niveau du bloc de marche/palier} pour le niveau BAS (le pont est à part)."""
    s = {}
    for x in range(1, 15):
        for z in range(1, 15):
            if x in (4, 11) and z <= 2:
                s[(x, z)] = TOP  # le pilier déborde d'une case : la porte haute ne s'ouvre pas sur le vide
            elif x in CENTRAL:
                if z >= 13:
                    s[(x, z)] = F
                elif z >= 3:
                    s[(x, z)] = central_level(z)
                else:
                    s[(x, z)] = TOP  # pilier engagé : palier de la porte haute
            else:
                s[(x, z)] = side_level(z)
    return s


def build(p, theme):
    """Construit la cage ; rend {(x, z): niveau} (surfaces, pont compris au niveau TOP pour z 3..12)."""
    mass, face = theme["mass"], theme["face"]  # face(p, x, y, z, normal)
    mat, flat = theme["step"], theme["flat"]
    p.solid(theme.get("rock", rock))
    ceil = p.h - 2 if theme.get("open") else p.h - 5
    for x, z in rect(1, 14, 1, 14):
        vault = ceil - (0 if 4 <= x <= 11 else 1) - (1 if x in (1, 14) else 0)
        for y in range(F + 1, vault + 1):
            p.set(x, y, z, AIR)
    if theme.get("open"):
        p.open_sky = True
        for x, z in rect(1, 14, 1, 14):
            for y in range(ceil - 1, p.h - 1):
                p.set(x, y, z, AIR)
            p.set(x, p.h - 1, z, BARRIER)
    if theme.get("skin"):
        p.skin(theme["skin"])
    surf = surfaces()
    massive = set()
    for (x, z), lv in sorted(surf.items()):
        for y in range(F, lv):
            p.set(x, y, z, mass(p, x, y, z))
            massive.add((x, y, z))
        stepping = (x in CENTRAL and 6 <= z <= 12) or (x not in CENTRAL and 6 <= z <= 12)
        if stepping:
            p.set(x, lv, z, stairs(mat, "north" if x in CENTRAL else "south"))
        else:
            p.set(x, lv, z, flat(p, x, z))
    # Pont en arc (z 3..12) et linteau au-dessus du vestibule (z 13..14).
    for z in range(3, 15):
        bottom = soffit(z) if z <= 12 else TOP - 3
        for x in CENTRAL:
            for y in range(bottom, TOP):
                edge = x in (5, 10)
                p.set(x, y, z, theme["band"] if edge and y == TOP - 1 else mass(p, x, y, z))
                massive.add((x, y, z))
            p.set(x, TOP, z, flat(p, x, z))
            surf[(x, z)] = TOP
        if z <= 12:  # intrados : marches renversées qui dessinent l'arc
            for x in CENTRAL:
                if soffit(z) > soffit(z - 1) and z > 3:
                    p.set(x, soffit(z) - 1, z, stairs(theme["arch_mat"], "north", "top"))
                elif z < 12 and soffit(z) > soffit(z + 1):
                    p.set(x, soffit(z) - 1, z, stairs(theme["arch_mat"], "south", "top"))
    for x in CENTRAL:  # arc du vestibule : sommiers en marches renversées
        for z in (13, 14):
            p.set(x, TOP - 4, z, stairs(theme["arch_mat"], "east" if x < 8 else "west", "top")
                  if x in (5, 6, 9, 10) else AIR)
    for z in (13, 14):
        for x in (5, 10):
            p.set(x, TOP - 5, z, stairs(theme["arch_mat"], "east" if x == 5 else "west", "top"))
    for pos in sorted(massive):  # parement sur les faces vues, remplissage élagable dedans
        x, y, z = pos
        if p.get(*pos) is None or not full_cube(p.get(*pos)):
            continue
        seen = [(dx, dy, dz) for dx, dy, dz in N6 if p.inside(x + dx, y + dy, z + dz)
                and no_collision(p.get(x + dx, y + dy, z + dz))]
        if seen:
            p.set(x, y, z, face(p, x, y, z, seen[0]))
        else:
            p.filler.add(pos)
    p.exit("south", (0, 0, 0), depth=1)
    p.exit("north", (0, 1, 0), depth=1)
    return surf


def balustrade(p, theme, every=3, skip=()):
    """Muret sur toute case praticable qui domine (8 voisines) une colonne vide sur 3 blocs ; un poteau à lanterne
    toutes les `every` cases. Rend les cases murées."""
    cells = walk(p, p.blocks)
    edge = []
    for x, y, z in sorted(cells):
        if (x, z) in skip or p.near_door(x, z, 0):
            continue
        for dx, dz in N8:
            n = (x + dx, z + dz)
            if not p.inside(n[0], y, n[1]):
                continue
            if all(no_collision(p.get(n[0], yy, n[1])) and not is_fluid(p.get(n[0], yy, n[1]))
                   for yy in range(y - 3, y + 2) if yy >= 0):
                edge.append((x, y, z))
                break
    for i, (x, y, z) in enumerate(edge):
        p.set(x, y, z, theme["rail"])
        if (x + z + y) % every == 0 and p.inside(x, y + 1, z):
            p.set(x, y + 1, z, LANTERN_STAND)
    return edge


def lights(p, theme):
    """Éclairage intégré : lampes en niche dans les massifs (le long de la volée centrale), lanternes pendues sous
    l'arc, braseros aux deux bouts du palier médian et de chaque côté de la porte haute."""
    for z in (7, 10, 12):
        lv = central_level(z)
        for x, n in ((4, (1, 0)), (11, (-1, 0))):
            niche_lamp(p, x, lv + 3, z, n)
    for x, z in ((7, 7), (8, 8)):
        hang(p, x, z, soffit(z), 2)
    for x in (4, 11):
        brazier(p, x, MID + 1, 3, theme.get("fire", "fire"))
    for x in (1, 14):  # lanternes aux angles de la galerie
        p.set(x, TOP + 1, 14, LANTERN_STAND)
    for x, n in ((4, (1, 0)), (11, (-1, 0))):  # appliques du vestibule
        niche_lamp(p, x, F + 3, 14, n)


# ---------------------------------------------------------------- thèmes
def _mine_face(p, x, y, z, normal):
    """Massif de mine : roche taillée, bandeau de basalte poli à repères ciselés tous les 8 blocs."""
    if normal == (0, -1, 0):
        return BASALT_SMOOTH
    if (y - F) % 8 == 0:
        return TUFF_BRICKS_CHISELED if (x + z) % 4 == 0 else BASALT_POL
    if (y - F) % 8 == 1:
        return BASALT_SMOOTH
    return mine_rock(p, x, y, z)


def _cliff_face(p, x, y, z, normal):
    """Massif taillé dans la falaise : assises de tuf, chaînage de basalte aux angles."""
    if normal == (0, -1, 0):
        return TUFF_POL
    if (y - F) % 5 == 0:
        return TUFF_BRICKS_CHISELED if (x + z) % 3 == 0 else TUFF_POL
    return TUFF_BRICKS if p.noise(x, y, z, 3, 51) > 0.72 else rock(p, x, y, z)


def _summit_face(p, x, y, z, normal):
    """Massif du sommet : basalte poli, bandeaux ciselés, filets de bronze."""
    if normal == (0, -1, 0):
        return DEEP_TILES
    if (y - F) % 6 == 0:
        return TUFF_BRICKS_CHISELED
    if (y - F) % 6 == 3 and (x + z) % 2 == 0:
        return BRONZE_CHISELED
    return BASALT_POL if (x + z + y // 3) % 3 else TUFF_BRICKS


MINE = {
    "mass": mine_rock, "rock": mine_rock, "face": _mine_face, "skin": skin_mine, "step": "cobbled_deepslate",
    "flat": lambda p, x, z: DEEP_TILES_CRACKED if _mix(p.seed, x, z, 3) < 0.25 else COBBLED,
    "band": CU_CHISELED_OX, "arch_mat": "deepslate_tile", "rail": wall("cobbled_deepslate"),
}
CLIFF = {
    "mass": rock, "face": _cliff_face, "skin": skin_rock, "step": "tuff_brick", "open": True,
    "flat": lambda p, x, z: TUFF_BRICKS if (x + z) % 3 else TUFF_POL,
    "band": TUFF_BRICKS_CHISELED, "arch_mat": "tuff_brick", "rail": wall("tuff_brick"),
}
SUMMIT = {
    "mass": lambda p, x, y, z: BASALT_SMOOTH, "face": _summit_face, "skin": skin_masonry, "step": "polished_tuff",
    "flat": lambda p, x, z: TUFF_BRICKS_CHISELED if (x + z) % 4 == 0 else DEEP_TILES, "open": True,
    "band": BRONZE_CHISELED, "arch_mat": "tuff_brick", "rail": wall("polished_tuff"), "fire": "lava",
}
