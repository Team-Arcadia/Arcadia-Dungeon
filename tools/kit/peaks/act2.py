"""Acte 2, les Galeries : mines, rails, étais, filons, puits ; embranchements, éboulements, salles secrètes.

Roche des Galeries (strates d'ardoise, de basalte et de tuf), étais massifs de chêne noir ferrés de cuivre, voie sur
ballast ; chaque pièce a son gabarit : galerie courante, galerie basse éboulée à poche, chambre inondée large,
faille haute des filons, coude à réduit, rotonde d'embranchement, caverne, passage des pierres branlantes, rampe
à rails et le grand puits (act2_shaft).
"""
from .act2_shaft import great_shaft as _great_shaft
from .analysis import finish
from .common import ambush, corridor, mine_cache, mine_vein_alcove
from .kitb import beam, cart, crystal, guard, ramp
from .lib import *  # noqa: F401,F403
from .lib import _mix
from . import stairhall

ACT = "galleries"
F = FLOOR


def _piece(pid, kind="corridor", role="combat", size=(1, 1, 1), slot="liaison", group=None, directed=False,
           weight=10, max_count=0):
    return Piece(pid, kind, role, act=ACT, slot=slot, style="mine", group=group, directed=directed, weight=weight,
                 max_count=max_count, size=size)


def ballast(p, cells, y=F):
    """Ballast sous la voie : pavé de deepslate et dalles fendues."""
    for x, z in cells:
        if is_floor(p.get(x, y, z)):
            p.set(x, y, z, COBBLED if _mix(p.seed, x, z, 8) < 0.7 else DEEP_TILES_CRACKED)


def revetment(p, x, z0, z1, y0, y1, normal):
    """Parement de galerie entre deux étais : plinthe de tuf, assise de basalte, repères ciselés dans la pierre
    (signalétique des galeries) ; posé sur la roche existante seulement, jamais de bloc de métal nu."""
    for z in range(z0, z1 + 1):
        for y in range(y0, y1 + 1):
            if not full_cube(p.get(x, y, z)) or not p.is_air(x + normal, y, z):
                continue
            if y == y0:
                p.set(x, y, z, TUFF_BRICKS)
            elif y == y0 + 1:
                p.set(x, y, z, BASALT_POL if z % 2 else TUFF_POL)
            elif y == y0 + 2 and z % 4 == 1:
                p.set(x, y, z, TUFF_CHISELED if z % 8 == 1 else TUFF_BRICKS_CHISELED)


def vault(p, x, z, y0):
    """Hauteur du premier bloc plein au-dessus de (x, y0, z) : la voûte d'une galerie est irrégulière."""
    y = y0
    while y < p.h - 1 and no_collision(p.get(x, y, z)):
        y += 1
    return y


def drop_lamp(p, x, z, y0, length=1):
    """Lampe de mine pendue à la voûte, quelle que soit sa hauteur à cet endroit."""
    top = vault(p, x, z, y0)
    if full_cube(p.get(x, top, z)) and top - 1 - length > y0 + 1:
        hang(p, x, z, top, length)


def _gallery(pid, group="mine_gallery", props=(5, 9), rails_x=7, lamps=True, center=None, height=6, span=(4, 11),
             revet=(3, 12), heavy=False):
    """Galerie S -> N au gabarit voulu (`center` : cases du corps de galerie, `height` : voûte, `span` : portée des
    étais) : parois irrégulières, étais de chêne noir ferrés de cuivre, voie sur ballast, parement gravé."""
    p = _piece(pid, group=group)
    corridor(p, ["south", "north"], height=height, style="mine", center=center)
    for i, z in enumerate(props):
        mine_prop(p, "z", z, span[0], span[1], F, height=min(height - 2, 5), lamp=lamps and i % 2 == 0, heavy=heavy)
    if revet:
        for x, n in ((revet[0], 1), (revet[1], -1)):
            revetment(p, x, props[0] + 1, props[1] - 1, F + 1, F + 3, n)
    track = {(rails_x, z) for z in range(1, 15)}
    ballast(p, {(rails_x + d, z) for d in (-1, 0, 1) for z in range(1, 15)})
    rails(p, track, F + 1)
    return p


