"""Acte 4, l'Ascension : escaliers taillés à flanc de falaise, corniches extérieures face au vide, vent et neige,
grande corniche des nuages (module `act4_cloud`).

Pièces extérieures : ciel en barrières en haut de la pièce, à-pic fermé par un mur de barrières au bord (vue),
parapets brisés mais sûrs (moignon de dalle et barrières), falaise irrégulière (alcôves, saillies, strates).
Les variantes enneigées sont le miroir (est <-> ouest) de la pièce de base, avec plus de neige, de glace et
d'autres accessoires.
"""
from .act4_cloud import cloud_ledge
from .analysis import finish
from .ascent_lib import (bracket_banner, drop, flight, ice, mirror_x, outcrops, retaining, roughen, safe_parapet,
                         snow_cover)
from .common import ambush, ascent_cache, eyrie
from .lib import *  # noqa: F401,F403
from .lib import _mix
from . import stairhall

ACT = "ascent"


def _piece(pid, kind="corridor", role="combat", size=(1, 1, 1), slot="liaison", group=None, directed=False,
           weight=10, max_count=0, style="ledge"):
    return Piece(pid, kind, role, act=ACT, slot=slot, style=style, group=group, directed=directed, weight=weight,
                 max_count=max_count, size=size)


def flagstones(p, cells, y=FLOOR):
    """Dallage de corniche : grandes dalles de tuf poli à joints de deepslate, dalles fendues, bord ciselé."""
    for x, z in sorted(cells):
        r = _mix(p.seed, x, z, 61)
        if p.near_door(x, z, 0):
            continue
        if (x + 2 * z) % 7 == 0 or (2 * x - z) % 9 == 0:
            st = DEEP_TILES if r < 0.7 else DEEP_TILES_CRACKED
        else:
            st = TUFF_POL if r < 0.55 else (TUFF_BRICKS if r < 0.8 else (COBBLED if r < 0.92 else TUFF))
        p.set(x, y, z, st)


# ---------------------------------------------------------------- corniche
def corniche(p, sides, left, right, roof=(), salt=0):
    """Corniche 1 x 1 x 1 : chemin de `left(z)` à `right(z)` (falaise à l'est, vide à l'ouest), parapet à
    left - 1, à-pic au-delà jusqu'au mur de barrières x = 0 ; `roof` : cases z où la falaise couvre le chemin
    (galerie taillée). Rend les cases du chemin."""
    p.solid()
    path, rail, void = set(), set(), set()
    for z in range(1, 15):
        lo, hi = left(z), right(z)
        path |= {(x, z) for x in range(lo, hi + 1)}
        void |= {(x, z) for x in range(1, lo)}
    for side in sides:
        path |= {"north": rect(5, 10, 1, 2), "south": rect(5, 10, 13, 14), "east": rect(11, 14, 5, 10)}.get(side, set())
    void -= path
    rail = {(x, z) for x, z in void if any((x + a, z + b) in path for a in (-1, 0, 1) for b in (-1, 0, 1))}
    void -= rail
    for x, z in sorted(path | rail):
        top = p.h - 2
        if z in roof or x >= right(z) - 1:
            top = FLOOR + 6 + int(p.noise(x, 0, z, 3, salt + 9) * 3) if z in roof or x >= right(z) else top
        for y in range(FLOOR + 1, top + 1):
            p.set(x, y, z, AIR)
        if top == p.h - 2:
            p.set(x, p.h - 1, z, BARRIER)
    p.open_sky = True
    flagstones(p, path)
    drop(p, void)
    for z in range(0, 16):  # crête de la falaise : dents sous le ciel (barrières au bord de la pièce)
        for x in range(right(min(max(z, 1), 14)) + 1, 16):
            if z in (0, 15) and x < 13:
                continue
            crest = p.h - 2 - int(p.noise(x, 0, z, 3, salt + 13) * 6)
            edge = x == 15 or z in (0, 15)
            for y in range(crest, p.h - 1):
                p.set(x, y, z, BARRIER if edge else AIR)
            p.set(x, p.h - 1, z, BARRIER)
    p.skin(skin_rock)
    p.fill(0, 0, 1, 0, p.h - 1, 14, BARRIER)
    for x, z in rail:
        p.set(x, FLOOR, z, TUFF_BRICKS)
    for side in sides:
        p.exit(side, (0, 0, 0), depth=1 if side != "east" else 3)
    roughen(p, (6, FLOOR + 3, 1, 14, p.h - 2, 14), FLOOR + 3, salt=salt)
    outcrops(p, (5, FLOOR + 7, 1, 14, p.h - 3, 14), FLOOR + 7, salt=salt + 1)
    p.skin(skin_rock)
    return path, rail, void


