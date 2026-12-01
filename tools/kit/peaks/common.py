"""Gabarits partagés (couloir, salle, escalier de liaison, grande salle à sortie haute) et pièces `side` des Cimes."""
from .analysis import finish
from .ascent_lib import bracket_banner, safe_parapet
from .kitb import crystal, mannequin, rack
from .lib import *  # noqa: F401,F403
from .lib import _mix

ARMS = {"north": rect(5, 10, 1, 4), "south": rect(5, 10, 11, 14), "west": rect(1, 4, 5, 10), "east": rect(11, 14, 5, 10)}


# ---------------------------------------------------------------- gabarits
def corridor(p, sides, height=6, style="hall", center=None):
    """Couloir 1 x 1 x 1 : carrefour central et bras vers chaque sortie (ordre du contrat), habillé selon `style`
    (`hall` maçonné à arcs trapus, `mine` galerie brute à étais et rails, `forge` maçonnerie de basalte)."""
    p.solid(mine_rock if style == "mine" else None)
    cells = set(center or rect(4, 11, 4, 11))
    for side in sides:
        cells |= ARMS[side]
    if style == "mine":
        cave(p, cells, FLOOR, height - 1, rough=2, ceiling=2, skin=skin_mine, floor=mine_floor)
    else:
        room(p, cells, FLOOR, height)
    for side in sides:
        p.exit(side, (0, 0, 0), depth=1)
    for side in sides:
        axis = "z" if side in ("north", "south") else "x"
        at = {"north": 2, "south": 13, "west": 2, "east": 13}[side]
        if style == "mine":
            mine_prop(p, axis, at, 4, 11, FLOOR, height=min(height - 2, 5))
        else:
            rib(p, axis, at, 5, 10, FLOOR, FLOOR + height)
    return cells


def axis_of_run(side):
    """Axe le long duquel court un bras qui mène à `side` ('z' pour nord/sud)."""
    return "z" if side in ("north", "south") else "x"


def hall(p, exits, height=8, cells=None, skin=skin_masonry):
    """Salle d'un seul niveau sur toute la pièce (murs à 1 bloc du bord), sorties [(side, cell)] au niveau 0."""
    p.solid()
    cells = cells or rect(1, p.w - 2, 1, p.d - 2)
    room(p, cells, FLOOR, height, skin=skin)
    for side, cell in exits:
        p.exit(side, cell, depth=1)
    return cells


def climb(p, height=24, material="tuff_brick", skin=skin_masonry):
    """Liaison verticale 1 x 2 x 1 : entrée S au niveau 0, sortie N au niveau 1 ; escalier tournant autour d'un
    pilier gravé (sud -> est -> nord), palier haut devant la porte nord."""
    p.solid()
    cells = rect(1, 14, 1, 14)
    room(p, cells, FLOOR, height, skin=skin)
    p.exit("south", (0, 0, 0), depth=1)
    p.exit("north", (0, 1, 0), depth=1)
    pillar(p, 6, 6, 4, FLOOR + 1, FLOOR + height)
    path = [(x, 12) for x in range(7, 13)] + [(12, z) for z in range(11, 1, -1)]
    top = stair_run(p, path, FLOOR, CELL, width=3, material=material)
    assert top == FLOOR + CELL, (p.id, top)
    for x, z in rect(5, 10, 1, 3):  # palier haut
        for y in range(FLOOR + 1, FLOOR + CELL):
            p.set(x, y, z, TUFF_BRICKS)
        p.set(x, FLOOR + CELL, z, TUFF_POL if (x + z) % 2 else TUFF_BRICKS)
    return path


