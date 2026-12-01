"""Décor des Cimes en blocs : statues de chevaliers, braseros, lampes ambrées, étais et rails, filons, forge,
parapets, escaliers taillés, ciel ; grandes chaînes et bannières en marqueurs `decor`. Réexporté par `lib`."""
from .lib import *  # noqa: F401,F403
from .lib import _mix  # noqa: F401


def frame_at(ox, oy, oz, facing):
    """Repère local d'une statue : (u à droite, y, v vers `facing`) -> (x, y, z) du monde."""
    fx, fz = TOWARD[facing]
    rx, rz = TOWARD[RIGHT[facing]]
    return lambda u, y, v: (ox + u * rx + v * fx, oy + y, oz + u * rz + v * fz)


def statue(p, ox, oy, oz, facing, colossal=False):
    """Statue de chevalier en blocs (épée plantée devant, mains sur le pommeau), petite (~7) ou colossale (~20)."""
    at = frame_at(ox, oy, oz, facing)
    left, right = RIGHT[RIGHT[RIGHT[facing]]], RIGHT[facing]

    def put(u, y, v, state):
        x, yy, z = at(u, y, v)
        if p.inside(x, yy, z):
            p.set(x, yy, z, state)

    def box(u0, u1, y0, y1, v0, v1, state):
        for u in range(u0, u1 + 1):
            for y in range(y0, y1 + 1):
                for v in range(v0, v1 + 1):
                    put(u, y, v, state(u, y, v) if callable(state) else state)

    if not colossal:
        box(-1, 1, 0, 0, -1, 1, TUFF_BRICKS_CHISELED)
        box(0, 0, 1, 4, 0, 0, BASALT_POL)
        put(-1, 4, 0, stairs("polished_tuff", right, "top"))
        put(1, 4, 0, stairs("polished_tuff", left, "top"))
        put(0, 3, 0, CU_WEATHERED)
        put(0, 5, 0, TUFF_CHISELED)
        put(0, 6, 0, slab("waxed_oxidized_cut_copper"))
        put(0, 1, 1, wall("polished_tuff"))
        put(0, 2, 1, wall("polished_tuff"))
        put(0, 3, 1, BRONZE_CHISELED)
        return
    box(-4, 4, 0, 2, -3, 3, lambda u, y, v: TUFF_BRICKS_CHISELED if y == 1 else TUFF_BRICKS)
    box(-4, 4, 2, 2, -3, 3, TUFF_POL)
    for u, v, f in [(u, -4, OPPOSITE[facing]) for u in range(-4, 5)] + [(u, 4, facing) for u in range(-4, 5)]:
        put(u, 0, v, stairs("tuff_brick", f))
    for u in (-2, -1, 1, 2):  # jambes et grèves
        box(u, u, 3, 8, -1, 0, lambda uu, y, v: TUFF_BRICKS_CHISELED if y == 6 else BASALT_POL)
        put(u, 3, 1, stairs("waxed_cut_copper", OPPOSITE[facing]))
    box(-2, 2, 9, 10, -1, 1, CU_WEATHERED)  # tassette de bronze patiné
    box(-2, 2, 11, 15, -1, 1, lambda u, y, v: BRONZE_CHISELED if y == 11 else (BRONZE if v == 1 and y > 11 else TUFF_POL))
    for s in (-1, 1):  # épaulières et bras
        box(min(3 * s, 4 * s), max(3 * s, 4 * s), 15, 16, -1, 1, CU_OXIDIZED)
        box(3 * s, 3 * s, 12, 14, 0, 0, BASALT_POL)
        put(2 * s, 12, 1, BASALT_POL)
        put(2 * s, 11, 1, BASALT_POL)
        put(s, 11, 2, CU_WEATHERED)
    put(0, 11, 2, CU_WEATHERED)
    box(-2, 2, 10, 10, 2, 2, BRONZE_CHISELED)  # garde de l'épée
    put(0, 12, 2, BRONZE_BLOCK)  # pommeau
    box(0, 0, 3, 9, 2, 2, mc("polished_diorite"))  # lame plantée
    put(0, 3, 3, stairs("polished_diorite", OPPOSITE[facing]))
    box(-1, 1, 16, 18, -1, 1, TUFF_BRICKS_CHISELED)  # heaume
    box(-1, 1, 17, 17, 1, 1, BLACKSTONE)  # visière
    put(0, 17, 1, IRON_BARS)
    box(0, 0, 19, 19, -1, 1, CU_OXIDIZED)  # cimier
    put(0, 19, -2, stairs("waxed_oxidized_cut_copper", facing, "top"))