def mine_gallery():
    """Galerie courante (8 de large, voûte à 5) : voie ferrée, wagonnet garé dans une niche, tonneaux, borne."""
    p = _gallery("mine_gallery")
    p.carve(rect(11, 12, 6, 8), F + 1, F + 4)
    p.floor(rect(11, 12, 6, 8), F, mine_floor)
    cart(p, 11, F + 1, 6, "z")
    for z in (11, 12):  # tonneaux
        p.set(4, F + 1, z, BARREL)
    p.set(4, F + 2, 11, BARREL)
    p.set(10, F + 1, 3, BASALT_POL)
    p.set(10, F + 2, 3, TUFF_CHISELED)
    p.set(10, F + 3, 3, LANTERN_STAND)
    for z in (3, 11):
        wall_lamp(p, 3, F + 3, z, (1, 0))
    ambush(p, "gallery_wave", [(6, F + 1, 4), (9, F + 1, 10), (8, F + 1, 12)], [("squire", 2, 1), ("hound", 1, 1)])
    return finish(p)


def mine_gallery_collapsed():
    """Galerie éboulée (voûte basse à 4, poche d'effondrement à l'est) : étai brisé couché, éboulis contre les
    parois, voie arrachée ; le plafond cède à l'approche (marqueur collapse) et il faut dégager les gravats."""
    p = _gallery("mine_gallery_collapsed", props=(5, 11), height=5, center=rect(4, 11, 4, 11) | rect(12, 13, 6, 10))
    for z in range(6, 10):  # voie arrachée
        p.set(7, F + 1, z, AIR)
    for x, z in rect(4, 11, 4, 11):
        if _mix(p.seed, x, z, 2) < 0.35 and is_floor(p.get(x, F, z)):
            p.set(x, F, z, DEEP_TILES_CRACKED)
    heaps = ((4, 6, 3), (4, 7, 2), (4, 8, 1), (11, 9, 2), (11, 10, 3), (10, 10, 1), (11, 8, 1),
             (12, 7, 2), (13, 7, 3), (12, 8, 1), (13, 8, 2), (13, 9, 3), (12, 9, 2), (13, 6, 2), (13, 10, 1))
    for x, z, h in heaps:
        for y in range(F + 1, F + 1 + h):
            if no_collision(p.get(x, y, z)):
                p.set(x, y, z, COBBLED if y < F + h else mine_rock(p, x, y, z))
    p.set(4, F + 3, 7, slab("cobbled_deepslate"))
    p.set(10, F + 2, 10, slab("cobbled_deepslate"))
    for x in range(4, 7):  # chapeau d'étai tombé
        p.set(x, F + 1, 12, log("dark_oak", "x", False))
    p.set(4, F + 1, 13, log("dark_oak", "y", False))
    for x in (5, 10):  # étayage de fortune
        for y in range(F + 1, F + 5):
            if no_collision(p.get(x, y, 10)):
                p.set(x, y, 10, log("dark_oak", "y"))
    collapse(p, "gallery_collapse", (5, F + 1, 7), (10, F + 3, 9), radius=4, telegraph_seconds=2.5, clear_seconds=25)
    zone_decor(p, "gallery_dust", "embers", (5, F + 3, 6), (10, F + 4, 10), 0.6)
    for z in (4, 11):
        wall_lamp(p, 3, F + 2, z, (1, 0))
    ambush(p, "gallery_wave", [(9, F + 1, 12), (6, F + 1, 3), (8, F + 1, 2)], [("hound", 2, 1), ("squire", 1, 1)])
    return finish(p)