def grand(p, entry, out, height=26, nave=None, stair_x=(18, 29), skin=skin_masonry, open_sky=False):
    """Grande salle 3 x 2 x N : entrée au sud (niveau 0), sortie haute au nord (cellule [1,1,0]) par un grand
    escalier axial de 16 marches et un balcon ; `open_sky` : à ciel ouvert (barrières en haut). Rend (cellules du sol
    bas, cellules du balcon)."""
    p.solid()
    nave = nave or rect(4, p.w - 5, 1, p.d - 2)
    if open_sky:
        outdoor(p, nave, FLOOR)
        xs, zs = [c[0] for c in nave], [c[1] for c in nave]
        p.skin(skin, (min(xs) - 1, FLOOR, min(zs) - 1, max(xs) + 1, p.h - 1, max(zs) + 1))
    else:
        room(p, nave, FLOOR, height, skin=skin)
    p.exit(*entry, depth=1)
    p.exit(*out, depth=1)
    x0, x1 = stair_x
    landing = rect(x0 - 4, x1 + 4, 1, 4)
    for x, z in landing:
        for y in range(FLOOR + 1, FLOOR + CELL):
            p.set(x, y, z, TUFF_BRICKS)
        p.set(x, FLOOR + CELL, z, TUFF_POL if (x + z) % 3 else TUFF_BRICKS_CHISELED)
    for i in range(CELL - 1):  # 15 marches puis le balcon
        z = 5 + (CELL - 2 - i)
        y = FLOOR + 1 + i
        for x in range(x0 - 1, x1 + 2):
            for yy in range(FLOOR + 1, y):
                p.set(x, yy, z, TUFF_BRICKS)
            edge = x in (x0 - 1, x1 + 1)
            lamp = edge and i % 3 == 1
            p.set(x, y, z, bulb() if lamp else (TUFF_BRICKS_CHISELED if edge else stairs("tuff_brick", "north")))
            if edge:
                p.set(x, y + 1, z, wall("tuff_brick"))
    for x in range(x0 - 4, x1 + 5):  # garde-corps du balcon
        if not x0 - 1 <= x <= x1 + 1:
            p.set(x, FLOOR + CELL + 1, 4, wall("tuff_brick"))
    for z in range(1, 4):
        for x in (x0 - 4, x1 + 4):
            if p.is_air(x - 1 if x < x0 else x + 1, FLOOR + CELL, z):
                p.set(x, FLOOR + CELL + 1, z, wall("tuff_brick"))
    low = {(x, z) for x, z in nave if z >= 20 or not (x0 - 4 <= x <= x1 + 4)}
    return low, landing


def outdoor(p, cells, y_floor, wall_h=6):
    """Terrasse extérieure : sol, ciel en barrières en haut de la pièce, colonnes d'air jusqu'au ciel."""
    p.carve(cells, y_floor + 1, p.h - 2)
    p.floor(cells, y_floor)
    sky(p, cells, p.h - 1)


# ---------------------------------------------------------------- pièces side
def alcove_offering():
    """Chapelle d'offrande commune : nef à arc trapu, abside creusée dans le mur nord avec un chevalier de pierre
    nimbé d'ambre, autel de basalte aux offrandes devant lui, braseros sur socles, bannières le long de la nef,
    coffret au pied de l'autel."""
    p = Piece("alcove_offering", "dead_end", "treasure", act="", slot="side", style="", weight=6, max_count=0)
    p.solid()
    room(p, rect(4, 11, 4, 14), FLOOR, 8)
    p.carve(rect(5, 9, 2, 3), FLOOR + 1, FLOOR + 9)  # abside
    p.floor(rect(5, 9, 2, 3), FLOOR, lambda q, x, z: TUFF_BRICKS_CHISELED)
    for x, z in rect(5, 9, 2, 3):
        p.set(x, FLOOR + 1, z, TUFF_POL)
    p.exit("south", (0, 0, 0), depth=1)
    rib(p, "z", 11, 4, 11, FLOOR, FLOOR + 8)
    statue(p, 7, FLOOR + 2, 3, "south")
    for k, y in enumerate(range(FLOOR + 3, FLOOR + 10)):  # nimbe : deux veines qui montent et se rejoignent
        for x in (5, 9):
            if y % 2 or k in (2, 3):
                p.set(x, y, 1, AMBER_DENSE if y % 2 else AMBER)
    for x in range(5, 10):
        p.set(x, FLOOR + 9, 1, AMBER_DENSE if x == 7 else AMBER)
    for x, z in rect(5, 9, 6, 6):  # autel : plateau de tuf poli sur basalte, frise de bronze
        p.set(x, FLOOR + 1, z, BASALT_POL if x in (5, 9) else stairs("polished_tuff", "north", "top"))
    for x in (6, 8):
        p.set(x, FLOOR + 2, 6, LANTERN_STAND)
    p.set(7, FLOOR + 2, 6, BRONZE_CHISELED)
    for x in (4, 11):
        brazier(p, x, FLOOR + 1, 5)
    for x, z in rect(6, 9, 8, 13):
        p.set(x, FLOOR, z, TUFF_BRICKS_CHISELED if (x + z) % 2 else BRONZE)
    chest(p, "offering", 9, FLOOR + 1, 7, "south")
    for i, (x, f) in enumerate(((4, "east"), (11, "west"))):
        banner_decor(p, f"offering_banner_{i}", x, FLOOR + 7, 9, f, length=4, variant=i + 2)
    for z in (9, 12):
        niche_lamp(p, 3, FLOOR + 3, z, (1, 0))
        niche_lamp(p, 12, FLOOR + 3, z, (-1, 0))
    hang(p, 7, 10, FLOOR + 9, 2)
    zone_decor(p, "offering_embers", "embers", (6, FLOOR + 2, 4), (8, FLOOR + 5, 6), 0.5)
    return finish(p)


