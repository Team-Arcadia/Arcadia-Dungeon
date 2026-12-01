"""Acte 3, le Cœur : forge géante, salle d'armes, caserne, pont sur le gouffre, camp, salle du capitaine.

Maçonnerie de basalte et de tuf à frettes de cuivre, coulées de métal sous grilles, mécanique de bronze ; grandes
pièces dans act3_forge (forge géante, pont, salle du capitaine).
"""
from .act3_forge import captain_hall as _captain_hall, chasm_bridge as _chasm_bridge, great_forge as _great_forge
from .analysis import finish
from .common import ambush, hall, heart_reliquary, heart_vault
from .kitb import guard, mannequin, rack, ramp, stone_bed, table
from .lib import *  # noqa: F401,F403
from .lib import _mix
from . import stairhall

ACT = "heart"
F = FLOOR


def _piece(pid, kind="corridor", role="combat", size=(1, 1, 1), slot="liaison", group=None, directed=False,
           weight=10, max_count=0, style="forge"):
    return Piece(pid, kind, role, act=ACT, slot=slot, style=style, group=group, directed=directed, weight=weight,
                 max_count=max_count, size=size)


def skin_forge(p, x, y, z, normal):
    """Peau de la forge : sol usé, voûte de dalles sombres, murs de tuf à pilastres de basalte et frette de cuivre."""
    if normal == (0, 1, 0):
        return worn_floor(p, x, z)
    if normal == (0, -1, 0):
        return DEEP_TILES if (x + z) % 3 else BASALT_SMOOTH
    level = y - FLOOR
    along = z if normal[0] else x
    if along % 4 == 0:
        return BASALT_POL
    if level == 5:
        return CU_WEATHERED if along % 2 else BRONZE
    return masonry(p, x, y, z)


def _forge_corridor(pid, role):
    p = _piece(pid, role=role, group="forge_passage")
    p.solid()
    room(p, rect(4, 11, 1, 14), F, 7, skin=skin_forge)
    p.exit("south", (0, 0, 0), depth=1)
    p.exit("north", (0, 0, 0), depth=1)
    for z in (3, 12):
        rib(p, "z", z, 3, 12, F, F + 7)
    for z in range(1, 15, 3):  # conduites de cuivre sous la voûte
        for x in (4, 11):
            p.set(x, F + 7, z, CU_CHISELED_OX if z % 2 else CU_OXIDIZED)
    return p


def _cracked_vault(p, z0):
    """Travée de voûte qui travaille : dalles fendues au sol sous la zone de chute, voûte éventrée (roche brute
    à la place des dalles), contreforts de basalte coiffés de cuivre de part et d'autre."""
    for x in range(5, 11):
        for z in range(z0, z0 + 3):
            if _mix(p.seed, x, z, 5) < 0.6:
                p.set(x, F, z, DEEP_TILES_CRACKED if _mix(p.seed, x, z, 6) < 0.6 else COBBLED)
            if _mix(p.seed, x, z, 7) < 0.55:
                p.set(x, F + 8, z, COBBLED if _mix(p.seed, x, z, 8) < 0.5 else BASALT)
    for x in (4, 11):
        for y in range(F + 1, F + 6):
            p.set(x, y, z0 + 1, CU_CHISELED_OX if y == F + 5 else (TUFF_BRICKS_CHISELED if y == F + 1 else BASALT_POL))
        p.set(x, F + 6, z0 + 1, stairs("tuff_brick", "east" if x == 4 else "west", "top"))