def mine_gallery_flooded():
    """Galerie inondée (chambre large de 10, voûte basse) : eau peu profonde sur toute la largeur, lueur ambrée au
    fond, caillebotis de bois le long de la paroi ouest, rails qui plongent sous l'eau, étais doublés."""
    p = _gallery("mine_gallery_flooded", props=(5, 10), height=5, center=rect(3, 12, 3, 12), span=(3, 12),
                 revet=None, heavy=True)
    basin = {(x, z) for x in range(3, 13) for z in range(3, 13)
             if p.is_air(x, F + 1, z) or base(p.get(x, F + 1, z)) == "rail"}
    for x, z in basin:
        p.set(x, F - 1, z, AMBER_DENSE if (x * 3 + z * 5) % 11 == 0 else COBBLED)
        p.set(x, F, z, WATER)
        if base(p.get(x, F + 1, z)) == "rail":
            p.set(x, F + 1, z, AIR)
    for x, z in sorted(basin):  # bords : la pierre retient l'eau
        for dx, dz in N4:
            n = (x + dx, z + dz)
            if n not in basin and p.inside(n[0], F, n[1]) and no_collision(p.get(n[0], F, n[1])):
                p.set(n[0], F, n[1], COBBLED)
    for z in range(3, 13):  # caillebotis
        for x in (4, 5):
            if (x, z) in basin:
                p.set(x, F, z, slab("dark_oak"))
    for z in (2, 13):
        p.set(7, F + 1, z, rail("north_south"))
    for x, z in ((10, 4), (11, 11)):
        if (x, z) in basin:
            p.set(x, F, z, BARREL)
    for z in (4, 11):
        wall_lamp(p, 13, F + 2, z, (-1, 0))
        drop_lamp(p, 9, z, F + 1)
    ambush(p, "flood_wave", [(7, F + 1, 1), (8, F + 1, 14), (5, F + 1, 8)],
           [("pikeman", 1, 1), ("squire", 1, 1), ("hound", 1, 1)])
    return finish(p)


def seam(p, mid, x, normal, z0, y0, length, rise, variant=0):
    """Filon diagonal continu dans la paroi x (`normal` = +1/-1 vers la galerie) : bande de 2 blocs de roche
    à filon qui monte de `rise` sur `length` cases, nœuds denses le long de la veine ; décor `vein` posé devant."""
    face = []
    for i in range(length):
        z = z0 + i
        y = y0 + (i * rise) // max(1, length - 1)
        for yy in (y, y + 1):
            if p.inside(x, yy, z) and full_cube(p.get(x, yy, z)) and p.is_air(x + normal, yy, z):
                face.append((x, yy, z))
    for cx, cy, cz in face:
        p.set(cx, cy, cz, AMBER_DENSE if (cy + cz) % 3 == 0 else AMBER)
    if face:
        front = [(cx + normal, cy, cz) for cx, cy, cz in face]
        lo = [min(c[i] for c in front) for i in range(3)]
        hi = [max(c[i] for c in front) for i in range(3)]
        p.marker(mid, "decor", box=(lo, hi), facing="east" if normal > 0 else "west",
                 params={"kind": "vein", "scale": 1.3, "variant": variant})
    return face


def mine_gallery_veins():
    """Galerie des filons (faille étroite de 6, haute de 8) : filons diagonaux continus qui courent dans les deux
    parois, voûte veinée d'ambre qui pulse en écharpe, aiguilles de roche à filon au pied des parois ; étais sans
    lampe : la roche seule éclaire."""
    p = _gallery("mine_gallery_veins", lamps=False, height=9, center=rect(5, 10, 2, 13), revet=None)
    seam(p, "seam_w1", 4, 1, 2, F + 1, 7, 5, 0)
    seam(p, "seam_w2", 4, 1, 9, F + 6, 5, -4, 2)
    seam(p, "seam_e1", 11, -1, 2, F + 6, 6, -4, 1)
    seam(p, "seam_e2", 11, -1, 8, F + 1, 6, 5, 3)
    roof = [(x, y, z) for x in range(5, 11) for z in range(3, 13) for y in range(F + 8, F + 12)
            if full_cube(p.get(x, y, z)) and p.is_air(x, y - 1, z) and abs((x - 5) - (z - 3) * 0.6) < 1.1]
    if roof:
        vein(p, "vein_roof", roof, (0, -1, 0), scale=1.0, variant=5)
    for x, z, h in ((5, 7, 4), (10, 3, 2), (10, 12, 3)):
        crystal(p, x, F + 1, z, h, wide=False)
    ambush(p, "veins_wave", [(6, F + 1, 5), (9, F + 1, 3), (8, F + 1, 12)], [("squire", 2, 1), ("hound", 1, 1)])
    return finish(p)


