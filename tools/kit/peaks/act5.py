"""Acte 5, le Sommet : dernier escalier monumental à ciel ouvert, sanctuaire de repos, arène du boss (module
`act5_arena`) à ciel ouvert et cercle de monolithes.
"""
from .act4 import flank_stairs
from .act5_arena import summit_arena as _arena
from .analysis import finish
from .ascent_lib import big_brazier, bracket_banner, drop, ice, roughen, safe_parapet, snow_cover
from .lib import *  # noqa: F401,F403
from .lib import _mix
from . import stairhall

ACT = "summit"


def _piece(pid, kind, role="combat", size=(1, 1, 1), slot="liaison", directed=False, weight=10, max_count=0,
           style="stairs"):
    return Piece(pid, kind, role, act=ACT, slot=slot, style=style, directed=directed, weight=weight,
                 max_count=max_count, size=size)


def summit_stairs():
    """Dernier escalier : cage de basalte à ciel ouvert, plan monumental (volée centrale, palier aux chevaliers,
    volées de retour, pont en arc), disque de bronze au-dessus de la porte haute, bannières géantes, braises qui
    montent vers le ciel : on monte vers la lumière."""
    sh = stairhall
    p = _piece("summit_stairs", "vertical", slot="climb", size=(1, 2, 1), directed=True, max_count=1)
    sh.build(p, sh.SUMMIT)
    sh.lights(p, sh.SUMMIT)
    for x, f in ((2, "east"), (13, "west")):
        statue(p, x, sh.MID + 1, 2, f)
    for x in range(5, 11):  # disque de bronze au-dessus de la porte haute
        for y in range(sh.TOP + 7, sh.TOP + 11):
            d = abs(x - 7.5) + abs(y - sh.TOP - 8.5)
            p.set(x, y, 0, AMBER_DENSE if d < 1.5 else (BRONZE_CHISELED if d < 3 else TUFF_BRICKS_CHISELED))
    for i, z in enumerate((5, 11)):
        bracket_banner(p, f"summit_banner_{i}", 1, p.h - 4, z, "east", length=9, variant=(0, 3)[i], scale=1.5)
        bracket_banner(p, f"summit_banner_{i + 2}", 14, p.h - 4, z, "west", length=9, variant=(3, 0)[i], scale=1.5)
    sh.balustrade(p, sh.SUMMIT)
    sh.drifts(p, (1, FLOOR + 1, 1, 14, p.h - 2, 14), salt=4, deep=2)
    zone_decor(p, "summit_embers", "embers", (6, sh.MID + 2, 3), (9, sh.TOP + 8, 8), 1.0)
    return finish(p)


