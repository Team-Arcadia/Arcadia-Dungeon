"""Outils des actes 2 et 3 (KIT-B) : rampes à bande libre, garde-corps automatiques, wagonnets, cages, cristaux
ambrés, râteliers, mannequins, lits de pierre, poutres. Rien ici ne touche aux autres actes."""
from .lib import *  # noqa: F401,F403
from .lib import _mix

N8 = [(dx, dz) for dx in (-1, 0, 1) for dz in (-1, 0, 1) if dx or dz]


def _dir(a, b):
    return FACING_OF.get((b[0] - a[0], b[1] - a[1]), "north")


def ramp(p, path, band, y0, rise, material="deepslate_tile", flat=DEEP_TILES, fill=COBBLED, thick=None):
    """Rampe taillée : `path` [(x, z)] case par case, `band` les cases du sol (chacune prend la hauteur de la case du
    chemin la plus proche) ; monte de `rise` depuis y0, une marche jamais dans un virage. `thick` : épaisseur sous la
    marche (None : plein jusqu'à y0 + 1). Rend {(x, z): niveau du sol}."""
    n = len(path)
    corner = {i for i in range(1, n - 1) if _dir(path[i - 1], path[i]) != _dir(path[i], path[i + 1])}
    eligible = [i for i in range(n - 1) if i not in corner and i - 1 not in corner]
    assert len(eligible) >= rise, (p.id, len(eligible), rise)
    picks = {eligible[int((k + 0.5) * len(eligible) / rise)] for k in range(rise)}
    levels, cur = [], y0
    for i in range(n):
        cur += i in picks
        levels.append(cur)
    owner = {}
    for c in band:
        best = None
        for i, (x, z) in enumerate(path):
            d = (max(abs(c[0] - x), abs(c[1] - z)), abs(c[0] - x) + abs(c[1] - z), i)
            if best is None or d < best:
                best = d
        owner[c] = best[2]
    surf = {}
    for (x, z), i in sorted(owner.items()):
        level = levels[i]
        nxt = path[i + 1] if i + 1 < n else path[i]
        prev = path[i - 1] if i else path[i]
        facing = _dir(path[i], nxt) if i + 1 < n else _dir(prev, path[i])
        step = i in picks
        p.set(x, level, z, stairs(material, facing) if step else flat)
        low = y0 + 1 if thick is None else level - thick
        for y in range(max(low, 1), level):
            p.set(x, y, z, fill)
        for y in range(level + 1, level + 4):
            if not no_collision(p.get(x, y, z)):
                p.set(x, y, z, AIR)
        surf[(x, z)] = level
    return surf


def guard(p, surf, rail=None, base_state=None, post=None, every=6, lamp=True, drop=3, skip=()):
    """Garde-corps partout où une case de `surf` borde un vide d'au moins `drop` blocs (8 voisines : pas de fente
    en diagonale) ; hauteur = la plus haute case voisine. Poteaux tous les `every` (lanterne dessus)."""
    rail = rail or wall("cobbled_deepslate")
    base_state = base_state or TUFF_BRICKS
    spots = {}
    for (x, z), level in surf.items():
        for dx, dz in N8:
            n = (x + dx, z + dz)
            if n in surf or n in skip or not p.inside(n[0], level, n[1]):
                continue
            if all(no_collision(p.get(n[0], y, n[1])) and not is_fluid(p.get(n[0], y, n[1]))
                   for y in range(max(0, level - drop + 1), level + 2)):
                spots[n] = max(spots.get(n, level), level)
    for (x, z), level in sorted(spots.items()):
        p.set(x, level, z, base_state)
        if post and (x + z) % every == 0:
            p.set(x, level + 1, z, post)
            if lamp and p.inside(x, level + 2, z) and no_collision(p.get(x, level + 2, z)):
                p.set(x, level + 2, z, LANTERN_STAND)
        else:
            p.set(x, level + 1, z, rail)
    return spots


def corbels(p, surf, every=6, state=None):
    """Consoles sous une rampe accrochée au mur : sous les cases qui touchent la roche, tous les `every`."""
    for (x, z), level in sorted(surf.items()):
        if (x + z) % every:
            continue
        for dx, dz in N4:
            w = (x + dx, z + dz)
            if w in surf or not p.inside(w[0], level - 1, w[1]) or no_collision(p.get(w[0], level - 1, w[1])):
                continue
            for k, y in enumerate(range(level - 2, level - 6, -1)):
                if y < 1:
                    break
                p.set(x, y, z, state or (TUFF_BRICKS_CHISELED if k == 0 else TUFF_BRICKS))
                ox, oz = x - dx, z - dz
                if k < 2 and (ox, oz) in surf and p.inside(ox, y, oz) and no_collision(p.get(ox, y, oz)):
                    p.set(ox, y, oz, stairs("tuff_brick", FACING_OF[(dx, dz)], "top"))
            break