def mine_bend():
    """Coude de galerie (voûte à 6, réduit à outils au sud-est) : voie qui tourne autour d'un gros poteau de
    charpente, tonneaux, minerai en vrac, lampes."""
    p = _piece("mine_bend")
    corridor(p, ["south", "east"], height=7, style="mine")
    p.carve(rect(12, 13, 11, 12), F + 1, F + 3)  # réduit à outils
    p.floor(rect(12, 13, 11, 12), F, mine_floor)
    track = {(7, z) for z in range(8, 15)} | {(x, 7) for x in range(8, 15)} | {(7, 7)}
    ballast(p, {(x + dx, z + dz) for x, z in track for dx in (-1, 0, 1) for dz in (-1, 0, 1)})
    rails(p, track, F + 1)
    for y in range(F + 1, F + 7):  # poteau d'angle de chêne noir ferré de cuivre, jambes de force
        p.set(4, y, 4, TUFF_BRICKS_CHISELED if y == F + 1 else (CU_OXIDIZED if y == F + 3 else
                                                              log("dark_oak", "y", False)))
    p.set(4, F + 6, 4, CU_CHISELED_OX)
    p.set(5, F + 6, 4, stairs("dark_oak", "west", "top"))
    p.set(4, F + 6, 5, stairs("dark_oak", "north", "top"))
    beam(p, (4, 4), (11, 4), F + 7, log("dark_oak", "x", False))
    beam(p, (4, 5), (4, 11), F + 7, log("dark_oak", "z", False))
    for x, z in ((8, 4), (4, 8)):
        p.set(x, F + 7, z, BRONZE_CHISELED)
    mine_prop(p, "z", 10, 4, 11, F, height=5)
    mine_prop(p, "x", 10, 4, 11, F, height=5, lamp=False)
    p.set(13, F + 1, 12, BARREL)
    p.set(13, F + 2, 12, BARREL)
    p.set(12, F + 1, 12, AMBER)
    p.set(13, F + 1, 11, BASALT_SMOOTH)
    for x, z in ((5, 9), (9, 5)):
        p.set(x, F + 1, z, BARREL)
    wall_lamp(p, 3, F + 3, 8, (1, 0))
    wall_lamp(p, 8, F + 3, 3, (0, 1))
    ambush(p, "bend_wave", [(6, F + 1, 12), (12, F + 1, 8)], [("hound", 2, 1)])
    return finish(p)


