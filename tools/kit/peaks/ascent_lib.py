"""Outils des actes 4 et 5 (pièces extérieures des Cimes) : falaise irrégulière, neige et glace, parapets brisés
mais sûrs, à-pic avec vue, escaliers taillés à flanc, monolithes, grands braseros, miroir d'une pièce 1 x 1."""
from .analysis import walk
from .lib import *  # noqa: F401,F403
from .lib import _mix


# ---------------------------------------------------------------- falaise
def roughen(p, box, y_min, passes=2, salt=0, thr=0.56):
    """Paroi irrégulière : creuse des alcôves (bruit seedé) dans le remplissage qui borde l'air, au-dessus de
    `y_min` (jamais à hauteur de marche), hors bord de pièce et hors abords des portes."""
    x0, y0, z0, x1, y1, z1 = box
    for k in range(passes):
        hits = []
        for x, y, z in sorted(p.filler):
            if not (x0 <= x <= x1 and max(y0, y_min) <= y <= y1 and z0 <= z <= z1):
                continue
            if x <= 0 or z <= 0 or x >= p.w - 1 or z >= p.d - 1 or y >= p.h - 2 or p.near_door(x, z, 2):
                continue
            if any(p.get(x + dx, y, z + dz) == AIR for dx, dz in N4) and p.noise(x, y, z, 3.5, salt + k) > thr:
                hits.append((x, y, z))
        for c in hits:
            p.set(*c, AIR)


def outcrops(p, box, y_min, salt=0, thr=0.7):
    """Saillies de roche collées à la paroi, au-dessus des têtes (corniches, surplombs)."""
    x0, y0, z0, x1, y1, z1 = box
    hits = []
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(max(y0, y_min), y1 + 1):
                if p.get(x, y, z) != AIR or p.near_door(x, z, 2):
                    continue
                if any((x + dx, y, z + dz) in p.filler for dx, dz in N4) and p.noise(x, y, z, 3, salt) > thr:
                    hits.append((x, y, z))
    for x, y, z in hits:
        p.set(x, y, z, rock(p, x, y, z))


def ice(p, box, chance=0.04, salt=0):
    """Glace avec parcimonie : quelques plaques de glace tassée dans la paroi exposée."""
    x0, y0, z0, x1, y1, z1 = box
    for x, y, z in sorted(p.filler):
        if x0 <= x <= x1 and y0 <= y <= y1 and z0 <= z <= z1 and _mix(p.seed, x, y, z, salt) < chance:
            if any(p.get(x + dx, y, z + dz) == AIR for dx, dz in N4):
                p.set(x, y, z, POWDER_FREE_ICE if _mix(p.seed, x, z, y, 3) < 0.7 else mc("blue_ice"))


def exposed(p, x, y, z):
    """Vrai si l'air de (x, y, z) monte jusqu'au ciel (barrières) sans rencontrer de bloc."""
    for yy in range(y, p.h):
        s = p.get(x, yy, z)
        if base(s) == "barrier":
            return True
        if not no_collision(s):
            return False
    return True


def snow_cover(p, box, chance=0.5, salt=0, blocks=0.0):
    """Neige soufflée hors du passage : couches de neige sur les surfaces exposées au ciel qu'on ne foule pas
    (saillies, sommets, éboulis), quelques blocs de neige sur les arêtes de roche ; sur le passage, seulement des
    congères contre les parois (`drifts`) : jamais d'aplat blanc ni de dalle blanche au milieu du chemin."""
    x0, y0, z0, x1, y1, z1 = box
    reserved = {tuple(m["pos"]) for m in p.markers if "pos" in m}
    path = walk(p, p.blocks)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if p.near_door(x, z, 0):
                continue
            for y in range(min(y1, p.h - 2), max(y0, 1) - 1, -1):
                s, below = p.get(x, y, z), p.get(x, y - 1, z)
                if s == AIR and is_floor(below) and full_cube(below) and exposed(p, x, y, z):
                    if any((x + dx, y + dy, z + dz) in path for dx in (-1, 0, 1) for dz in (-1, 0, 1)
                           for dy in (-2, -1, 0)):
                        break  # bord du chemin : la congère (drifts) s'en charge
                    r = _mix(p.seed, x, z, salt, 41)
                    if (x, y - 1, z) in p.filler and r < blocks:
                        p.set(x, y - 1, z, SNOW_BLOCK)
                    elif r < chance and (x, y, z) not in reserved:
                        p.set(x, y, z, mc("snow", layers=str(1 + int(p.noise(x, y, z, 2.5, salt) * 3))))
                    break
                if s != AIR and s is not None and base(s) not in ("barrier",):
                    break
    drifts(p, box, salt=salt, deep=1 + int(chance * 3), chance=min(0.85, 0.25 + chance))


