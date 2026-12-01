"""Acte 1, le Seuil : terrasse au pied de la porte monumentale, passages gardés, hall des colosses.

Décor complet : c'est la première impression du donjon.
"""
from .analysis import finish
from .common import ambush, corridor, grand, outdoor
from .ascent_lib import bracket_banner
from .kitb import mannequin, rack
from .lib import *  # noqa: F401,F403
from .lib import _mix

ACT = "threshold"


def _piece(pid, kind="corridor", role="combat", size=(1, 1, 1), slot="liaison", group=None, directed=False,
           weight=10, max_count=0, style="hall"):
    return Piece(pid, kind, role, act=ACT, slot=slot, style=style, group=group, directed=directed, weight=weight,
                 max_count=max_count, size=size)


def runner(p, cells, y=FLOOR):
    """Allée d'honneur : dalles de tuf ciselé et de bronze, bordées de cuivre oxydé."""
    cells = set(cells)
    for x, z in sorted(cells):
        border = any((x + dx, z + dz) not in cells for dx, dz in N4)
        p.set(x, y, z, CU_OXIDIZED if border else (BRONZE if (x + z) % 4 == 0 else TUFF_BRICKS_CHISELED))


# ---------------------------------------------------------------- départ
def gate():
    """Terrasse au pied de la porte monumentale taillée dans la falaise : façade à linteau massif épaulée de
    contreforts, paroi large (falaise à l'est sur toute la longueur, épaulement de roche en gradins à l'ouest),
    chevaliers de garde, braseros, à-pic vers les nuages à l'ouest et au sud, ciel ouvert."""
    p = _piece("gate", kind="start", role="rest", slot="gate", size=(1, 2, 2), directed=True, max_count=1,
               style="gate")
    p.solid()
    terrace = rect(1, 13, 6, 27) - rect(1, 2, 12, 27)
    shoulder = {12: None, 13: None, 14: 20, 15: 16, 16: 11, 17: 6}  # épaulement ouest : hauteur par rangée (None : plein)
    drop = rect(1, 2, 18, 30) | rect(1, 14, 28, 30)
    outdoor(p, terrace, FLOOR)
    for z, rise in shoulder.items():
        for x in (1, 2):
            if rise is None:
                continue
            top = FLOOR + rise - (2 if x == 1 else 0) + int(p.noise(x, 0, z, 2, 41) * 3)
            for y in range(top + 1, p.h - 1):
                p.set(x, y, z, AIR)
            p.set(x, p.h - 1, z, BARRIER)
            if x == 1:  # la paroi du bord suit l'épaulement : pas de lame de roche d'un bloc dressée dans le ciel
                p.fill(0, top + 2, z, 0, p.h - 1, z, BARRIER)
    for x, z in sorted(drop):
        for y in range(1, p.h - 1):
            p.set(x, y, z, AIR)
        p.set(x, 0, z, SNOW_BLOCK if _mix(p.seed, x, z) < 0.5 else POWDER_FREE_ICE)
    sky(p, drop, p.h - 1)
    for x, z in sorted(terrace):  # falaise est : surplombs irréguliers
        if x == 13:
            for y in range(FLOOR + 4, p.h - 1):
                if p.noise(14, y, z, 4, 31) > 0.55:
                    p.set(14, y, z, AIR)
                    p.set(14, p.h - 1, z, BARRIER)
    p.skin(skin_rock)
    p.fill(0, 0, 18, 0, p.h - 1, 31, BARRIER)  # coin sud-ouest compris : aucune colonne de roche isolée dans le ciel
    p.fill(1, 0, 31, 14, p.h - 1, 31, BARRIER)
    for z in range(12, 28):
        p.set(3, FLOOR, z, TUFF_BRICKS)
    parapet(p, {(3, z) for z in range(18, 28)} | {(x, 27) for x in range(3, 14)}, FLOOR + 1)
    for x, z in rect(4, 13, 27, 27):
        p.set(x, FLOOR, z, TUFF_BRICKS)
    # Porte : tunnel jusqu'au bord, renfoncement en arc trapu, façade à linteau massif.
    p.exit("north", (0, 0, 0), depth=3)
    for y in range(FLOOR + 1, FLOOR + 11):
        lo, hi = (3, 12) if y <= FLOOR + 8 else ((4, 11) if y == FLOOR + 9 else (5, 10))
        for x in range(lo, hi + 1):
            for z in (3, 4, 5):
                p.set(x, y, z, AIR)
    for x in range(3, 13):
        for z in (3, 4, 5):
            p.set(x, FLOOR, z, TUFF_BRICKS if 5 <= x <= 10 else TUFF_POL)
    for z in (3, 4, 5):
        p.set(3, FLOOR + 9, z, stairs("tuff_brick", "east", "top"))
        p.set(12, FLOOR + 9, z, stairs("tuff_brick", "west", "top"))
        p.set(4, FLOOR + 10, z, stairs("tuff_brick", "east", "top"))
        p.set(11, FLOOR + 10, z, stairs("tuff_brick", "west", "top"))
    for x in range(1, 15):  # façade (z = 5 hors du renfoncement)
        for y in range(FLOOR + 1, FLOOR + 19):
            if p.get(x, y, 5) == AIR:
                continue
            if x in (1, 2, 13, 14):
                state = TUFF_BRICKS_CHISELED if (y - FLOOR) % 5 == 0 else BASALT_POL
            elif FLOOR + 12 <= y <= FLOOR + 14:
                state = BRONZE_CHISELED if x in (7, 8) and y == FLOOR + 13 else (
                    TUFF_BRICKS_CHISELED if y == FLOOR + 12 else TUFF_POL)
            else:
                state = masonry(p, x, y, 5)
            p.set(x, y, 5, state)
    for x in range(2, 14):
        p.set(x, FLOOR + 15, 6, stairs("tuff_brick", "north", "top") if p.get(x, FLOOR + 15, 6) == AIR else
              p.get(x, FLOOR + 15, 6))
    for y in (FLOOR + 3, FLOOR + 7):
        niche_lamp(p, 2, y, 4, (1, 0))
        niche_lamp(p, 13, y, 4, (-1, 0))
    for x in (2, 13):
        statue(p, x, FLOOR + 1, 8, "south")
    for x in (4, 11):
        brazier(p, x, FLOOR + 1, 7)
    for x in (1, 2, 12, 13):  # contreforts de la façade : la porte s'adosse à une paroi large
        for y in range(FLOOR + 1, FLOOR + 14):
            if p.get(x, y, 6) == AIR:
                p.set(x, y, 6, TUFF_BRICKS_CHISELED if (y - FLOOR) % 5 == 0 else BASALT_POL)
        if p.get(x, FLOOR + 14, 6) == AIR:
            p.set(x, FLOOR + 14, 6, stairs("tuff_brick", "north"))
    for z in (19, 25):
        p.set(3, FLOOR + 1, z, TUFF_BRICKS_CHISELED)
        p.set(3, FLOOR + 2, z, LANTERN_STAND)
    for x in (6, 11):
        p.set(x, FLOOR + 1, 27, TUFF_BRICKS_CHISELED)
        p.set(x, FLOOR + 2, 27, LANTERN_STAND)
    runner(p, rect(6, 9, 6, 26))
    for z in (9, 15, 21):
        lava_grate(p, 12, FLOOR, z)
    cells = [c for c in vein_line(p, 14, FLOOR + 5, 12, (-1, 0, 0), length=9, seed=4)]
    if cells:
        vein(p, "cliff_vein", cells, (-1, 0, 0))
    banner_decor(p, "gate_banner_w", 4, FLOOR + 14, 6, "south", length=8, variant=1)
    banner_decor(p, "gate_banner_e", 11, FLOOR + 14, 6, "south", length=8, variant=1)
    chain_decor(p, "gate_chain_w", 6, FLOOR + 10, 4, 3)
    chain_decor(p, "gate_chain_e", 9, FLOOR + 10, 4, 3)
    zone_decor(p, "gate_mist_w", "mist", (1, 1, 18), (2, FLOOR + 1, 30), 2.0)
    zone_decor(p, "gate_mist_s", "mist", (1, 1, 28), (14, FLOOR + 1, 30), 2.0)
    for x, z in ((6, 21), (9, 21), (6, 24), (9, 24)):
        p.point("player_spawns", x, FLOOR + 1, z)
    rest_point(p, "gate_rest", 8, FLOOR + 1, 22, radius=6)
    return finish(p)