def mine_fork():
    """Embranchement en rotonde (voûte à 7) : charpente carrée sur quatre poteaux, aiguillage de la voie vers
    l'ouest, borne à flèches, pupitre du pointeur ; la branche ouest peut s'ébouler (collapse)."""
    p = _piece("mine_fork", kind="junction")
    corridor(p, ["south", "north", "west"], height=8, style="mine", center=disc(7.5, 7.5, 5.3))
    track = {(8, z) for z in range(1, 15)} | {(x, 7) for x in range(3, 8)}
    ballast(p, {(x + dx, z + dz) for x, z in track for dx in (-1, 0, 1) for dz in (-1, 0, 1)})
    rails(p, track, F + 1)
    posts = ((4, 4), (11, 4), (4, 11), (11, 11))
    for x, z in posts:  # charpente carrée : poteaux ferrés, sablières de chêne noir sous la voûte
        for y in range(F + 1, F + 7):
            p.set(x, y, z, TUFF_BRICKS_CHISELED if y == F + 1 else (CU_OXIDIZED if y == F + 4 else
                                                                  log("dark_oak", "y", False)))
        p.set(x, F + 7, z, BRONZE_CHISELED)
    for u in range(5, 11):
        for x, z, axis in ((u, 4, "x"), (u, 11, "x"), (4, u, "z"), (11, u, "z")):
            p.set(x, F + 7, z, log("dark_oak", axis, False))
    for x, z in ((7, 4), (7, 11), (4, 8), (11, 8)):
        p.set(x, F + 6, z, LANTERN)
    for y in range(F + 1, F + 4):  # borne
        p.set(10, y, 10, BASALT_POL if y < F + 3 else TUFF_CHISELED)
    p.set(10, F + 4, 10, LANTERN_STAND)
    p.set(9, F + 2, 10, stairs("waxed_oxidized_cut_copper", "east", "top"))
    p.set(10, F + 2, 9, stairs("waxed_oxidized_cut_copper", "south", "top"))
    p.set(10, F + 1, 5, slab("polished_tuff", "top"))  # pupitre du pointeur
    p.set(11, F + 1, 5, BASALT_POL)
    p.set(11, F + 2, 5, LANTERN_STAND)
    cart(p, 3, F + 1, 9, "x")
    wall_lamp(p, 13, F + 3, 7, (-1, 0))
    collapse(p, "fork_collapse", (1, F + 1, 5), (2, F + 3, 10), radius=4, chance=0.7, clear_seconds=20)
    ambush(p, "fork_wave", [(6, F + 1, 6), (9, F + 1, 12), (3, F + 1, 7)], [("hound", 2, 1), ("squire", 1, 1)])
    return finish(p)


def mine_cavern():
    """Caverne aux filons : grande poche haute, aiguilles de roche à filon au sol et en stalactites, mare éclairée
    par le fond, voie qui longe la paroi sud, étais aux entrées ; combat au centre dégagé, un pan de voûte y cède."""
    p = _piece("mine_cavern", kind="room", size=(2, 1, 1))
    p.solid(mine_rock)
    cave(p, rect(2, 29, 2, 13), F, 9, rough=2, ceiling=4, skin=skin_mine, floor=mine_floor)
    p.exit("west", (0, 0, 0), depth=2)
    p.exit("east", (1, 0, 0), depth=2)
    p.exit("north", (0, 0, 0), depth=2)
    mine_prop(p, "x", 3, 4, 11, F, height=6, heavy=True)
    mine_prop(p, "x", 28, 4, 11, F, height=6, heavy=True)
    mine_prop(p, "z", 3, 4, 11, F, height=6, lamp=False)
    track = {(x, 12) for x in range(2, 30)}
    ballast(p, track)
    rails(p, track, F + 1)
    pool = {(x, z) for x in range(22, 28) for z in range(3, 7) if (x - 24.5) ** 2 / 9 + (z - 4.5) ** 2 / 3 <= 1.2}
    for x, z in pool:
        p.set(x, F - 1, z, AMBER_DENSE if (x + z) % 3 == 0 else COBBLED)
        p.set(x, F, z, WATER)
    for x, z in sorted(pool):
        for dx, dz in N4:
            n = (x + dx, z + dz)
            if n not in pool and no_collision(p.get(n[0], F, n[1])):
                p.set(n[0], F, n[1], COBBLED)
    spires = [(13, 3, 6), (14, 3, 4), (13, 4, 3), (20, 13, 4), (21, 13, 6), (29, 9, 5), (28, 3, 4), (5, 13, 4),
              (16, 5, 7), (17, 5, 4), (16, 6, 3), (10, 2, 5)]
    for x, z, h in spires:
        if no_collision(p.get(x, F + 1, z)) and base(p.get(x, F + 1, z)) != "rail" and not p.near_door(x, z, 2):
            crystal(p, x, F + 1, z, h)
    for x in range(5, 27, 3):  # stalactites à filon sous la voûte
        for z in (4, 7, 10):
            if _mix(p.seed, x, z, 12) < 0.45 and p.is_air(x, F + 9, z) and not (18 <= x <= 23 and 7 <= z <= 11):
                y = F + 9
                while y < p.h - 2 and no_collision(p.get(x, y + 1, z)):
                    y += 1
                if not no_collision(p.get(x, y + 1, z)):
                    crystal(p, x, y, z, 2 + int(_mix(p.seed, x, z, 13) * 3), down=True, wide=False)
    for i, (x, y, z, n) in enumerate(((1, F + 3, 8, (1, 0, 0)), (30, F + 2, 6, (-1, 0, 0)), (12, F + 4, 1, (0, 0, 1)),
                                      (19, F + 5, 14, (0, 0, -1)), (4, F + 6, 1, (0, 0, 1)), (22, F + 3, 1, (0, 0, 1)),
                                      (8, F + 3, 14, (0, 0, -1)), (26, F + 6, 14, (0, 0, -1)))):
        cells = vein_line(p, x, y, z, n, length=6, seed=40 + i)
        if cells:
            vein(p, f"cavern_vein_{i}", cells, n, scale=1.3, variant=i)
    cart(p, 26, F + 1, 10, "x")
    collapse(p, "cavern_collapse", (19, F + 1, 8), (22, F + 3, 11), radius=5, height=4, clear_seconds=30)
    zone_decor(p, "cavern_dust", "embers", (8, F + 2, 4), (24, F + 8, 11), 0.8)
    ambush(p, "cavern_wave", [(8, F + 1, 6), (15, F + 1, 10), (24, F + 1, 9), (17, F + 1, 8), (11, F + 1, 9)],
           [("squire", 3, 1), ("hound", 2, 1)])
    return finish(p)