def drifts(p, box, salt=0, deep=3, chance=0.7):
    """Congères : couches de neige de hauteur variée au pied des parois pleines (pas des murets), plus hautes dans
    les angles, jamais au milieu d'un passage, ni devant une porte, ni sur un marqueur."""
    x0, y0, z0, x1, y1, z1 = box
    reserved = {tuple(m["pos"]) for m in p.markers if "pos" in m}
    for x, y, z in sorted(walk(p, p.blocks)):
        if not (x0 <= x <= x1 and y0 <= y <= y1 and z0 <= z <= z1) or p.near_door(x, z, 1):
            continue
        if (x, y, z) in reserved or not (full_cube(p.get(x, y - 1, z)) and p.get(x, y, z) == AIR):
            continue
        rock_sides = sum(1 for dx, dz in N4 if opaque(p.get(x + dx, y, z + dz))
                         and opaque(p.get(x + dx, y + 1, z + dz)))
        if not rock_sides or _mix(p.seed, x, y, z, salt, 77) > chance:
            continue
        layers = max(1, min(deep, rock_sides + int(p.noise(x, y, z, 2.5, salt) * 3) - 1))
        p.set(x, y, z, mc("snow", layers=str(layers)))


def drop(p, cells, bottom=1, top=None, floor_fn=None):
    """À-pic : colonnes vidées de `bottom` au ciel, neige et glace au fond (la vue passe au-dessus)."""
    top = p.h - 2 if top is None else top
    for x, z in sorted(cells):
        for y in range(bottom, top + 1):
            p.set(x, y, z, AIR)
        r = _mix(p.seed, x, z, 17)
        p.set(x, bottom - 1, z, floor_fn(x, z) if floor_fn else (SNOW_BLOCK if r < 0.6 else (
            POWDER_FREE_ICE if r < 0.8 else COBBLED)))
        p.set(x, p.h - 1, z, BARRIER)
    p.open_sky = True


# ---------------------------------------------------------------- parapets et garde-corps
def safe_parapet(p, cells, y, broken=0.0, salt=0, post_every=4, material="tuff_brick"):
    """Parapet sur `cells` à y. Une brèche (`broken`) garde un moignon de dalle et des barrières : chute impossible."""
    for i, (x, z) in enumerate(sorted(cells)):
        if _mix(p.seed, x, z, salt, 5) < broken:
            p.set(x, y, z, slab("cobbled_deepslate") if _mix(p.seed, z, x, 6) < 0.6 else slab("tuff_brick"))
            p.set(x, y + 1, z, BARRIER)
            p.set(x, y + 2, z, BARRIER)
        elif post_every and i % post_every == 0:  # plot ciselé coiffé d'un muret : on ne monte pas dessus
            p.set(x, y, z, TUFF_BRICKS_CHISELED)
            p.set(x, y + 1, z, wall(material))
        else:
            p.set(x, y, z, wall(material))


def retaining(p, x, z, y_lo, y_top, state=TUFF_BRICKS, corbel=None):
    """Colonne de soutènement (de y_lo à y_top) sous un parapet ; `corbel` : (y, facing) d'un corbeau renversé."""
    for y in range(y_lo, y_top + 1):
        p.set(x, y, z, state if (y - y_lo) % 6 else TUFF_BRICKS_CHISELED)
    if corbel:
        cy, facing = corbel
        if p.inside(x, cy, z):
            p.set(x, cy, z, stairs("tuff_brick", facing, "top"))