def _ledge_common(p, path, rail, void, broken, snow_chance, salt):
    safe_parapet(p, rail, FLOOR + 1, broken=broken, salt=salt)
    snow_cover(p, (1, FLOOR + 2, 1, 14, p.h - 2, 14), chance=0.6, salt=salt, blocks=0.25)
    snow_cover(p, (1, FLOOR + 1, 1, 14, FLOOR + 1, 14), chance=snow_chance, salt=salt + 1)
    lo = min(x for x, _ in void) if void else 1
    hi = max(x for x, _ in void) if void else 3
    zone_decor(p, "ledge_mist", "mist", (lo, 1, 1), (hi, FLOOR + 2, 14), 1.8)


def _cliff_vein(p, mid, x, y, z, length, seed, variant=0):
    cells = vein_line(p, x, y, z, (-1, 0, 0), length=length, seed=seed)
    if cells:
        vein(p, mid, cells, (-1, 0, 0), variant=variant)


def ledge_path():
    """Corniche : belvédère en saillie sur le vide, chevalier de garde dans une alcôve de la falaise, bannières
    déchirées sous le surplomb, braseros, filon ambré dans la roche."""
    p = _piece("ledge_path", group="ledge_path")
    left = lambda z: 3 if 6 <= z <= 9 else 5  # noqa: E731
    right = lambda z: 11 if 6 <= z <= 10 else 10  # noqa: E731
    path, rail, void = corniche(p, ["south", "north"], left, right, salt=3)
    # Alcôve du chevalier de garde, taillée dans la falaise.
    for x, z in rect(12, 14, 7, 9):
        for y in range(FLOOR + 1, FLOOR + 9):
            p.set(x, y, z, AIR)
        p.set(x, FLOOR, z, TUFF_BRICKS_CHISELED)
    for z in (6, 10):
        for y in range(FLOOR + 1, FLOOR + 9):
            p.set(12, y, z, BASALT_POL if (y - FLOOR) % 4 else TUFF_BRICKS_CHISELED)
    for x in range(12, 15):
        for z in range(6, 11):
            p.set(x, FLOOR + 9, z, TUFF_BRICKS if x != 12 else TUFF_BRICKS_CHISELED)
    for z in range(7, 10):
        p.set(12, FLOOR + 8, z, stairs("tuff_brick", "east", "top"))
    statue(p, 13, FLOOR + 1, 8, "west")
    niche_lamp(p, 12, FLOOR + 5, 6, (-1, 0))
    niche_lamp(p, 12, FLOOR + 5, 10, (-1, 0))
    # Belvédère : banc de pierre, lanternes sur plots.
    for z in (6, 9):
        p.set(3, FLOOR + 1, z, TUFF_BRICKS_CHISELED)
        p.set(3, FLOOR + 2, z, LANTERN_STAND)
    brazier(p, 10, FLOOR + 1, 3)
    brazier(p, 10, FLOOR + 1, 13)
    _cliff_vein(p, "cliff_vein", 11, FLOOR + 3, 1, 5, 7)
    _ledge_common(p, path, rail, void, broken=0.15, snow_chance=0.12, salt=3)
    for i, z in enumerate((4, 12)):
        y = max(y for y in range(FLOOR + 3, p.h - 2) if p.get(10, y, z) == AIR and not exposed_col(p, 10, y, z))
        bracket_banner(p, f"torn_banner_{i}", 10, y - 1, z, "west", length=min(4, y - FLOOR - 3), variant=4 + i)
    zone_decor(p, "ledge_embers", "embers", (9, FLOOR + 2, 2), (10, FLOOR + 6, 4), 0.5)
    # Un pan de falaise glisse sur la corniche près de la porte nord (les gravats cèdent seuls).
    collapse(p, "ledge_slide", (5, FLOOR + 1, 1), (10, FLOOR + 3, 2), radius=4, chance=0.8, clear_seconds=25)
    ambush(p, "ledge_wave", [(6, FLOOR + 1, 4), (8, FLOOR + 1, 11), (4, FLOOR + 1, 7)],
           [("pikeman", 2, 1), ("squire", 1, 1)])
    return finish(p)