def forge_passage():
    """Couloir de la voûte fendue : la chaleur des coulées a fait travailler la roche, deux travées lâchent leurs
    pierres l'une après l'autre (la seconde part quand la première tombe), dalles fendues au sol qui annoncent les
    zones, contreforts, coulées sous grilles le long des murs."""
    p = _forge_corridor("forge_passage", "trap")
    _cracked_vault(p, 4)
    _cracked_vault(p, 9)
    for z in (2, 13):
        lava_grate(p, 4, F, z)
        lava_grate(p, 11, F, z)
    niche_lamp(p, 3, F + 3, 7, (1, 0))
    niche_lamp(p, 12, F + 3, 8, (-1, 0))
    trap(p, "rocks_south", "rockfall", box=((5, F + 1, 9), (10, F + 1, 11)), trigger="proximity", radius=3,
         links=["rocks_north"], chain_seconds=1.2)
    trap(p, "rocks_north", "rockfall", box=((5, F + 1, 4), (10, F + 1, 6)), trigger="proximity", radius=3,
         links=["rocks_south"], chain_seconds=1.2)
    return finish(p)


def forge_passage_embers():
    """Couloir des braises : rigole de métal en fusion sous grilles au milieu, braises qui montent, braseros,
    enclumes de travail dans les renfoncements."""
    p = _forge_corridor("forge_passage_embers", "combat")
    for z in range(2, 14):
        for x in (7, 8):
            lava_grate(p, x, F, z)
    for z in (5, 10):
        for x, n in ((3, 1), (12, -1)):
            p.carve({(x, z), (x, z + 1)}, F + 1, F + 3)
            p.floor({(x, z), (x, z + 1)}, F)
            p.set(x, F + 4, z, BRONZE)
            p.set(x, F + 4, z + 1, BRONZE)
        anvil(p, 3, F + 1, z, "east")
        p.set(12, F + 1, z + 1, BLAST_FURNACE)
    for z in (4, 11):
        brazier(p, 5, F + 1, z, "lava")
        brazier(p, 10, F + 1, z, "lava")
    zone_decor(p, "embers", "embers", (5, F + 1, 2), (10, F + 6, 13), 1.2)
    ambush(p, "embers_wave", [(6, F + 1, 3), (9, F + 1, 12), (6, F + 1, 8)],
           [("squire", 2, 1), ("pikeman", 1, 1)])
    return finish(p)


def armory():
    """Salle d'armes : râteliers de piques le long des murs, mannequins d'armure, meules et établis, piliers gravés ;
    la voûte fendue lâche ses pierres sur l'allée centrale, sous un étrésillon de bronze."""
    p = _piece("armory", kind="room")
    hall(p, [("south", (0, 0, 0)), ("north", (0, 0, 0)), ("east", (0, 0, 0))], height=8, skin=skin_forge)
    for x, z in ((3, 3), (11, 3), (3, 11), (11, 11)):
        pillar(p, x, z, 2, F + 1, F + 8)
    rack(p, 1, 2, 1, 6, F + 1, (1, 0))
    rack(p, 1, 9, 1, 13, F + 1, (1, 0))
    for x, f in ((3, "south"), (12, "south")):
        mannequin(p, x, F + 1, 1, f, variant=x)
    for z in (2, 13):
        mannequin(p, 14, F + 1, z, "west", variant=z)
    for x, st in ((2, GRINDSTONE), (3, SMITHING), (12, SMITHING), (13, GRINDSTONE)):
        p.set(x, F + 1, 14, st)
    anvil(p, 9, F + 1, 13, "east")
    for x in range(1, 15):  # étrésillon de bronze qui retient la voûte fendue
        p.set(x, F + 8, 7, BRONZE_CHISELED if x == 7 else (CU_WEATHERED if x % 2 else BRONZE))
    for x in range(5, 11):
        p.set(x, F, 7, BRONZE if x % 2 else BASALT_POL)
    for z in (4, 10):
        hang(p, 7, z, F + 9, 2)
    banner_decor(p, "armory_banner", 7, F + 7, 1, "south", length=2, variant=1)
    trap(p, "armory_rocks", "rockfall", box=((5, F + 1, 6), (10, F + 1, 8)), trigger="proximity", radius=4)
    ambush(p, "armory_wave", [(6, F + 1, 4), (12, F + 1, 9), (8, F + 1, 11)],
           [("squire", 2, 1), ("bulwark", 1, 1)])
    return finish(p)