def mine_crusher():
    """Passage des pierres branlantes (poche haute de 8, large de 10) : les mineurs ont laissé un pilier de roche au
    milieu, la voie passe à l'ouest, un sentier à l'est ; la voûte fracturée lâche ses pierres sur l'une et l'autre
    allée (chutes de pierres : périodique à l'ouest, à l'approche à l'est), chaînes de retenue, étais doublés."""
    p = _piece("mine_crusher", role="trap")
    corridor(p, ["south", "north"], height=9, style="mine", center=rect(3, 12, 3, 12))
    for x, z in rect(7, 8, 6, 9):  # pilier de roche laissé en place
        for y in range(F + 1, p.h - 1):
            if no_collision(p.get(x, y, z)):
                p.set(x, y, z, mine_rock(p, x, y, z))
    for i, (x, n) in enumerate(((7, (-1, 0, 0)), (8, (1, 0, 0)))):  # le pilier porte un filon de chaque côté
        cells = [(x, F + 2 + k, 6 + i + k) for k in range(3)]
        vein(p, f"pillar_vein_{i}", [c for c in cells if full_cube(p.get(*c))], n, scale=0.8)
    mine_prop(p, "z", 4, 3, 12, F, height=5, heavy=True)
    mine_prop(p, "z", 11, 3, 12, F, height=5, heavy=True)
    track = {(5, z) for z in range(1, 15)}
    ballast(p, {(5 + d, z) for d in (-1, 0, 1) for z in range(1, 15)})
    rails(p, track, F + 1)
    for x, z in rect(3, 12, 5, 10):  # sol fendu sous la voûte qui travaille
        if _mix(p.seed, x, z, 5) < 0.45 and is_floor(p.get(x, F, z)) and base(p.get(x, F + 1, z)) != "rail":
            p.set(x, F, z, DEEP_TILES_CRACKED if _mix(p.seed, x, z, 6) < 0.5 else COBBLED)
    for x, z, h in ((3, 3, 2), (12, 12, 2), (12, 3, 1), (3, 12, 1)):  # pierres déjà tombées, hors des allées
        for y in range(F + 1, F + 1 + h):
            if no_collision(p.get(x, y, z)):
                p.set(x, y, z, COBBLED)
    for x, z, ln in ((4, 6, 2), (11, 6, 3), (10, 9, 2), (4, 9, 3)):  # chaînes de retenue sous les blocs fendus
        top = vault(p, x, z, F + 5)
        for y in range(top - 1, top - 1 - ln, -1):
            if p.is_air(x, y, z):
                p.set(x, y, z, CHAIN)
    wall_lamp(p, 2, F + 3, 7, (1, 0))
    wall_lamp(p, 13, F + 3, 8, (-1, 0))
    trap(p, "rocks_west", "rockfall", box=((3, F + 1, 5), (6, F + 1, 10)), trigger="cyclic", cooldown_seconds=9,
         offset_seconds=2)
    trap(p, "rocks_east", "rockfall", box=((9, F + 1, 5), (12, F + 1, 10)), trigger="proximity", radius=4)
    return finish(p)