# ---------------------------------------------------------------- liaisons
def _passage(pid, ribs=(3, 7, 12)):
    p = _piece(pid, group="threshold_passage", weight=12)
    p.solid()
    room(p, rect(5, 10, 1, 14), FLOOR, 7)
    for x0 in (2, 11):  # alcôves des gardiens
        room(p, rect(x0, x0 + 2, 6, 8), FLOOR, 8)
    p.exit("south", (0, 0, 0), depth=1)
    p.exit("north", (0, 0, 0), depth=1)
    for z in ribs:
        rib(p, "z", z, 5, 10, FLOOR, FLOOR + 7)
    statue(p, 3, FLOOR + 1, 7, "east")
    statue(p, 12, FLOOR + 1, 7, "west")
    runner(p, rect(6, 9, 0, 15))
    for z in (5, 10):
        niche_lamp(p, 4, FLOOR + 4, z, (1, 0))
        niche_lamp(p, 11, FLOOR + 4, z, (-1, 0))
    return p


def threshold_passage():
    p = _passage("threshold_passage")
    for z in (3, 12):
        hang(p, 7, z, FLOOR + 7, 1)
        hang(p, 8, z, FLOOR + 7, 1)
    ambush(p, "passage_wave", [(7, FLOOR + 1, 5), (8, FLOOR + 1, 10)], [("squire", 2, 1)])
    return finish(p)