def mine_cache():
    """Cache de mineurs : galerie à étais, mur fissuré qui s'ouvre au levier caché contre un étai, réserve derrière."""
    p = Piece("mine_cache", "dead_end", "treasure", act="galleries", slot="side", style="mine", weight=6, max_count=1)
    p.solid(mine_rock)
    cave(p, rect(5, 10, 8, 14), FLOOR, 5, rough=1, ceiling=1, skin=skin_mine, floor=mine_floor)
    p.exit("south", (0, 0, 0), depth=1)
    mine_prop(p, "z", 12, 5, 10, FLOOR, height=4)
    mine_prop(p, "z", 9, 5, 10, FLOOR, height=4, lamp=False)
    room(p, rect(3, 12, 2, 6), FLOOR, 5, skin=skin_mine, floor=mine_floor)
    p.fill(2, FLOOR + 1, 7, 13, FLOOR + 8, 7, lambda x, y, z: COBBLED if y < FLOOR + 5 else DEEPSLATE)
    hidden_door(p, "cracked_wall", (6, FLOOR + 1, 7), (9, FLOOR + 4, 7))
    lever_marker(p, "cache_lever", 6, FLOOR + 2, 10, "east", ["cracked_wall"])
    p.set(5, FLOOR + 2, 10, log("dark_oak", "y", False))
    chest(p, "cache", 7, FLOOR + 1, 3, "south")
    p.set(3, FLOOR + 1, 2, BARREL)
    p.set(4, FLOOR + 1, 2, BARREL)
    p.set(12, FLOOR + 1, 2, AMBER)
    p.set(12, FLOOR + 1, 3, BASALT_SMOOTH)
    rails(p, rect(8, 8, 8, 14), FLOOR + 1)
    hang(p, 9, 4, FLOOR + 6, 1)
    vein(p, "cache_vein", vein_line(p, 2, FLOOR + 2, 3, (1, 0, 0), 3, seed=1), (1, 0, 0))
    return finish(p)


def mine_vein_alcove():
    """Alcôve du filon : caverne aux parois ambrées, stèle du fragment 6 au fond, coffret de mineur sur l'estrade."""
    p = Piece("mine_vein_alcove", "dead_end", "treasure", act="galleries", slot="side", style="mine", weight=6,
              max_count=1)
    p.solid(mine_rock)
    cave(p, rect(3, 12, 3, 14), FLOOR, 6, rough=2, ceiling=3, skin=skin_mine, floor=mine_floor)
    p.exit("south", (0, 0, 0), depth=1)
    for x, z in rect(6, 9, 3, 5):
        p.set(x, FLOOR + 1, z, TUFF_POL if z < 5 else stairs("polished_tuff", "north"))
    fragment(p, "fragment_6", 6, 7, FLOOR + 2, 4, "south")
    chest(p, "vein_chest", 9, FLOOR + 2, 3, "south")
    for i, (x, z, n) in enumerate(((2, 6, (1, 0, 0)), (13, 7, (-1, 0, 0)), (5, 2, (0, 0, 1)))):
        cells = [(x, FLOOR + 2 + k, z) for k in range(4)] if n[2] == 0 else [(x + k, FLOOR + 3, z) for k in range(6)]
        cells = [c for c in cells if full_cube(p.get(*c))
                 and p.is_air(c[0] + n[0], c[1], c[2] + n[2])]
        if cells:
            vein(p, f"vein_{i}", cells, n)
    mine_prop(p, "z", 12, 3, 12, FLOOR, height=5)
    for x, z, h in ((4, 5, 4), (11, 5, 5), (4, 10, 3), (11, 11, 3), (10, 4, 2)):  # éclats autour de la stèle
        if no_collision(p.get(x, FLOOR + 1, z)):
            crystal(p, x, FLOOR + 1, z, h)
    for x, z in ((6, 8), (9, 10)):  # éclats pendus à la voûte
        y = FLOOR + 6
        while y < p.h - 2 and no_collision(p.get(x, y + 1, z)):
            y += 1
        if not no_collision(p.get(x, y + 1, z)):
            crystal(p, x, y, z, 3, down=True, wide=False)
    for x in (5, 10):  # degrés de pierre devant l'estrade, braseros de cuivre
        brazier(p, x, FLOOR + 1, 6, "fire")
    zone_decor(p, "alcove_glow", "embers", (4, FLOOR + 1, 3), (11, FLOOR + 5, 8), 0.5)
    return finish(p)