def mine_incline():
    """Grand escalier de mine : volée centrale doublée d'une voie de halage à rails, palier médian aux braseros,
    volées de retour taillées dans la roche, pont en arc jusqu'à la porte haute ; cerclages de cuivre oxydé,
    poutres de bois sombre baguées de bronze sous la voûte, lampes de mine, filons ambrés dans les parois."""
    p = _piece("mine_incline", kind="vertical", slot="climb", size=(1, 2, 1), directed=True)
    sh = stairhall
    sh.build(p, sh.MINE)
    for z in range(5, 13):  # voie de halage : rails en rampe sur la file est de la volée centrale
        lv = sh.central_level(z)
        p.set(10, lv, z, COBBLED)
        p.set(10, lv + 1, z, rail("ascending_north") if sh.central_level(z - 1) > lv else rail("north_south"))
    p.set(10, F + 1, 13, rail("north_south"))
    p.set(10, F + 1, 14, mc("powered_rail", shape="north_south", powered="false", waterlogged="false"))
    sh.lights(p, sh.MINE)
    for z in (4, 10):  # poutres de bois sombre baguées de bronze sous la voûte
        y = p.h - 6
        for x in range(1, 15):
            p.set(x, y, z, BRONZE_CHISELED if x in (1, 5, 10, 14) else log("dark_oak", "x", False))
        for x in (1, 14):
            for yy in range(sh.side_level(z) + 1, y):
                if p.is_air(x, yy, z):
                    p.set(x, yy, z, log("dark_oak", "y", False) if (yy - F) % 6 else BRONZE)
    for i, (x, y, z, n) in enumerate(((0, sh.MID + 5, 3, (1, 0, 0)), (15, sh.MID + 7, 9, (-1, 0, 0)),
                                      (6, sh.TOP + 3, 0, (0, 0, 1)))):
        cells = vein_line(p, x, y, z, n, length=7, seed=60 + i)
        if cells:
            vein(p, f"incline_vein_{i}", cells, n, scale=1.2, variant=i)
    zone_decor(p, "incline_dust", "embers", (5, sh.MID + 1, 3), (10, sh.MID + 6, 11), 0.5)
    sh.balustrade(p, sh.MINE)
    ambush(p, "incline_wave", [(7, sh.MID + 1, 4), (2, sh.side_level(9) + 1, 9), (8, sh.TOP + 1, 6)],
           [("squire", 1, 1), ("hound", 1, 1)])
    return finish(p)


def great_shaft():
    return _great_shaft(_piece)


def pieces():
    return [mine_gallery(), mine_gallery_collapsed(), mine_gallery_flooded(), mine_gallery_veins(), mine_bend(),
            mine_fork(), mine_cavern(), mine_crusher(), mine_incline(), great_shaft(), mine_cache(),
            mine_vein_alcove()]