def summit_shrine():
    """Sanctuaire du sommet, à ciel ouvert : cour dallée en cercles autour d'une vasque de lave, abside sous un arc
    trapu où se dresse la stèle du fragment 5, vide et parapet à l'est, grande porte de l'arène au nord gardée par
    deux chevaliers et deux bannières. Dernier repos avant le boss (aucun piège, aucun ennemi)."""
    p = _piece("summit_shrine", "antechamber", role="rest", slot="rest", max_count=1, style="shrine")
    p.solid()
    court = rect(3, 11, 1, 14)
    void = rect(13, 14, 5, 12)
    rail = {(12, z) for z in range(5, 13)}
    for x, z in sorted(court | rail):
        for y in range(FLOOR + 1, p.h - 1):
            p.set(x, y, z, AIR)
        p.set(x, p.h - 1, z, BARRIER)
    drop(p, void)
    for x, z in sorted(court):
        d = ((x - 7) ** 2 + (z - 8) ** 2) ** 0.5
        st = (TUFF_BRICKS_CHISELED if 2.5 <= d < 3.3 else (CU_OXIDIZED if 4.6 <= d < 5.3 else (
            BRONZE if d < 2.5 else worn_floor(p, x, z))))
        p.set(x, FLOOR, z, st)
    for x, z in rail:
        p.set(x, FLOOR, z, TUFF_BRICKS)
    for x, z in rect(1, 2, 6, 10):  # abside ouest
        for y in range(FLOOR + 1, FLOOR + 8):
            p.set(x, y, z, AIR)
        p.set(x, FLOOR, z, TUFF_BRICKS_CHISELED)
    p.skin(skin_masonry, (0, 0, 0, 15, FLOOR + 9, 15))
    p.skin(skin_rock)
    p.fill(15, 0, 5, 15, p.h - 1, 12, BARRIER)
    p.exit("south", (0, 0, 0), depth=1)
    p.exit("north", (0, 0, 0), depth=1)
    roughen(p, (1, FLOOR + 7, 1, 14, p.h - 2, 14), FLOOR + 7, salt=13)
    p.skin(skin_rock)
    rib(p, "x", 3, 5, 11, FLOOR, FLOOR + 8)
    for z in range(6, 11):
        p.set(2, FLOOR + 1, z, TUFF_BRICKS_CHISELED)
    p.set(1, FLOOR + 1, 8, TUFF_BRICKS_CHISELED)
    fragment(p, "fragment_5", 5, 2, FLOOR + 2, 8, "east")
    for z in (6, 10):
        p.set(2, FLOOR + 2, z, LANTERN_STAND)
    cells = [(0, FLOOR + 3 + (k % 2), 6 + k) for k in range(5)]
    cells = [c for c in cells if full_cube(p.get(*c)) and p.is_air(1, c[1], c[2])]
    if cells:
        vein(p, "apse_vein", cells, (1, 0, 0), scale=1.2, variant=3)
    chain_decor(p, "apse_chain", 1, FLOOR + 7, 8, 3)
    big_brazier(p, 7, FLOOR + 1, 8, height=1)  # vasque de lave au centre de la cour (feu de repos)
    rest_point(p, "shrine_rest", 7, FLOOR + 1, 12, radius=6)
    zone_decor(p, "shrine_embers", "embers", (6, FLOOR + 3, 7), (8, FLOOR + 9, 9), 0.8)
    # Grande porte de l'arène : pilastres, linteau à clés de bronze, chevaliers de garde, bannières.
    for x in (3, 4, 11, 12):
        for y in range(FLOOR + 1, FLOOR + 11):
            p.set(x, y, 0, BASALT_POL if (y - FLOOR) % 4 else TUFF_BRICKS_CHISELED)
    for x in range(3, 13):
        for y in (FLOOR + 9, FLOOR + 10):
            p.set(x, y, 0, TUFF_BRICKS_CHISELED if y == FLOOR + 9 else TUFF_POL)
        p.set(x, FLOOR + 11, 1, stairs("tuff_brick", "north", "top"))
    p.set(7, FLOOR + 8, 0, BRONZE_CHISELED)
    p.set(8, FLOOR + 8, 0, BRONZE_CHISELED)
    statue(p, 3, FLOOR + 1, 3, "south")
    statue(p, 12, FLOOR + 1, 3, "south")
    for i, x in enumerate((5, 10)):
        banner_decor(p, f"gate_banner_{i}", x, FLOOR + 10, 1, "south", length=4, variant=0)
    safe_parapet(p, rail, FLOOR + 1, post_every=3)  # côté est : parapet sur le vide
    for z in (5, 12):
        p.set(12, FLOOR + 1, z, TUFF_BRICKS_CHISELED)
        p.set(12, FLOOR + 2, z, LANTERN_STAND)
    for x, z in ((4, 13), (10, 13)):
        brazier(p, x, FLOOR + 1, z)
    ice(p, (1, FLOOR + 5, 1, 14, p.h - 2, 14), chance=0.03, salt=14)
    snow_cover(p, (1, FLOOR + 2, 1, 14, p.h - 2, 14), chance=0.7, salt=15, blocks=0.3)
    for x, z in sorted(court):
        if p.get(x, FLOOR + 1, z) == AIR and not p.near_door(x, z, 1) and _mix(p.seed, x, z, 16) < 0.35 and (
                x in (3, 11) or z in (13, 14)):
            p.set(x, FLOOR + 1, z, SNOW_LAYER)
    zone_decor(p, "shrine_mist", "mist", (13, 1, 5), (14, FLOOR + 2, 12), 1.5)
    return finish(p)


def summit_arena():
    p = _piece("summit_arena", "boss", role="boss", slot="signature", size=(3, 2, 3), directed=True, max_count=1,
               style="arena")
    return finish(_arena(p))


def pieces():
    return [summit_stairs(), summit_shrine(), summit_arena()]