def exposed_col(p, x, y, z):
    """Vrai si la colonne au-dessus de (x, y, z) est à ciel ouvert (pas de surplomb)."""
    for yy in range(y, p.h):
        s = p.get(x, yy, z)
        if base(s) == "barrier":
            return True
        if not no_collision(s):
            return False
    return True


def ledge_path_snow():
    """Corniche enneigée (vide à l'est) : galerie taillée sous la falaise percée de baies, congères contre la paroi,
    parapet plus ruiné, glace sur la roche, bannières en loques."""
    p = _piece("ledge_path_snow", group="ledge_path")
    left = lambda z: 4 if 9 <= z <= 12 else 5  # noqa: E731
    right = lambda z: 10  # noqa: E731
    roof = set(range(2, 7))
    path, rail, void = corniche(p, ["south", "north"], left, right, roof=roof, salt=11)
    for z in (2, 6):  # arcs trapus en tête et en fin de galerie
        rib(p, "z", z, 4, 11, FLOOR, FLOOR + 6)
    for y in range(FLOOR + 2, FLOOR + 6):  # pilier taillé entre deux baies sur le vide
        p.set(4, y, 4, BASALT_POL if y < FLOOR + 5 else TUFF_BRICKS_CHISELED)
    for z in roof:
        for x in range(4, 11):
            if p.get(x, FLOOR + 6, z) == AIR:
                p.set(x, FLOOR + 6, z, TUFF_BRICKS if (x + z) % 3 else DEEP_TILES)
    hang(p, 7, 4, FLOOR + 6, 1)
    for x, z, n in ((10, 8, 6), (10, 9, 4), (9, 8, 2), (10, 12, 3), (10, 13, 5), (9, 13, 2), (5, 11, 2)):
        p.set(x, FLOOR + 1, z, mc("snow", layers=str(n)))  # congères en couches dégradées contre la paroi
    p.set(10, FLOOR + 1, 11, SNOW_LAYER)
    brazier(p, 10, FLOOR + 1, 10)
    ice(p, (6, FLOOR + 1, 1, 14, p.h - 2, 14), chance=0.05, salt=11)
    _cliff_vein(p, "cliff_vein", 11, FLOOR + 3, 8, 4, 3, variant=1)
    _ledge_common(p, path, rail, void, broken=0.3, snow_chance=0.55, salt=11)
    for i, z in enumerate((8, 13)):
        y = max(y for y in range(FLOOR + 3, p.h - 2) if p.get(10, y, z) == AIR and not exposed_col(p, 10, y, z))
        bracket_banner(p, f"torn_banner_{i}", 10, y - 1, z, "west", length=min(4, y - FLOOR - 3), variant=6 + i)
    ambush(p, "ledge_wave", [(7, FLOOR + 1, 4), (6, FLOOR + 1, 10), (8, FLOOR + 1, 12)], [("hound", 3, 1)])
    mirror_x(p)
    return finish(p)