def threshold_passage_collapsed():
    p = _passage("threshold_passage_collapsed", ribs=(3, 12))
    for x, z in rect(5, 10, 4, 11):  # dalles fendues, éboulis contre les murs
        if _mix(p.seed, x, z) < 0.4:
            p.set(x, FLOOR, z, DEEP_TILES_CRACKED)
    for x, z, h in ((5, 9, 2), (5, 10, 1), (10, 5, 1), (10, 4, 2), (5, 11, 1)):
        for y in range(FLOOR + 1, FLOOR + 1 + h):
            p.set(x, y, z, COBBLED)
    p.set(10, FLOOR + 3, 4, slab("cobbled_deepslate"))
    p.set(5, FLOOR + 3, 9, slab("cobbled_deepslate"))
    collapse(p, "ceiling_falls", (6, FLOOR + 1, 6), (9, FLOOR + 3, 9), radius=4, telegraph_seconds=2.5)
    zone_decor(p, "dust", "embers", (6, FLOOR + 4, 6), (9, FLOOR + 6, 9), 0.5)
    ambush(p, "rubble_wave", [(7, FLOOR + 1, 12), (8, FLOOR + 1, 3)], [("hound", 2, 1)])
    return finish(p)


def threshold_bend():
    p = _piece("threshold_bend", weight=8)
    corridor(p, ["south", "east"], height=7)
    statue(p, 5, FLOOR + 1, 5, "south")
    runner(p, rect(7, 8, 7, 15) | rect(7, 15, 7, 8))
    brazier(p, 10, FLOOR + 1, 10)
    niche_lamp(p, 3, FLOOR + 4, 8, (1, 0))
    niche_lamp(p, 8, FLOOR + 4, 3, (0, 1))
    banner_decor(p, "bend_banner", 9, FLOOR + 7, 4, "south", length=5, variant=2)
    return finish(p)


def threshold_guardroom():
    """Corps de garde : piliers gravés, râteliers, table des gardes, porte-pavois en faction."""
    p = _piece("threshold_guardroom", kind="junction", weight=8)
    p.solid()
    room(p, rect(2, 13, 1, 14), FLOOR, 8)
    p.exit("south", (0, 0, 0), depth=1)
    p.exit("north", (0, 0, 0), depth=1)
    p.exit("east", (0, 0, 0), depth=2)
    for x, z in ((4, 4), (10, 4), (4, 10), (10, 10)):
        pillar(p, x, z, 2, FLOOR + 1, FLOOR + 8)
    for z0 in (2, 9):  # râteliers d'armes contre le mur ouest, bannières sous consoles au-dessus
        rack(p, 2, z0, 2, z0 + 4, FLOOR + 1, (1, 0))
    for i, z in enumerate((4, 11)):
        bracket_banner(p, f"guard_banner_{i}", 2, FLOOR + 7, z, "east", length=3, variant=i)
    for x, z, f in ((3, 13, "east"), (3, 1, "east")):
        mannequin(p, x, FLOOR + 1, z, f, variant=z)
    for x, z in rect(6, 9, 6, 9):  # table des gardes : plateau de pierre, carte gravée de bronze
        edge = x in (6, 9) or z in (6, 9)
        p.set(x, FLOOR + 1, z, slab("polished_tuff", "top") if edge else BRONZE_CHISELED)
    for x, z in ((6, 6), (9, 6), (6, 9), (9, 9)):
        p.set(x, FLOOR + 1, z, BASALT_POL)
    p.set(7, FLOOR + 2, 7, LANTERN_STAND)
    p.set(8, FLOOR + 2, 8, LANTERN_STAND)
    for x, z in ((12, 3), (12, 12)):  # chevaliers en faction de part et d'autre de la sortie est
        statue(p, x, FLOOR + 1, z, "west")
    for x in (5, 10):  # braseros contre le mur nord, hors du passage
        brazier(p, x - (1 if x == 5 else -1), FLOOR + 1, 1, "lava")
    runner(p, rect(6, 9, 1, 3) | rect(6, 9, 12, 14) | rect(11, 14, 6, 9))
    hang(p, 4, 7, FLOOR + 9, 3)
    hang(p, 11, 8, FLOOR + 9, 3)
    for z in (3, 12):
        niche_lamp(p, 14, FLOOR + 4, z, (-1, 0))
    chain_decor(p, "guard_chain", 7, FLOOR + 8, 10, 3)
    ambush(p, "guard_wave", [(7, FLOOR + 1, 5), (8, FLOOR + 1, 11), (13, FLOOR + 1, 7)],
           [("squire", 2, 1), ("bulwark", 1, 1)])
    return finish(p)