def brazier(p, x, y, z, kind="fire"):
    """Brasero sur socle de bronze : `fire` (feu de camp) ou `lava` (chaudron de lave)."""
    p.set(x, y, z, BRONZE_CHISELED)
    p.set(x, y + 1, z, campfire() if kind == "fire" else LAVA_CAULDRON)


def niche_lamp(p, x, y, z, normal, spread=True):
    """Applique ambrée : nœud de filon dense pris dans le mur en (x, y, z), `normal` (dx, dz) vers la salle ; un
    éclat de filon le prolonge en diagonale dans la paroi (côté seedé) quand la pierre voisine s'y prête : une
    fêlure qui éclaire, jamais un carré net."""
    p.set(x, y, z, AMBER_DENSE)
    if not spread:
        return
    ux, uz = (0, 1) if normal[0] else (1, 0)
    r = _mix(p.seed, x, y, z, 17)
    s, dy = (1 if r < 0.5 else -1), (1 if int(r * 4) % 2 else -1)
    for a, b in ((s, dy), (-s, -dy), (s, -dy), (-s, dy)):
        c = (x + ux * a, y + b, z + uz * a)
        front = (c[0] + normal[0], c[1], c[2] + normal[1])
        if (p.inside(*c) and c in p.filler and c not in p.protected and full_cube(p.get(*c))
                and not p.near_door(c[0], c[2], 0) and p.inside(*front) and no_collision(p.get(*front))):
            p.set(*c, AMBER)
            return


def wall_lamp(p, x, y, z, normal, reach=3):
    """Applique ambrée sur une paroi irrégulière : part de (x, y, z) et recule dans la roche (à l'opposé de `normal`)
    jusqu'au premier bloc plein dont la face donne sur l'air, puis y pose `niche_lamp`. Rend la case, ou None."""
    for k in range(reach + 1):
        c = (x - normal[0] * k, y, z - normal[1] * k)
        front = (c[0] + normal[0], y, c[2] + normal[1])
        if not (0 < c[0] < p.w - 1 and 0 < c[2] < p.d - 1):
            return None
        if full_cube(p.get(*c)) and c not in p.protected and no_collision(p.get(*front)):
            niche_lamp(p, c[0], y, c[2], normal)
            return c
    return None


def lava_grate(p, x, y, z):
    """Fosse de lave sous grille de bronze au sol (la grille est à y, la lave à y - 1, cernée de pierre)."""
    p.set(x, y, z, GRATE)
    p.set(x, y - 1, z, LAVA)
    for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0)):
        n = (x + dx, y - 1 + dy, z + dz)
        if p.inside(*n) and base(p.get(*n)) != "lava" and no_collision(p.get(*n)):
            p.set(*n, BASALT_SMOOTH)


def hang(p, x, z, top, length=2, lamp=LANTERN):
    """Chaîne courte depuis le plafond (bloc plein à `top`) puis lanterne ; rend la hauteur de la lanterne."""
    for y in range(top - 1, top - 1 - length, -1):
        p.set(x, y, z, CHAIN)
    p.set(x, top - 1 - length, z, lamp)
    return top - 1 - length