def barracks():
    """Caserne : arcs trapus en travers, lits de pierre alignés sous les bannières, coffres de bois, râteliers,
    tables et bancs au milieu autour du foyer."""
    p = _piece("barracks", kind="room", size=(2, 1, 1))
    hall(p, [("west", (0, 0, 0)), ("east", (1, 0, 0))], height=8, skin=skin_forge)
    for x in (8, 16, 24):
        rib(p, "x", x, 0, 15, F, F + 8)
    for i, x in enumerate((3, 5, 11, 13, 19, 21, 27, 29)):
        stone_bed(p, x, F + 1, 3, "north", ("red", "brown", "gray")[i % 3])
        stone_bed(p, x, F + 1, 12, "south", ("brown", "gray", "red")[i % 3])
    for x in (4, 12, 20, 28):
        for z in (1, 14):
            p.set(x, F + 1, z, BARREL)
            p.set(x, F + 2, z, LANTERN_STAND)
        banner_decor(p, f"barracks_banner_{x}", x, F + 7, 1, "south", length=3, variant=x % 3)
    for x0 in (9, 17, 25):
        rack(p, x0, 1, x0 + 1, 1, F + 1, (0, 1))
    table(p, 6, 7, 10, 8, F + 1)
    table(p, 21, 7, 25, 8, F + 1)
    brazier(p, 15, F + 1, 7)
    brazier(p, 16, F + 1, 8)
    for x in (8, 24):  # braseros de lave au pied des arcs, contre les murs
        brazier(p, x, F + 1, 7 if x == 8 else 8, "lava")
    for i, x in enumerate((6, 18, 26)):  # tentures sur le mur sud, entre les lits
        banner_decor(p, f"barracks_tenture_{i}", x, F + 6, 14, "north", length=4, variant=(i + 1) % 4)
    for x in (12, 19):
        hang(p, x, 7, F + 9, 3)
    collapse(p, "barracks_collapse", (18, F + 1, 5), (19, F + 3, 10), radius=4, chance=0.6, clear_seconds=25)
    ambush(p, "barracks_wave", [(8, F + 1, 5), (16, F + 1, 10), (24, F + 1, 5), (12, F + 1, 10)],
           [("squire", 2, 1), ("bulwark", 1, 1), ("pikeman", 1, 1)])
    return finish(p)


def chasm_bridge():
    return _chasm_bridge(_piece)


def great_forge():
    return _great_forge(_piece)


def heart_camp():
    """Bivouac de repos : foyer cerné de bancs de pierre, couchages, réserves, râtelier ; aucun piège, aucun ennemi."""
    p = _piece("heart_camp", kind="room", role="rest", slot="rest")
    hall(p, [("south", (0, 0, 0)), ("north", (0, 0, 0))], height=7, skin=skin_forge)
    for x, z in rect(6, 9, 6, 9):  # foyer : margelle de basalte, braises
        edge = x in (6, 9) or z in (6, 9)
        p.set(x, F, z, BASALT_POL if edge else BASALT_SMOOTH)
        if not edge:
            p.set(x, F + 1, z, campfire())
    for x in (6, 9):
        for z in (6, 9):
            p.set(x, F + 1, z, BRONZE_CHISELED)
    for x in range(6, 10):  # bancs de tuf taillé
        p.set(x, F + 1, 4, stairs("tuff_brick", "north"))
        p.set(x, F + 1, 11, stairs("tuff_brick", "south"))
    for z in range(7, 9):
        p.set(4, F + 1, z, stairs("tuff_brick", "west"))
        p.set(11, F + 1, z, stairs("tuff_brick", "east"))
    for x, z in ((4, 5), (11, 5), (4, 10), (11, 10)):  # accoudoirs de basalte aux bouts des bancs
        p.set(x, F + 1, z, BASALT_POL)
    for i, z in enumerate((2, 6, 10)):  # couchettes de pierre contre le mur ouest
        stone_bed(p, 2, F + 1, z + 1, "north", ("red", "brown", "gray")[i])
    for x, z in ((14, 2), (13, 2), (14, 12), (14, 13)):  # réserves : caisses de bronze et jarres
        p.set(x, F + 1, z, BRONZE_BLOCK if (x + z) % 2 else CU_CHISELED_WEA)
    p.set(14, F + 2, 2, LANTERN_STAND)
    rack(p, 14, 6, 14, 9, F + 1, (-1, 0))
    for x, z in ((1, 1), (14, 14)):
        brazier(p, x, F + 1, z, "lava")
    for i, (x, z, f) in enumerate(((1, 8, "east"), (14, 4, "west"), (14, 11, "west"))):  # tentures
        banner_decor(p, f"camp_banner_{i + 1}", x, F + 6, z, f, length=4, variant=i + 2)
    for x, z in ((4, 4), (11, 11)):
        hang(p, x, z, F + 8, 2)
    banner_decor(p, "camp_banner", 12, F + 6, 1, "south", length=3, variant=1)
    zone_decor(p, "camp_embers", "embers", (6, F + 1, 6), (9, F + 5, 9), 0.6)
    rest_point(p, "camp_rest", 7, F + 1, 12, radius=7)
    return finish(p)