def ledge_bend():
    """Angle de corniche : bastion en saillie sur le vide et sa tour de guet à créneaux (feu de veille au sommet),
    galerie latérale taillée vers l'est."""
    p = _piece("ledge_bend", kind="junction")
    left = lambda z: 5 if z <= 3 or z >= 12 else 2  # noqa: E731
    right = lambda z: 10  # noqa: E731
    path, rail, void = corniche(p, ["south", "east", "north"], left, right, salt=5)
    # Bastion : la corniche s'élargit à l'ouest ; tour de guet au coin nord-ouest du bastion.
    tower = rect(1, 4, 4, 7)
    for x, z in tower:
        for y in range(1, FLOOR + 10):
            edge = x in (1, 4) or z in (4, 7)
            corner = x in (1, 4) and z in (4, 7)
            p.set(x, y, z, (BASALT_POL if corner else (TUFF_BRICKS if (y + x + z) % 9 else TUFF_BRICKS_CHISELED))
                  if edge else (TUFF_BRICKS if y < FLOOR + 9 else TUFF_POL))
        p.set(x, FLOOR + 10, z, wall("tuff_brick") if (x + z) % 2 and (x in (1, 4) or z in (4, 7)) else
              (TUFF_BRICKS_CHISELED if x in (1, 4) or z in (4, 7) else AIR))
    for x, z in rect(2, 3, 5, 6):
        p.set(x, FLOOR + 9, z, TUFF_POL)
    big = (2, FLOOR + 10, 5)
    p.set(*big, campfire())
    p.set(3, FLOOR + 10, 6, campfire())
    for y in (FLOOR + 3, FLOOR + 7):  # meurtrières ambrées
        niche_lamp(p, 4, y, 6, (1, 0))
        niche_lamp(p, 2, y, 7, (0, 1))
    rail -= tower
    for x, z in tower:
        p.set(x, p.h - 1, z, BARRIER)
    bracket_banner(p, "tower_banner", 5, FLOOR + 8, 6, "east", length=4, variant=2)
    # Galerie latérale vers l'est : rocher au-dessus, arc trapu.
    for x, z in rect(11, 14, 5, 10):
        for y in range(FLOOR + 7, p.h - 1):
            p.set(x, y, z, rock(p, x, y, z) if y > FLOOR + 7 else (TUFF_BRICKS if (x + z) % 2 else DEEP_TILES))
    rib(p, "x", 11, 4, 11, FLOOR, FLOOR + 7)
    niche_lamp(p, 13, FLOOR + 4, 4, (0, 1))
    niche_lamp(p, 13, FLOOR + 4, 11, (0, -1))
    brazier(p, 10, FLOOR + 1, 2)
    brazier(p, 10, FLOOR + 1, 13)
    _ledge_common(p, path, rail, void, broken=0.12, snow_chance=0.3, salt=5)
    ambush(p, "bend_wave", [(3, FLOOR + 1, 9), (7, FLOOR + 1, 8), (7, FLOOR + 1, 4)],
           [("pikeman", 1, 1), ("bulwark", 1, 1), ("hound", 1, 1)])
    return finish(p)