# ---------------------------------------------------------------- signature
def hall_of_colossi():
    """Hall des colosses : nef de 26 blocs sous voûte, chevaliers colossaux de part et d'autre, piliers gravés,
    grand escalier axial vers la sortie haute, bannières et grandes chaînes, filons ambrés ; stèle du fragment 1."""
    p = _piece("hall_of_colossi", kind="room", slot="signature", size=(3, 2, 3), directed=True, max_count=1)
    grand(p, ("south", (1, 0, 2)), ("north", (1, 1, 0)), height=26, nave=rect(4, 43, 1, 46), stair_x=(19, 28))
    top = FLOOR + 27  # plafond
    for i, z in enumerate((12, 24, 36)):
        statue(p, 8, FLOOR + 1, z, "east", colossal=True)
        statue(p, 39, FLOOR + 1, z, "west", colossal=True)
        for x, n in ((3, (1, 0, 0)), (44, (-1, 0, 0))):
            cells = vein_line(p, x, FLOOR + 17, z - 3, n, length=7, seed=i * 2 + (x > 20))
            if cells:
                vein(p, f"vein_{i}_{'w' if x < 20 else 'e'}", cells, n, scale=1.5, variant=i)
    for x0 in (14, 31):
        for z0 in (17, 29, 41):
            pillar(p, x0, z0, 3, FLOOR + 1, top - 1)
            facing = "east" if x0 < 20 else "west"
            bx = x0 + 3 if x0 < 20 else x0 - 1
            banner_decor(p, f"banner_{x0}_{z0}", bx, top - 3, z0 + 1, facing, length=12, variant=(z0 // 12) % 3,
                         scale=1.5)
            p.set(bx, top - 2, z0 + 1, CU_CHISELED_OX)
    for z in (17, 29, 41):  # appliques ambrées dans les murs entre les colosses
        for x, n in ((3, (1, 0)), (44, (-1, 0))):
            for y in (FLOOR + 4, FLOOR + 11):
                niche_lamp(p, x, y, z, n)
    runner(p, rect(20, 27, 20, 46))
    for x, z in rect(22, 25, 30, 32):  # estrade de la stèle, dans l'axe
        p.set(x, FLOOR + 1, z, TUFF_BRICKS_CHISELED if z == 31 else stairs("polished_tuff", "north" if z == 30 else "south"))
    fragment(p, "fragment_1", 1, 23, FLOOR + 2, 31, "south")
    for z in (24, 36, 44):
        brazier(p, 18, FLOOR + 1, z)
        brazier(p, 29, FLOOR + 1, z)
    for x in (16, 31):
        brazier(p, x, FLOOR + CELL + 1, 2, "lava")
    for i, (x, z) in enumerate(((21, 26), (26, 26), (21, 38), (26, 38), (23, 44))):
        chain_decor(p, f"great_chain_{i}", x, top - 1, z, 14 if i < 4 else 10, scale=2.0)
    for x, z in ((20, 32), (27, 32), (20, 43), (27, 43)):
        hang(p, x, z, top, 6)
    for x in range(15, 33, 4):  # mur sous le balcon : appliques
        if not 19 <= x <= 28:
            niche_lamp(p, x, FLOOR + 6, 4, (0, 1))
    zone_decor(p, "hall_dust", "embers", (17, FLOOR + 1, 20), (30, FLOOR + 12, 46), 1.5)
    zone(p, "hall_entry", (20, FLOOR + 1, 40), (27, FLOOR + 1, 44), ["hall_wave"])
    ambush(p, "hall_wave", [(20, FLOOR + 1, 26), (27, FLOOR + 1, 26), (13, FLOOR + 1, 24), (34, FLOOR + 1, 24)],
           [("squire", 3, 1), ("bulwark", 2, 1)], trigger="linked", extra_links=["hall_wave_2"])
    ambush(p, "hall_wave_2", [(20, FLOOR + CELL + 1, 2), (27, FLOOR + CELL + 1, 2), (23, FLOOR + 1, 21)],
           [("pikeman", 3, 1)], trigger="linked")
    return finish(p)


def pieces():
    return [gate(), threshold_passage(), threshold_passage_collapsed(), threshold_bend(), threshold_guardroom(),
            hall_of_colossi()]