def heart_vault():
    """Chambre forte de la forge : garde aux enclumes, mur de bronze qui s'ouvre au levier, coffre sur socle."""
    p = Piece("heart_vault", "dead_end", "treasure", act="heart", slot="side", style="forge", weight=6, max_count=1)
    p.solid()
    room(p, rect(3, 12, 8, 14), FLOOR, 6)
    room(p, rect(4, 11, 2, 6), FLOOR, 5)
    p.exit("south", (0, 0, 0), depth=1)
    hidden_door(p, "vault_door", (6, FLOOR + 1, 7), (9, FLOOR + 4, 7), state=CU_OXIDIZED)
    for x in range(3, 13):
        if not 6 <= x <= 9:
            for y in range(FLOOR + 1, FLOOR + 7):
                p.set(x, y, 7, BASALT_POL if x in (5, 10) else TUFF_BRICKS)
    anvil(p, 3, FLOOR + 1, 10, "south")
    lever_marker(p, "vault_lever", 4, FLOOR + 2, 12, "east", ["vault_door"])
    p.set(3, FLOOR + 2, 12, BASALT_POL)
    bellows(p, 12, FLOOR + 1, 10, "west")
    brazier(p, 12, FLOOR + 1, 13, "lava")
    p.fill(6, FLOOR + 1, 2, 9, FLOOR + 1, 3, TUFF_BRICKS_CHISELED)
    p.set(7, FLOOR + 1, 4, BRONZE_BLOCK)
    chest(p, "vault_chest", 8, FLOOR + 1, 4, "south", style="rare")
    for x in (4, 11):
        p.set(x, FLOOR + 1, 2, BRONZE_BLOCK)
        p.set(x, FLOOR + 2, 2, LANTERN_STAND)
        lava_grate(p, x, FLOOR, 5)
    for x in (5, 10):  # trésor : socles de basalte, lingots de bronze, armures d'apparat
        p.set(x, FLOOR + 1, 3, BASALT_POL)
        p.set(x, FLOOR + 2, 3, CU_CHISELED_WEA)
    mannequin(p, 4, FLOOR + 1, 4, "east", variant=1)
    mannequin(p, 11, FLOOR + 1, 4, "west", variant=2)
    banner_decor(p, "vault_banner", 7, FLOOR + 5, 2, "south", length=3, variant=1)
    rack(p, 3, 13, 5, 13, FLOOR + 1, (0, -1))
    mannequin(p, 12, FLOOR + 1, 12, "west", variant=0)
    for x in (6, 9):
        p.set(x, FLOOR + 6, 7, CU_CHISELED_OX)  # linteau gravé au-dessus du mur de bronze
    banner_decor(p, "vault_banner_front", 5, FLOOR + 6, 8, "south", length=3, variant=3)
    hang(p, 7, 10, FLOOR + 7, 2)
    return finish(p)


def heart_reliquary():
    """Reliquaire : chapelle de bronze, colonnes gravées, pupitre du fragment 7 sous un lustre de chaînes, coffre
    sur le retable."""
    p = Piece("heart_reliquary", "dead_end", "treasure", act="heart", slot="side", style="forge", weight=6,
              max_count=1)
    p.solid()
    room(p, rect(2, 13, 2, 14), FLOOR, 9)
    p.exit("south", (0, 0, 0), depth=2)
    for x, z in ((3, 4), (11, 4), (3, 10), (11, 10)):
        pillar(p, x, z, 2, FLOOR + 1, FLOOR + 9)
    for x, z in rect(5, 10, 3, 6):
        p.set(x, FLOOR, z, BRONZE if (x + z) % 2 else TUFF_BRICKS_CHISELED)
    for x in range(5, 11):
        p.set(x, FLOOR + 1, 2, TUFF_BRICKS_CHISELED)
    fragment(p, "fragment_7", 7, 7, FLOOR + 1, 4, "south", style="lectern")
    chest(p, "relic_chest", 8, FLOOR + 2, 2, "south")
    for x in (5, 10):
        brazier(p, x, FLOOR + 1, 3)
    for z in (6, 9, 12):
        niche_lamp(p, 1, FLOOR + 4, z, (1, 0))
        niche_lamp(p, 14, FLOOR + 4, z, (-1, 0))
    chain_decor(p, "relic_chain", 7, FLOOR + 9, 7, 4)
    hang(p, 8, 8, FLOOR + 10, 3)
    zone_decor(p, "relic_embers", "embers", (5, FLOOR + 1, 3), (10, FLOOR + 4, 6), 0.6)
    return finish(p)