# ---------------------------------------------------------------- escaliers taillés
def flight(p, path, y0, rise, width=3, material="tuff_brick", fill=None, under=3):
    """Volée de marches le long de `path` (milieu, case par case), une marche par case (la dernière en palier).
    Dessous : plein sur `under` blocs puis rien (volée en encorbellement) ; `fill(x, y, z)` choisit le plein.
    Rend [(x, z, niveau)] des cases posées."""
    n, out = len(path), []
    fill = fill or (lambda x, y, z: TUFF_BRICKS)
    for i, (x, z) in enumerate(path):
        level = y0 + (rise * (i + 1)) // n
        nxt = path[i + 1] if i + 1 < n else (2 * x - path[i - 1][0], 2 * z - path[i - 1][1])
        dx, dz = nxt[0] - x, nxt[1] - z
        facing = FACING_OF.get((dx, dz), "north")
        px, pz = (-dz, dx)
        for k in range(-(width // 2), width - width // 2):
            cx, cz = x + px * k, z + pz * k
            for y in range(max(y0 + 1, level - under), level):
                p.set(cx, y, cz, fill(cx, y, cz))
            p.set(cx, level, cz, stairs(material, facing) if i < n - 1 else slab_full(material))
            out.append((cx, cz, level))
    return out


# ---------------------------------------------------------------- monuments
def big_brazier(p, x, y, z, height=3, lava=True):
    """Grand brasero : fût de basalte gravé de `height`, vasque 3 x 3 de bronze, cœur de braise sous grille (ou feu) au centre."""
    for yy in range(y, y + height):
        p.set(x, yy, z, TUFF_BRICKS_CHISELED if yy == y else BASALT_POL)
    for dx, dz in N4:
        p.set(x + dx, y, z + dz, stairs("polished_tuff", FACING_OF[(-dx, -dz)]))
    top = y + height
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            corner = dx and dz
            p.set(x + dx, top, z + dz, CU_CHISELED_WEA if corner else (BRONZE_CHISELED if dx or dz else BRONZE_BLOCK))
    if lava:  # cœur de braise : roche à filon sous grille, jamais de lave ouverte (docs/CIMES.md, lave)
        p.set(x, top, z, AMBER_DENSE)
        p.set(x, top + 1, z, GRATE)
        for dx, dz in N4:
            p.set(x + dx, top + 1, z + dz, campfire())
    else:
        p.set(x, top + 1, z, campfire())
    return top + 1


def monolith(p, cx, cz, h, facing, y0=FLOOR + 1, broken=False, lean=0, salt=0):
    """Monolithe gravé 3 x 2 (large face vers `facing`) : socle, fût strié de bandes ciselées, filets de cuivre,
    cœur ambré sur la face ; `lean` : décalage d'un bloc vers `facing` tous les `lean` niveaux ; `broken` : sommet
    en dents et éclats au pied."""
    fx, fz = TOWARD[facing]
    rx, rz = TOWARD[RIGHT[facing]]
    shift = 0
    tops = {}
    for k in range(h):
        y = y0 + k
        if lean and k and k % lean == 0:
            shift += 1
        for u in (-1, 0, 1):
            for v in (0, -1):
                if broken and k >= h - 3 and _mix(p.seed, u, v, k, salt) < 0.25 + 0.25 * (k - h + 3):
                    continue
                x, z = cx + u * rx + v * fx + shift * fx, cz + u * rz + v * fz + shift * fz
                if not p.inside(x, y, z):
                    continue
                if k == 0:
                    st = TUFF_BRICKS_CHISELED
                elif k % 4 == 0:
                    st = TUFF_BRICKS_CHISELED if u else CU_CHISELED_OX
                elif u == 0 and v == 0 and k in (h // 2, h // 2 + 1) and not broken:
                    st = AMBER_DENSE if k == h // 2 else AMBER
                elif u == 0 and v == 0 and k % 4 == 2:
                    st = CU_OXIDIZED
                else:
                    st = BASALT_POL if (u + k) % 5 else TUFF_POL
                p.set(x, y, z, st)
                tops[(x, z)] = y
    for u in (-2, 2):  # empattement
        for v in (0, -1):
            x, z = cx + u * rx + v * fx, cz + u * rz + v * fz
            if p.inside(x, y0, z) and p.get(x, y0, z) == AIR:
                p.set(x, y0, z, stairs("polished_tuff", RIGHT[facing] if u < 0 else RIGHT[RIGHT[RIGHT[facing]]]))
    return tops


# ---------------------------------------------------------------- décor suspendu
def bracket_banner(p, mid, x, y, z, facing, length=6, variant=0, scale=1.0, bracket=CU_CHISELED_OX):
    """Bannière déchirée qui claque au vent, pendue à une console de bronze posée juste au-dessus du point."""
    if p.inside(x, y + 1, z):
        p.set(x, y + 1, z, bracket)
    banner_decor(p, mid, x, y, z, facing, length=length, variant=variant, scale=scale)


# ---------------------------------------------------------------- miroir
_SWAP = {"east": "west", "west": "east"}
_SHAPES = {"inner_left": "inner_right", "inner_right": "inner_left", "outer_left": "outer_right",
           "outer_right": "outer_left", "north_east": "north_west", "north_west": "north_east",
           "south_east": "south_west", "south_west": "south_east", "ascending_east": "ascending_west",
           "ascending_west": "ascending_east"}


def _mirror_state(s):
    if s is None or "[" not in s:
        return s
    name, rest = s[:-1].split("[", 1)
    kv = dict(item.split("=") for item in rest.split(","))
    if "facing" in kv:
        kv["facing"] = _SWAP.get(kv["facing"], kv["facing"])
    if "shape" in kv:
        kv["shape"] = _SHAPES.get(kv["shape"], kv["shape"])
    if "east" in kv and "west" in kv:
        kv["east"], kv["west"] = kv["west"], kv["east"]
    return name + "[" + ",".join(f"{k}={v}" for k, v in sorted(kv.items())) + "]"


def mirror_x(p):
    """Retourne la pièce est <-> ouest (avant `finish`) : blocs, sorties, points, marqueurs."""
    W = p.w - 1
    p.blocks = {(W - x, y, z): _mirror_state(s) for (x, y, z), s in p.blocks.items()}
    p.filler = {(W - x, y, z) for x, y, z in p.filler}
    p.protected = {(W - x, y, z) for x, y, z in p.protected}
    for e in p.exits:
        e["side"] = _SWAP.get(e["side"], e["side"])
        e["cell"][0] = p.size[0] - 1 - e["cell"][0]
    for pts in p.points.values():
        for pt in pts:
            pt[0] = W - pt[0]
    for m in p.markers:
        if "pos" in m:
            m["pos"][0] = W - m["pos"][0]
        else:
            lo, hi = m["box"]["min"], m["box"]["max"]
            lo[0], hi[0] = W - hi[0], W - lo[0]
        if m.get("facing"):
            m["facing"] = _SWAP.get(m["facing"], m["facing"])