def wind_gap():
    """Brèche ventée : selle étroite entre deux vides, arc de pierre au milieu, pierres qui dévalent de la paroi,
    rochers dressés de part et d'autre aux deux bouts, bannières en loques, neige et brume des deux côtés."""
    p = _piece("wind_gap", kind="room", role="trap")
    p.solid()
    path = rect(5, 10, 1, 14)
    gap = range(4, 12)
    void = {(x, z) for z in gap for x in (1, 2, 3, 12, 13, 14)}
    rail = {(x, z) for z in gap for x in (4, 11)}
    for x, z in sorted(path | rail):
        for y in range(FLOOR + 1, p.h - 1):
            p.set(x, y, z, AIR)
        p.set(x, p.h - 1, z, BARRIER)
    for x, z in sorted(rect(1, 14, 1, 14) - path - rail - void):  # rochers dressés : grimpent vers le ciel
        top = FLOOR + 4 + int(p.noise(x, 0, z, 3, 3) * 9) + (3 if x in (1, 2, 13, 14) else 0)
        for y in range(top, p.h - 1):
            p.set(x, y, z, AIR)
        p.set(x, p.h - 1, z, BARRIER)
    p.open_sky = True
    flagstones(p, path)
    drop(p, void)
    p.skin(skin_rock)
    p.fill(0, 0, 1, 0, p.h - 1, 14, BARRIER)
    p.fill(15, 0, 1, 15, p.h - 1, 14, BARRIER)
    for x, z in rail:
        p.set(x, FLOOR, z, TUFF_BRICKS)
    p.exit("south", (0, 0, 0), depth=1)
    p.exit("north", (0, 0, 0), depth=1)
    roughen(p, (1, FLOOR + 3, 1, 14, p.h - 2, 14), FLOOR + 3, salt=21)
    p.skin(skin_rock)
    safe_parapet(p, rail, FLOOR + 1, broken=0.25, salt=21, post_every=3)
    # Arc de la brèche : piles sur les parapets, linteau massif ; les pierres tombent de part et d'autre.
    for x in (3, 4, 11, 12):
        for z in (7, 8):
            for y in range(1 if x in (3, 12) else FLOOR + 1, FLOOR + 9):
                p.set(x, y, z, BASALT_POL if (y - FLOOR) % 4 else TUFF_BRICKS_CHISELED)
    for x in range(3, 13):
        for z in (7, 8):
            p.set(x, FLOOR + 9, z, TUFF_POL if 4 < x < 11 else TUFF_BRICKS_CHISELED)
            p.set(x, FLOOR + 10, z, TUFF_BRICKS_CHISELED if x in (7, 8) else TUFF_BRICKS)
    for z in (7, 8):
        p.set(5, FLOOR + 8, z, stairs("tuff_brick", "east", "top"))
        p.set(10, FLOOR + 8, z, stairs("tuff_brick", "west", "top"))
        p.set(7, FLOOR + 9, z, BRONZE_CHISELED)
        p.set(8, FLOOR + 9, z, BRONZE_CHISELED)
    for x in (3, 12):
        for z in (7, 8):
            p.set(x, FLOOR + 11, z, wall("tuff_brick"))
    trap(p, "gap_rocks", "rockfall", box=((5, FLOOR + 1, 4), (10, FLOOR + 1, 11)), trigger="proximity", radius=4)
    brazier(p, 5, FLOOR + 1, 2)
    brazier(p, 10, FLOOR + 1, 13)
    bracket_banner(p, "gap_banner_n", 5, FLOOR + 8, 6, "north", length=3, variant=5)
    bracket_banner(p, "gap_banner_s", 10, FLOOR + 8, 9, "south", length=3, variant=7)
    ice(p, (1, FLOOR, 1, 14, p.h - 2, 14), chance=0.05, salt=21)
    snow_cover(p, (1, FLOOR + 2, 1, 14, p.h - 2, 14), chance=0.7, salt=21, blocks=0.35)
    snow_cover(p, (5, FLOOR + 1, 1, 10, FLOOR + 1, 14), chance=0.4, salt=22)
    zone_decor(p, "gap_mist_w", "mist", (1, 1, 4), (3, FLOOR + 3, 11), 2.0)
    zone_decor(p, "gap_mist_e", "mist", (12, 1, 4), (14, FLOOR + 3, 11), 2.0)
    ambush(p, "gap_wave", [(7, FLOOR + 1, 3), (8, FLOOR + 1, 12), (6, FLOOR + 1, 13)], [("hound", 3, 1)])
    return finish(p)