def beam(p, a, b, y, axis_state=None):
    """Poutre de bois écorcé (axe selon la direction) de a=(x, z) à b=(x, z), à y."""
    (x0, z0), (x1, z1) = a, b
    if x0 == x1:
        for z in range(min(z0, z1), max(z0, z1) + 1):
            p.set(x0, y, z, axis_state or log("spruce", "z", stripped=False))
    else:
        for x in range(min(x0, x1), max(x0, x1) + 1):
            p.set(x, y, z0, axis_state or log("spruce", "x", stripped=False))


def timber(p, x0, z0, y0, y1, size=2, band=6):
    """Étai géant : fût de rondins `size` x `size`, frettes de bronze patiné tous les `band`, pied de tuf."""
    for y in range(y0, y1 + 1):
        for x in range(x0, x0 + size):
            for z in range(z0, z0 + size):
                ring = (y - y0) % band == band - 1
                p.set(x, y, z, TUFF_BRICKS if y == y0 else (CU_WEATHERED if ring else log("spruce", "y", False)))


def cart(p, x, y, z, axis="z", ore=None):
    """Wagonnet de mine en blocs : caisse de grilles de cuivre patiné, deux de long, chargée de roche à filon
    (minerai ambré) et de basalte."""
    dx, dz = (0, 1) if axis == "z" else (1, 0)
    for k in (0, 1):
        p.set(x + dx * k, y, z + dz * k, GRATE_OX)
        p.set(x + dx * k, y + 1, z + dz * k, (ore or AMBER) if k == 0 else BASALT_SMOOTH)


def cage(p, x, z, y_bottom, y_top_beam, size=3):
    """Cage de mine pendue : fond et toit de cuivre, barreaux, chaîne vanilla jusqu'à la poutre (y_top_beam)."""
    h = 3
    for dx in range(size):
        for dz in range(size):
            cx, cz = x + dx, z + dz
            edge = dx in (0, size - 1) or dz in (0, size - 1)
            p.set(cx, y_bottom, cz, CU_OXIDIZED if edge else BRONZE)
            for y in range(y_bottom + 1, y_bottom + h + 1):
                p.set(cx, y, cz, IRON_BARS if edge else AIR)
            p.set(cx, y_bottom + h + 1, cz, CU_CHISELED_OX if not edge else slab("waxed_oxidized_cut_copper"))
    mx, mz = x + size // 2, z + size // 2
    for y in range(y_bottom + h + 2, y_top_beam):
        p.set(mx, y, mz, CHAIN)