def mine_prop(p, axis, at, lo, hi, y_floor, height=5, lamp=True, heavy=False):
    """Étai des Cimes en travers d'une galerie : jambes massives de chêne noir sur dé de tuf ciselé, ferrures de
    cuivre oxydé (frette à mi-hauteur, sabot sous le chapeau), chapeau de chêne noir aux abouts de bronze, jambes de
    force sous le chapeau, lampe de mine pendue ; `heavy` : chapeau doublé d'une sous-poutre ; même repère que `rib`."""
    def put(u, y, state, only_air=False):
        x, z = (at, u) if axis == "x" else (u, at)
        if p.inside(x, y, z) and (not only_air or no_collision(p.get(x, y, z))):
            p.set(x, y, z, state)
    beam_axis = "z" if axis == "x" else "x"
    ring = y_floor + 1 + max(1, height // 2)
    for y in range(y_floor + 1, y_floor + height + 1):
        state = TUFF_BRICKS_CHISELED if y == y_floor + 1 else (
            CU_CHISELED_OX if y == y_floor + height else (CU_OXIDIZED if y == ring else log("dark_oak", "y", False)))
        put(lo, y, state)
        put(hi, y, state)
    mid = (lo + hi) // 2
    for u in range(lo, hi + 1):
        put(u, y_floor + height + 1, BRONZE_CHISELED if u in (lo, hi) else log("dark_oak", beam_axis, False))
    toward_lo = ("north", "south") if axis == "x" else ("west", "east")
    if hi - lo >= 4:  # jambes de force
        put(lo + 1, y_floor + height, stairs("dark_oak", toward_lo[0], "top"), True)
        put(hi - 1, y_floor + height, stairs("dark_oak", toward_lo[1], "top"), True)
    if heavy and hi - lo >= 6:
        for u in range(lo + 2, hi - 1):
            put(u, y_floor + height, slab("dark_oak", "top"), True)
    if lamp:
        put(mid, y_floor + height, CHAIN if heavy else LANTERN)
        if heavy:
            put(mid, y_floor + height - 1, LANTERN)


def rails(p, cells, y):
    """Rails sur le sol (cases posées à y, la voie se forme selon les voisines)."""
    cells = set(cells)
    for x, z in sorted(cells):
        ns = (x, z - 1) in cells or (x, z + 1) in cells
        ew = (x - 1, z) in cells or (x + 1, z) in cells
        shape = "north_south" if ns or not ew else "east_west"
        if ns and ew:
            n, s, e, w = ((x, z - 1) in cells, (x, z + 1) in cells, (x + 1, z) in cells, (x - 1, z) in cells)
            shape = {(True, False, True, False): "north_east", (True, False, False, True): "north_west",
                     (False, True, True, False): "south_east", (False, True, False, True): "south_west"}.get(
                (n, s, e, w), "north_south")
        p.set(x, y, z, rail(shape))


def vein(p, mid, face_cells, normal, decor=True, scale=1.0, variant=0):
    """Filon ambré : blocs `amber_vein` pris dans la paroi sur `face_cells` [(x, y, z) du mur], nœuds denses
    semés le long de la veine, `normal` vers la salle ; marqueur `decor` kind `vein` posé sur l'air devant le filon."""
    for i, (x, y, z) in enumerate(sorted(face_cells)):
        p.set(x, y, z, AMBER_DENSE if _mix(p.seed, x, y, z, 5) < 0.3 else AMBER)
    if decor:
        front = [(x + normal[0], y + normal[1], z + normal[2]) for x, y, z in face_cells]
        lo = [min(c[i] for c in front) for i in range(3)]
        hi = [max(c[i] for c in front) for i in range(3)]
        facing = FACING_OF.get((normal[0], normal[2]), "north")
        p.marker(mid, "decor", box=(lo, hi), facing=facing,
                 params={"kind": "vein", "scale": scale, "variant": variant})


def vein_line(p, x, y, z, normal, length=6, seed=0):
    """Tracé de filon : ligne brisée en diagonale le long d'un mur plan (normal horizontal), épaisse d'un bloc,
    de deux par endroits ; la pente se retourne parfois (la veine se brise). Rend les cases du mur."""
    ux, uz = (0, 1) if normal[0] else (1, 0)
    cells, cy = [], y
    slope = 1 if _mix(p.seed, seed, 71) < 0.5 else -1
    for i in range(length):
        cx, cz = x + ux * i, z + uz * i
        cells.append((cx, cy, cz))
        r = _mix(p.seed, seed, i, 77)
        if r < 0.18:
            slope = -slope
        if r > 0.35:
            cy += slope
            if r > 0.7:
                cells.append((cx, cy, cz))
    return [c for c in dict.fromkeys(cells) if p.inside(*c) and full_cube(p.get(*c)) and c not in p.protected
            and no_collision(p.get(c[0] + normal[0], c[1], c[2] + normal[2]))]


def anvil(p, x, y, z, facing="north"):
    """Enclume de forge sur billot de basalte."""
    p.set(x, y, z, BASALT_POL)
    p.set(x, y + 1, z, anvil_block(facing))


def bellows(p, x, y, z, facing):
    """Soufflet de forge : caisse (tonneau), plateaux en trappes, tuyère de bronze vers `facing`."""
    p.set(x, y, z, mc("barrel", facing=facing, open="false"))
    p.set(x, y + 1, z, trapdoor("dark_oak", facing, "bottom"))
    fx, fz = TOWARD[facing]
    p.set(x + fx, y, z + fz, BRONZE)


def parapet(p, cells, y, post_every=4, material="tuff_brick"):
    """Parapet : murets sur les cases `cells` (à y), plots ciselés tous les `post_every`."""
    for i, (x, z) in enumerate(sorted(cells)):
        p.set(x, y, z, TUFF_BRICKS_CHISELED if post_every and i % post_every == 0 else wall(material))


def chain_decor(p, mid, x, y, z, length, scale=1.0, facing="north"):
    """Grande chaîne rendue par le client (marqueur decor `chain`), pendue sous l'air (x, y, z)."""
    p.marker(mid, "decor", pos=(x, y, z), facing=facing, params={"kind": "chain", "length": length, "scale": scale})


def banner_decor(p, mid, x, y, z, facing, length=8, variant=0, scale=1.0):
    """Grande bannière rendue par le client (marqueur decor `banner`), `facing` = côté visible."""
    p.marker(mid, "decor", pos=(x, y, z), facing=facing,
             params={"kind": "banner", "length": length, "variant": variant, "scale": scale})


def zone_decor(p, mid, kind, lo, hi, scale=1.0):
    """Braises (`embers`) ou brume (`mist`) dans une zone."""
    p.marker(mid, "decor", box=(lo, hi), facing="north", params={"kind": kind, "scale": scale})


def stair_run(p, path, y0, rise, width=3, material="tuff_brick", fill=TUFF_BRICKS):
    """Escalier taillé le long de `path` [(x, z) du milieu, case par case] : monte de `rise` blocs depuis le sol y0,
    une marche (ou un palier) par case, `width` de large, plein dessous. Rend la hauteur du dernier sol."""
    n = len(path)
    top = y0
    for i, (x, z) in enumerate(path):
        level = y0 + (rise * (i + 1)) // n
        nxt = path[i + 1] if i + 1 < n else (2 * x - path[i - 1][0], 2 * z - path[i - 1][1])
        dx, dz = nxt[0] - x, nxt[1] - z
        facing = FACING_OF.get((dx, dz), "north")
        px, pz = (-dz, dx)
        stepping = level > (y0 + (rise * i) // n if i else y0)
        for k in range(-(width // 2), width - width // 2):
            cx, cz = x + px * k, z + pz * k
            for y in range(y0 + 1 if y0 + 1 <= level - 1 else level, level):
                p.set(cx, y, cz, fill)
            if level > y0:
                p.set(cx, level, cz, stairs(material, facing) if stepping and i < n - 1 else slab_full(material))
        top = level
    return top


def slab_full(material):
    """Bloc plein assorti à `material` de marche (palier)."""
    return {"tuff_brick": TUFF_BRICKS, "polished_tuff": TUFF_POL, "cobbled_deepslate": COBBLED,
            "deepslate_tile": DEEP_TILES, "waxed_cut_copper": BRONZE}.get(material, TUFF_BRICKS)


def sky(p, cells, y):
    """Ciel ouvert : barrières invisibles à y au-dessus des colonnes `cells` (le client dessine le ciel)."""
    p.open_sky = True
    for x, z in cells:
        p.set(x, y, z, BARRIER)