def eyrie():
    """Aire : corniche à ciel ouvert, neige, parapet face au vide, stèle du fragment 8 battue par le vent, coffre
    de guetteur à côté."""
    p = Piece("eyrie", "dead_end", "treasure", act="ascent", slot="side", style="ledge", weight=6, max_count=1)
    p.solid()
    cells = rect(3, 12, 1, 14)
    outdoor(p, cells, FLOOR)
    for x, z in rect(3, 12, 1, 3):  # le vide : parapet, puis à-pic fermé par des barrières (vue dégagée)
        for y in range(1, FLOOR + 1):
            p.set(x, y, z, AIR)
        p.set(x, 0, z, SNOW_BLOCK)
    p.skin(skin_rock, (2, 0, 1, 13, p.h - 2, 15))
    p.fill(3, 0, 0, 12, p.h - 1, 0, BARRIER)
    p.exit("south", (0, 0, 0), depth=1)
    safe_parapet(p, {(x, 4) for x in range(3, 13)}, FLOOR + 1)
    for x, z in rect(3, 12, 5, 14):
        if _mix(p.seed, x, z) < 0.6 and not p.near_door(x, z, 0):
            p.set(x, FLOOR + 1, z, SNOW_LAYER)
    p.set(7, FLOOR + 1, 6, AIR)
    for x, z in rect(6, 9, 6, 7):
        p.set(x, FLOOR, z, TUFF_BRICKS_CHISELED)
        p.set(x, FLOOR + 1, z, AIR)
    fragment(p, "fragment_8", 8, 7, FLOOR + 1, 6, "south")
    chest(p, "eyrie_chest", 9, FLOOR + 1, 6, "south")
    for x in (4, 11):
        brazier(p, x, FLOOR + 1, 6)
    zone_decor(p, "eyrie_mist", "mist", (3, 1, 1), (12, FLOOR + 3, 3), 1.5)
    return finish(p)


def ascent_cache():
    """Cache de l'ascension : faille dans la roche, neige soufflée, coffre au fond sous un auvent de bronze."""
    p = Piece("ascent_cache", "dead_end", "treasure", act="ascent", slot="side", style="stairs", weight=6,
              max_count=1)
    p.solid()
    cave(p, rect(6, 9, 4, 14) | rect(4, 11, 3, 6), FLOOR, 5, rough=2, ceiling=3)
    p.exit("south", (0, 0, 0), depth=1)
    chest(p, "ascent_chest", 7, FLOOR + 1, 3, "south")
    p.fill(6, FLOOR + 4, 3, 9, FLOOR + 4, 3, slab("waxed_oxidized_cut_copper", "top"))
    for x in (5, 10):
        brazier(p, x, FLOOR + 1, 4)
    for x, z in ((4, 5), (11, 5)):  # colonnes de glace tassée qui montent dans la faille
        for y in range(FLOOR + 1, FLOOR + 5):
            if no_collision(p.get(x, y, z)):
                p.set(x, y, z, POWDER_FREE_ICE if (y + x) % 3 else mc("blue_ice"))
    for x in (6, 9):  # pieds de l'auvent : piliers de basalte bagués de cuivre
        for y in range(FLOOR + 1, FLOOR + 4):
            p.set(x, y, 3, BASALT_POL if y != FLOOR + 2 else CU_OXIDIZED)
    p.set(8, FLOOR + 1, 4, slab("polished_tuff"))
    p.set(8, FLOOR + 2, 4, AIR)
    from .stairhall import drifts
    drifts(p, (1, FLOOR + 1, 1, 14, FLOOR + 6, 13), salt=6, deep=3)
    zone_decor(p, "cache_mist", "mist", (6, FLOOR + 1, 9), (9, FLOOR + 2, 13), 0.8)
    return finish(p)


def ambush(p, mid, points, entries, trigger="room", extra_links=(), **params):
    """Embuscade : un `mob_spawn` par point (pieds) et une vague `wave_trigger` posée au premier point qui les vise."""
    ids = []
    for i, (x, y, z) in enumerate(points):
        ids.append(f"{mid}_s{i}")
        spawn(p, ids[-1], x, y, z)
    wave(p, mid, pos=points[0], entries=entries, links=ids + list(extra_links), trigger=trigger, **params)


SIDE_PIECES = (mine_cache, mine_vein_alcove, heart_vault, heart_reliquary, eyrie, ascent_cache)