def captain_hall():
    return _captain_hall(_piece)


def _heart_face(p, x, y, z, normal):
    """Parement des massifs du grand escalier : maçonnerie à bandeaux, frettes de cuivre au ras des marches."""
    if normal == (0, -1, 0):
        return DEEP_TILES if (x + z) % 2 else TUFF_POL
    if (y - FLOOR) % 8 == 0:
        return TUFF_BRICKS_CHISELED
    if (y - FLOOR) % 8 == 4 and (x + z) % 3 == 0:
        return CU_CHISELED_OX
    return masonry(p, x, y, z)


HEART_STAIRS = {
    "mass": lambda p, x, y, z: TUFF_BRICKS, "face": _heart_face, "skin": skin_forge,
    "step": "tuff_brick", "flat": lambda p, x, z: TUFF_BRICKS_CHISELED if (x + z) % 4 == 0 else TUFF_POL,
    "band": TUFF_BRICKS_CHISELED, "arch_mat": "tuff_brick", "rail": wall("tuff_brick"), "fire": "lava",
}


def heart_stairs():
    """Grand escalier du Cœur : vestibule sous un arc, volée centrale vers le palier médian, volées de retour le long
    des murs, galerie au-dessus de l'entrée et pont en arc jusqu'à la porte haute ; maçonnerie à frettes de cuivre,
    braseros de lave, bannières pendues dans la cage, chevaliers de garde sur le palier."""
    p = _piece("heart_stairs", kind="vertical", slot="climb", size=(1, 2, 1), directed=True, style="stairs")
    stairhall.build(p, HEART_STAIRS)
    stairhall.lights(p, HEART_STAIRS)
    for x, f in ((2, "east"), (13, "west")):  # chevaliers de garde aux angles du palier médian
        statue(p, x, stairhall.MID + 1, 2, f)
    for i, x in enumerate((1, 14)):
        banner_decor(p, f"stairs_banner_{i}", x, p.h - 7, 8, "east" if x == 1 else "west", length=8, variant=i,
                     scale=1.5)
    chain_decor(p, "stairs_chain", 7, p.h - 6, 11, 6, scale=1.5)
    stairhall.balustrade(p, HEART_STAIRS)
    ambush(p, "stairs_wave", [(7, stairhall.MID + 1, 3), (2, stairhall.TOP + 1, 14), (8, stairhall.TOP + 1, 10)],
           [("squire", 1, 1), ("pikeman", 1, 1)])
    return finish(p)


def pieces():
    return [forge_passage(), forge_passage_embers(), armory(), barracks(), chasm_bridge(), great_forge(),
            heart_camp(), captain_hall(), heart_stairs(), heart_vault(), heart_reliquary()]