# ---------------------------------------------------------------- escaliers à flanc
def flank_stairs(p, summit=False):
    """Escalier 1 x 2 x 1 taillé à flanc : volée est (z = 12) puis nord (x = 12) contre la falaise, éperon rocheux
    au centre, vide à l'ouest jusqu'au mur de barrières, garde-corps sur pile partout où l'on pourrait tomber,
    surplomb de falaise au-dessus de la volée nord. Rend les cases de marche [(x, z, niveau)]."""
    p.solid()
    inner = rect(1, 13, 1, 14) - rect(11, 13, 14, 14) - rect(11, 13, 1, 1)
    for x, z in sorted(inner):
        for y in range(FLOOR + 1, p.h - 1):
            p.set(x, y, z, AIR)
        p.set(x, p.h - 1, z, BARRIER)
    p.open_sky = True
    landing_low = rect(5, 10, 13, 14) | rect(5, 6, 11, 12)
    landing_top = rect(5, 10, 1, 3)
    path = [(x, 12) for x in range(7, 13)] + [(12, z) for z in range(11, 1, -1)]
    steps = flight(p, path, FLOOR, CELL, width=3, under=CELL,
                   fill=(lambda x, y, z: rock(p, x, y, z)) if not summit else None)
    # Coin du virage : la dernière marche de la volée est s'élargit vers l'ouest ; on garde la file du milieu
    # continue (marche à FLOOR + 5 en (11, 12)).
    steps = [(x, z, y) for x, z, y in steps if (x, z) != (11, 12)] + [(11, 12, FLOOR + 5)]
    p.set(11, FLOOR + 5, 12, stairs("tuff_brick", "east"))
    p.set(11, FLOOR + 6, 12, AIR)
    stair_cells = {(x, z) for x, z, _ in steps}
    for x, z in landing_low:
        p.set(x, FLOOR, z, worn_floor(p, x, z))
    for x, z in landing_top:
        for y in range(FLOOR + CELL - 3, FLOOR + CELL):
            p.set(x, y, z, TUFF_BRICKS)
        p.set(x, FLOOR + CELL, z, TUFF_POL if (x + z) % 2 else TUFF_BRICKS_CHISELED)
        p.set(x, FLOOR + CELL - 4, z, stairs("tuff_brick", "south", "top") if z == 3 else TUFF_BRICKS)
    spur = rect(6, 9, 6, 9)
    solid = stair_cells | landing_low | landing_top | spur
    void = inner - solid
    drop(p, void)
    p.skin(skin_rock if not summit else skin_masonry)
    p.exit("south", (0, 0, 0), depth=1)
    p.exit("north", (0, 1, 0), depth=1)
    p.fill(0, 0, 1, 0, p.h - 1, 14, BARRIER)
    level = {(x, z): y for x, z, y in steps}
    # Garde-corps : sur pile depuis le fond du vide, corbeau sous la tablette.
    guard = []
    n8 = [(a, b) for a in (-1, 0, 1) for b in (-1, 0, 1) if a or b]
    for x, z in sorted(void):
        near = [level[(x + dx, z + dz)] for dx, dz in n8 if (x + dx, z + dz) in level]
        near += [FLOOR for dx, dz in n8 if (x + dx, z + dz) in landing_low]
        near += [FLOOR + CELL for dx, dz in n8 if (x + dx, z + dz) in landing_top]
        if near and (x, z) not in spur:
            guard.append((x, z, max(near)))
    for x, z, y in guard:
        retaining(p, x, z, max(1, y - 4), y, corbel=(max(1, y - 5), "north") if y > FLOOR + 5 else None)
        p.set(x, y + 1, z, wall("tuff_brick"))
    surf = dict(level)  # deux cases de marche voisines à 3 blocs d'écart ou plus : muret sur la plus haute
    surf.update({c: FLOOR for c in landing_low if c not in surf})
    surf.update({c: FLOOR + CELL for c in landing_top})
    for (x, z), y in sorted(surf.items()):
        if any(y - surf.get((x + dx, z + dz), y) >= 3 for dx, dz in N4):
            p.set(x, y + 1, z, wall("tuff_brick"))
            if any(surf.get((x + dx, z + dz), y) > y for dx, dz in N4):
                p.set(x, y + 2, z, wall("tuff_brick"))  # muret à hauteur d'homme près d'une marche plus haute
    # Éperon central : roche dressée du fond du vide, irrégulière, feu de veille au sommet.
    top = FLOOR + CELL + 1 if summit else FLOOR + 9
    for x, z in spur:
        edge = x in (6, 9) or z in (6, 9)
        h = top - (int(p.noise(x, 0, z, 2, 35) * 6) + 1 if edge else 0)
        for y in range(1, h + 1):
            p.set(x, y, z, rock(p, x, y, z) if not summit else (BASALT_POL if (x + z + y // 5) % 3 else TUFF_BRICKS))
    for x, z in rect(5, 10, 5, 10) - spur:  # contreforts et éboulis au pied de l'éperon
        if (x, z) in void and p.get(x, FLOOR, z) == AIR:
            h = int(p.noise(x, 0, z, 2.5, 33) * 4) + (6 if (x + z) % 5 == 0 else 0)
            for y in range(1, 1 + h):
                p.set(x, y, z, rock(p, x, y, z))
    p.set(7, top + 1, 7, BRONZE_CHISELED)
    p.set(7, top + 2, 7, campfire())
    p.set(8, top + 1, 8, BRONZE_CHISELED)
    p.set(8, top + 2, 8, campfire())
    # Surplomb de falaise au-dessus de la volée nord et de la porte haute.
    for x in range(11, 15) if not summit else ():
        for z in range(1, 15):
            bottom = FLOOR + CELL + 7 + int(p.noise(x, 0, z, 3, 41) * 4) - (x - 11)
            for y in range(bottom, p.h):
                p.set(x, y, z, rock(p, x, y, z))
    roughen(p, (11, FLOOR + 3, 1, 14, p.h - 3, 14), FLOOR + 3, salt=41)
    p.skin(skin_rock if not summit else skin_masonry)
    return steps


def _stairs_light(p, steps, every=4):
    """Bornes lumineuses : lanternes posées sur le garde-corps, au fil de la montée."""
    for i, (x, z, y) in enumerate(steps):
        if i % (3 * every) == 0:
            for dx, dz in N4:
                c = (x + dx, y + 1, z + dz)
                if p.inside(*c) and is_wall_like(base(p.get(*c))) and is_floor(p.get(c[0], y, c[2])):
                    p.set(*c, LANTERN_STAND)
                    break


def roof_banner(p, mid, x, z, y0, facing, variant=0, length=4):
    """Bannière pendue sous le surplomb au-dessus de (x, z), à partir de y0 vers le haut."""
    y = y0
    while p.get(x, y, z) == AIR or no_collision(p.get(x, y, z)):
        y += 1
    bracket_banner(p, mid, x, y - 1, z, facing, length=min(length, y - y0 - 3), variant=variant)


def on_step(steps, x, z):
    """Case (pieds) sur la marche (x, z)."""
    return x, {(a, b): y for a, b, y in steps}[(x, z)] + 1, z


def _cleft_stairs(pid, snow):
    """Escalier taillé dans une faille à ciel ouvert : plan monumental commun (stairhall), parois de falaise
    rehaussées de bannières sous consoles de bronze, filons ambrés en plinthe, congères contre les parois."""
    sh = stairhall
    p = _piece(pid, kind="vertical", slot="climb", size=(1, 2, 1), directed=True, style="stairs",
               group="ascent_stairs")
    sh.build(p, sh.CLIFF)
    sh.lights(p, sh.CLIFF)
    for i, (x, y, z, n) in enumerate(((0, sh.MID + 2, 2, (1, 0, 0)), (15, sh.MID + 2, 2, (-1, 0, 0)),
                                      (0, sh.TOP + 2, 10, (1, 0, 0)), (15, sh.TOP + 2, 10, (-1, 0, 0)))):
        cells = vein_line(p, x, y, z, n, length=5, seed=80 + i + 4 * snow)
        if cells:
            vein(p, f"cleft_vein_{i}", cells, n, scale=1.1, variant=i)
    for i, (x, z, f) in enumerate(((1, 7, "east"), (14, 7, "west"))):
        bracket_banner(p, f"cleft_banner_{i}", x, p.h - 4, z, f, length=7, variant=(6 if snow else 0) + i,
                       scale=1.4)
    sh.balustrade(p, sh.CLIFF)
    if snow:
        ice(p, (1, FLOOR, 1, 14, p.h - 2, 14), chance=0.05, salt=8)
    sh.drifts(p, (1, FLOOR + 1, 1, 14, p.h - 2, 14), salt=8 if snow else 2, deep=4 if snow else 2)
    zone_decor(p, "cleft_mist", "mist", (1, p.h - 8, 1), (14, p.h - 3, 3), 1.6 if snow else 1.2)
    # La paroi lâche sur le départ d'une volée de retour (est sous la neige, ouest sinon) : l'autre reste libre.
    x0 = 12 if snow else 1
    for x, z in rect(x0, x0 + 2, 4, 5):
        for y in range(sh.MID + 1, sh.MID + 4):
            if not no_collision(p.get(x, y, z)):
                p.set(x, y, z, AIR)
    collapse(p, "cleft_slide", (x0, sh.MID + 1, 4), (x0 + 2, sh.MID + 3, 5), radius=4, clear_seconds=30)
    ambush(p, "stairs_wave", [(7, sh.MID + 1, 4), (12, sh.side_level(9) + 1, 9), (8, sh.TOP + 1, 6)],
           [("hound", 2, 1), ("squire" if snow else "pikeman", 1, 1)])
    return finish(p)


def ascent_stairs():
    """Escalier taillé dans une faille à ciel ouvert : volée centrale, palier, volées de retour, pont en arc."""
    return _cleft_stairs("ascent_stairs", snow=False)


def ascent_stairs_snow():
    """Escalier de la faille enneigée : congères profondes contre les parois, glace dans la roche."""
    return _cleft_stairs("ascent_stairs_snow", snow=True)


def pieces():
    return [ascent_stairs(), ascent_stairs_snow(), ledge_path(), ledge_path_snow(), ledge_bend(), wind_gap(),
            cloud_ledge(), eyrie(), ascent_cache()]