def crystal(p, x, y, z, height, down=False, wide=True):
    """Aiguille de roche à filon qui perce le sol (ou pend de la voûte, `down`) : pied en nœud dense, fût de roche
    fendue d'ambre qui se déhanche d'un bloc à mi-hauteur (côté seedé), pointe effilée en muret de tuf ; épaulements
    de roche en marches au pied, et un contrefort bas sur un côté : jamais de cube isolé ni de verre."""
    s = -1 if down else 1
    r = _mix(p.seed, x, y, z, 21)
    lean = N4[int(r * 4) % 4] if height >= 4 else (0, 0)
    cx, cz = x, z
    for k in range(height):
        yy = y + s * k
        if k == height // 2 + 1 and lean != (0, 0) and p.inside(cx + lean[0], yy, cz + lean[1])                     and no_collision(p.get(cx + lean[0], yy, cz + lean[1])):
            cx, cz = cx + lean[0], cz + lean[1]
        if not p.inside(cx, yy, cz):
            break
        tip = k == height - 1 and height > 1
        p.set(cx, yy, cz, wall("tuff") if tip else (AMBER_DENSE if k == 0 or k == height // 2 else AMBER))
        if wide and k == 0:  # épaulements de roche : la pierre se soulève autour de l'aiguille
            for dx, dz in N4:
                if _mix(p.seed, x + dx, yy, z + dz, 3) < 0.7 and p.inside(x + dx, yy, z + dz)                     and no_collision(p.get(x + dx, yy, z + dz)):
                    p.set(x + dx, yy, z + dz, stairs("cobbled_deepslate", FACING_OF[(-dx, -dz)],
                                                     "top" if down else "bottom"))
        elif wide and k == 1 and height >= 4:  # contrefort : un éclat bas adossé au fût
            dx, dz = N4[int(_mix(p.seed, x, yy, z, 4) * 4) % 4]
            if p.inside(x + dx, yy, z + dz) and no_collision(p.get(x + dx, yy, z + dz))                     and not no_collision(p.get(x + dx, yy - s, z + dz)):
                p.set(x + dx, yy, z + dz, wall("tuff"))


def mannequin(p, x, y, z, facing, variant=0):
    """Mannequin d'armure en blocs : socle, jambe, plastron de cuivre, épaulières, heaume."""
    right = RIGHT[facing]
    left = OPPOSITE[right]
    rx, rz = TOWARD[right]
    p.set(x, y, z, TUFF_BRICKS_CHISELED)
    p.set(x, y + 1, z, wall("polished_tuff"))
    p.set(x, y + 2, z, (CU_WEATHERED, BRONZE, CU_OXIDIZED)[variant % 3])
    p.set(x + rx, y + 2, z + rz, stairs("waxed_weathered_cut_copper", left, "top"))
    p.set(x - rx, y + 2, z - rz, stairs("waxed_weathered_cut_copper", right, "top"))
    p.set(x, y + 3, z, TUFF_CHISELED if variant % 2 else CU_CHISELED_WEA)


def rack(p, x0, z0, x1, z1, y, normal):
    """Râtelier d'armes contre un mur : montants de basalte poli coiffés de cuivre gravé, tablette de tuf poli,
    piques (paratonnerres) et hampes de chaîne."""
    cells = [(x, z) for x in range(min(x0, x1), max(x0, x1) + 1) for z in range(min(z0, z1), max(z0, z1) + 1)]
    for i, (x, z) in enumerate(cells):
        post = i % 3 == 0
        p.set(x, y, z, BASALT_POL if post else slab("polished_tuff", "top"))
        p.set(x, y + 1, z, BASALT_POL if post else mc("lightning_rod", facing="up", powered="false",
                                                      waterlogged="false"))
        p.set(x, y + 2, z, CU_CHISELED_OX if post else (mc("lightning_rod", facing="up", powered="false",
                                                           waterlogged="false") if i % 3 == 1 else CHAIN))


def stone_bed(p, x, y, z, toward, blanket="red"):
    """Lit de pierre : cadre de tuf poli 1 x 2, couverture (tapis), chevet de tuf ciselé ; tête vers `toward`."""
    dx, dz = TOWARD[toward]
    p.set(x, y, z, TUFF_POL)
    p.set(x + dx, y, z + dz, TUFF_POL)
    p.set(x, y + 1, z, mc(f"{blanket}_carpet"))
    p.set(x + dx, y + 1, z + dz, mc("light_gray_carpet"))
    hx, hz = x + 2 * dx, z + 2 * dz
    if p.inside(hx, y, hz) and no_collision(p.get(hx, y, hz)):
        p.set(hx, y, hz, TUFF_BRICKS_CHISELED)
        p.set(hx, y + 1, hz, slab("tuff_brick"))


def table(p, x0, z0, x1, z1, y, lamp=True):
    """Table de pierre : plateau de tuf poli sur pieds de basalte aux coins, ceinture de bronze, bancs de marches
    de tuf tout autour, lanterne au milieu."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            corner = x in (x0, x1) and z in (z0, z1)
            p.set(x, y, z, BASALT_POL if corner else slab("polished_tuff", "top"))
            p.set(x, y + 1, z, slab("waxed_cut_copper") if corner else AIR)
    if lamp:
        p.set((x0 + x1) // 2, y + 1, (z0 + z1) // 2, LANTERN_STAND)
        p.set((x0 + x1) // 2, y, (z0 + z1) // 2, BRONZE_CHISELED)
    for x in range(x0, x1 + 1):
        for z, f in ((z0 - 1, "north"), (z1 + 1, "south")):
            if p.inside(x, y, z) and no_collision(p.get(x, y, z)):
                p.set(x, y, z, stairs("tuff_brick", OPPOSITE[f]))


def wheel(p, cx, cy, z, r, axis="z"):
    """Grande roue de bois verticale (plan x-y si axis z) : jante de rondins, rayons, moyeu de bronze."""
    for dx in range(-r, r + 1):
        for dy in range(-r, r + 1):
            d = (dx * dx + dy * dy) ** 0.5
            x, y = cx + dx, cy + dy
            pos = (x, y, z) if axis == "z" else (z, y, x)
            if not p.inside(*pos):
                continue
            if r - 0.6 <= d <= r + 0.4:
                p.set(*pos, log("spruce", "x" if axis == "z" else "z", False) if abs(dy) < abs(dx)
                      else log("spruce", "y", False))
            elif d < 1.2:
                p.set(*pos, BRONZE_CHISELED)
            elif (dx == 0 or dy == 0) and d < r:
                p.set(*pos, log("spruce", "y" if dx == 0 else ("x" if axis == "z" else "z")))
