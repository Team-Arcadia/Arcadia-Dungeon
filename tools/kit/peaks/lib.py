"""Boîte à outils du kit « peaks » : palette, prédicats de blocs, pièce, coque, architecture, marqueurs.

Convention de construction (voir _temp/peaks/KIT-NOTES.md) :
- une pièce commence pleine de roche (`Piece.solid`), puis on creuse (`carve`, `room`, `cave`) ; tout bloc posé par
  `solid`/`skin` est du « remplissage » que `finish` élague s'il ne touche aucun bloc non plein (seule la peau reste) ;
- les sorties se déclarent dans l'ordre du contrat avec `Piece.exit` (ouverture 6 x 5 au bord, sol plein, cadre trapu) ;
- coordonnées locales : x vers l'est, z vers le sud, y vers le haut ; niveau L d'une pièce : sol à y = 16 L + 4 ;
- tout hasard passe par `p.rng` ou `p.noise` (seedés par l'identifiant de la pièce) : la sortie est déterministe ;
- `finish(p)` à la fin de chaque pièce : lumière complétée (>= 8 partout où l'on marche), murets reliés, élagage.
"""
import random
import zlib

from .blocks import *  # noqa: F401,F403


# ---------------------------------------------------------------- bruit seedé
def _mix(*values):
    h = 0x811C9DC5
    for v in values:
        h ^= v & 0xFFFFFFFF
        h = (h * 0x01000193) & 0xFFFFFFFF
        h ^= h >> 15
        h = (h * 0x2C1B3C6D) & 0xFFFFFFFF
        h ^= h >> 12
    return h / 0x100000000


def _smooth(t):
    return t * t * (3 - 2 * t)


def value_noise(seed, x, y, z, scale):
    """Bruit de valeur 3D lissé dans [0, 1), période `scale` blocs ; déterministe."""
    fx, fy, fz = x / scale, y / scale, z / scale
    ix, iy, iz = int(fx // 1), int(fy // 1), int(fz // 1)
    tx, ty, tz = _smooth(fx - ix), _smooth(fy - iy), _smooth(fz - iz)
    total = 0.0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (tx if dx else 1 - tx) * (ty if dy else 1 - ty) * (tz if dz else 1 - tz)
                total += w * _mix(seed, ix + dx, iy + dy, iz + dz)
    return total


# ---------------------------------------------------------------- pièce
class Piece:
    """Une pièce du kit : blocs, sorties dans l'ordre, points, marqueurs typés, champs d'acte du manifeste."""

    def __init__(self, pid, kind, role="combat", *, act, slot, style, group=None, directed=False,
                 weight=10, max_count=0, size=(1, 1, 1)):
        self.id, self.kind, self.role = pid, kind, role
        self.act, self.slot, self.style, self.group, self.directed = act, slot, style, group, directed
        self.weight, self.max_count, self.size = weight, max_count, tuple(size)
        self.w, self.h, self.d = (n * CELL for n in size)
        self.blocks, self.exits, self.points, self.markers = {}, [], {}, []
        self.filler = set()
        self.protected = set()
        self.seed = zlib.crc32(f"{KIT}/{pid}".encode())
        self.rng = random.Random(f"{KIT}/{pid}")
        self.open_sky = False

    # -- blocs
    def inside(self, x, y, z):
        return 0 <= x < self.w and 0 <= y < self.h and 0 <= z < self.d

    def set(self, x, y, z, state):
        """Pose un bloc (hors remplissage : il ne sera jamais élagué)."""
        assert self.inside(x, y, z), (self.id, x, y, z)
        self.blocks[(x, y, z)] = state
        self.filler.discard((x, y, z))

    def get(self, x, y, z):
        return self.blocks.get((x, y, z))

    def fill(self, x0, y0, z0, x1, y1, z1, state):
        """Boîte pleine ; `state` peut être une fonction (x, y, z) -> état."""
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.set(x, y, z, state(x, y, z) if callable(state) else state)

    def pick(self, *weighted):
        """Choix pondéré seedé : pick((0.9, a), (0.1, b))."""
        roll = self.rng.random()
        for chance, state in weighted:
            roll -= chance
            if roll < 0:
                return state
        return weighted[-1][1]

    def noise(self, x, y, z, scale=6.0, salt=0):
        """Bruit lissé de la pièce dans [0, 1)."""
        return value_noise(self.seed + salt, x, y, z, scale)

    def is_air(self, x, y, z):
        return self.inside(x, y, z) and no_collision(self.get(x, y, z)) and not is_fluid(self.get(x, y, z))

    # -- volume
    def solid(self, fn=None):
        """Remplit toute la pièce de roche (remplissage élagable) ; `fn(p, x, y, z)` choisit la roche."""
        fn = fn or rock
        for x in range(self.w):
            for y in range(self.h):
                for z in range(self.d):
                    self.blocks[(x, y, z)] = fn(self, x, y, z)
                    self.filler.add((x, y, z))

    def carve(self, cells, y0, y1, state=AIR):
        """Creuse (air) les colonnes `cells` de y0 à y1 compris."""
        for x, z in cells:
            for y in range(y0, y1 + 1):
                self.set(x, y, z, state)

    def floor(self, cells, y, fn=None):
        """Sol à y sous les colonnes `cells` ; `fn(p, x, z)` (défaut : sol usé)."""
        fn = fn or worn_floor
        for x, z in sorted(cells):
            self.set(x, y, z, fn(self, x, z))

    def skin(self, fn, box=None):
        """Rhabille le remplissage qui touche l'air (murs, plafond, sol brut) : `fn(p, x, y, z, normal)`."""
        x0, y0, z0, x1, y1, z1 = box or (0, 0, 0, self.w - 1, self.h - 1, self.d - 1)
        for pos in sorted(self.filler):
            x, y, z = pos
            if not (x0 <= x <= x1 and y0 <= y <= y1 and z0 <= z <= z1):
                continue
            for dx, dy, dz in N6:
                n = (x + dx, y + dy, z + dz)
                if n in self.blocks and no_collision(self.blocks[n]):
                    self.blocks[pos] = fn(self, x, y, z, (dx, dy, dz))
                    break

    # -- sorties
    def door_columns(self, side, cell):
        cx, _, cz = cell
        if side == "north":
            return [(cx * CELL + u, 0) for u in DOOR]
        if side == "south":
            return [(cx * CELL + u, self.d - 1) for u in DOOR]
        if side == "west":
            return [(0, cz * CELL + u) for u in DOOR]
        return [(self.w - 1, cz * CELL + u) for u in DOOR]

    def exit(self, side, cell, depth=2, frame=True, floor_state=None):
        """Déclare une sortie (dans l'ordre du contrat), creuse l'ouverture 6 x 5 sur `depth` blocs, pose le cadre."""
        self.exits.append({"side": side, "cell": list(cell)})
        fy = cell[1] * CELL + FLOOR
        dx, dz = TOWARD[OPPOSITE[side]]  # vers l'intérieur
        for x, z in self.door_columns(side, cell):
            for k in range(depth):
                cx, cz = x + dx * k, z + dz * k
                self.set(cx, fy, cz, floor_state or (TUFF_BRICKS if k == 0 else worn_floor(self, cx, cz)))
                for y in range(fy + 1, fy + DOOR_HEIGHT + 1):
                    self.set(cx, y, cz, AIR)
        if frame:
            door_frame(self, side, cell, depth)

    def doorway(self, index):
        """Case (pieds) au milieu de la sortie `index`."""
        e = self.exits[index]
        x, z = self.door_columns(e["side"], e["cell"])[2]
        return x, e["cell"][1] * CELL + FLOOR + 1, z

    def near_door(self, x, z, reach=2):
        for e in self.exits:
            for dx, dz in self.door_columns(e["side"], e["cell"]):
                if abs(x - dx) <= reach and abs(z - dz) <= reach:
                    return True
        return False

    # -- marqueurs
    def point(self, name, x, y, z):
        """Point du manifeste (`player_spawns`...)."""
        self.points.setdefault(name, []).append([x, y, z])

    def marker(self, mid, mtype, pos=None, box=None, facing=None, params=None, links=None):
        """Marqueur typé brut (docs/KITS.md)."""
        entry = {"id": mid, "type": mtype}
        if box is not None:
            lo = [min(a, b) for a, b in zip(box[0], box[1])]
            hi = [max(a, b) for a, b in zip(box[0], box[1])]
            entry["box"] = {"min": lo, "max": hi}
        else:
            entry["pos"] = list(pos)
        if facing:
            entry["facing"] = facing
        if params:
            entry["params"] = params
        if links:
            entry["links"] = list(links)
        self.markers.append(entry)
        return entry


# ---------------------------------------------------------------- matières
def rock(p, x, y, z):
    """Roche des Cimes : strates de deepslate et de tuf, veines de basalte, quelques pavés."""
    band = (y + int(p.noise(x, 0, z, 9, 7) * 6)) % 11
    n = p.noise(x, y, z, 4, 3)
    if band in (0, 1):
        return TUFF if n > 0.25 else BASALT_SMOOTH
    if n > 0.82:
        return BASALT
    if n < 0.12:
        return COBBLED
    return DEEPSLATE


def mine_rock(p, x, y, z):
    """Roche des Galeries : strates inclinées d'ardoise, de basalte lisse et de tuf (pendage vers l'est), filets de
    basalte en colonnes ; plus contrastée que la roche courante, pour que la mine ait sa matière à elle."""
    band = (y + (x + z) // 3 + int(p.noise(x, 0, z, 9, 7) * 4)) % 10
    n = p.noise(x, y, z, 4, 3)
    if band in (0, 1):
        return TUFF if n > 0.22 else BASALT_SMOOTH
    if band in (5, 6):
        return BASALT_SMOOTH if n > 0.3 else BASALT
    if n > 0.84:
        return BASALT
    if n < 0.1:
        return COBBLED
    return DEEPSLATE


def mine_floor(p, x, z):
    """Sol de galerie : roche damée (tuf et basalte lisse), pavé de deepslate par plaques, jamais de dallage."""
    n = p.noise(x, 0, z, 5, 11)
    r = _mix(p.seed, x, z, 98)
    if n > 0.6:
        return COBBLED if r < 0.75 else DEEP_TILES_CRACKED
    if n < 0.32:
        return TUFF if r < 0.8 else COBBLED
    return BASALT_SMOOTH if r < 0.7 else TUFF


def skin_mine(p, x, y, z, normal):
    """Peau de galerie : sol damé, parois et voûte en roche des Galeries."""
    if normal == (0, 1, 0):
        return mine_floor(p, x, z)
    return mine_rock(p, x, y, z)


def masonry(p, x, y, z, normal=None):
    """Maçonnerie taillée : briques de tuf, plinthe de tuf poli, bandeau ciselé tous les 6 blocs."""
    level = (y - FLOOR) % CELL
    if level in (0, 1):
        return TUFF_POL
    if level % 6 == 0:
        return TUFF_BRICKS_CHISELED
    return p.pick((0.06, TUFF), (0.05, TUFF_POL), (1, TUFF_BRICKS))


def skin_masonry(p, x, y, z, normal):
    """Peau maçonnée pour `Piece.skin` : sol et plafond en roche taillée, murs en maçonnerie."""
    if normal == (0, 1, 0):
        return worn_floor(p, x, z)
    if normal == (0, -1, 0):
        return DEEP_TILES if (x + z) % 2 else TUFF_POL
    return masonry(p, x, y, z)


def skin_rock(p, x, y, z, normal):
    """Peau de caverne : roche brute, pavé de deepslate en bas des parois."""
    if normal == (0, 1, 0):
        return worn_floor(p, x, z)
    return rock(p, x, y, z)


def worn_floor(p, x, z):
    """Sol usé : dalles de tuf et pavé de deepslate mêlés par taches seedées."""
    n = p.noise(x, 0, z, 5, 11)
    r = _mix(p.seed, x, z, 99)
    if n > 0.62:
        return COBBLED if r < 0.7 else DEEP_TILES_CRACKED
    if n < 0.3:
        return TUFF_POL if r < 0.8 else TUFF
    return TUFF_BRICKS if r < 0.85 else DEEP_TILES


def rect(x0, x1, z0, z1):
    """Colonnes (x, z) d'un rectangle, bornes comprises."""
    return {(x, z) for x in range(min(x0, x1), max(x0, x1) + 1) for z in range(min(z0, z1), max(z0, z1) + 1)}


def disc(cx, cz, r):
    """Colonnes d'un disque de rayon r centré en (cx, cz) (centres flottants acceptés)."""
    return {(x, z) for x in range(int(cx - r) - 1, int(cx + r) + 2) for z in range(int(cz - r) - 1, int(cz + r) + 2)
            if (x - cx) ** 2 + (z - cz) ** 2 <= r * r}


# ---------------------------------------------------------------- coque et architecture
def room(p, cells, y_floor, height, skin=skin_masonry, floor=None):
    """Salle : sol à y_floor, air sur `height` blocs, peau (murs, plafond) appliquée au remplissage autour."""
    p.carve(cells, y_floor + 1, y_floor + height)
    p.floor(cells, y_floor, floor)
    xs, zs = [c[0] for c in cells], [c[1] for c in cells]
    p.skin(skin, (min(xs) - 1, y_floor, min(zs) - 1, max(xs) + 1, y_floor + height + 1, max(zs) + 1))


def cave(p, cells, y_floor, height, rough=3, ceiling=4, skin=None, floor=None):
    """Caverne : sol plat praticable, parois et voûte irrégulières (bruit seedé), peau de roche brute (`skin`,
    `floor` : matières d'un autre acte, par exemple `skin_mine` et `mine_floor`)."""
    cells = set(cells)
    p.carve(cells, y_floor + 1, y_floor + height)
    p.floor(cells, y_floor, floor)
    dist, frontier = {c: 0 for c in cells}, list(cells)
    for d in range(1, rough + 1):
        nxt = []
        for x, z in frontier:
            for dx in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    c = (x + dx, z + dz)
                    if c not in dist:
                        dist[c] = d
                        nxt.append(c)
        frontier = nxt
    for (x, z), d in sorted(dist.items()):
        if d == 0 or not (1 <= x < p.w - 1 and 1 <= z < p.d - 1) or p.near_door(x, z, 1):
            continue
        n = p.noise(x, 0, z, 5, 21)
        if n * (rough + 1) > d:
            bottom = y_floor + 1 + d + int(p.noise(x, 1, z, 3, 23) * 2)
            top = y_floor + height - d + int(n * 3)
            for y in range(bottom, top + 1):
                if (x, y, z) in p.filler:
                    p.set(x, y, z, AIR)
    for x, z in cells:
        extra = int(p.noise(x, 2, z, 6, 25) * ceiling)
        for y in range(y_floor + height + 1, min(p.h - 2, y_floor + height + extra) + 1):
            if (x, y, z) in p.filler:
                p.set(x, y, z, AIR)
    xs, zs = [c[0] for c in dist], [c[1] for c in dist]
    p.skin(skin or skin_rock, (min(xs) - 1, y_floor, min(zs) - 1,
                               max(xs) + 1, min(p.h - 1, y_floor + height + ceiling + 1), max(zs) + 1))


def door_frame(p, side, cell, depth):
    """Cadre trapu sur la face intérieure : piédroits de 2 blocs, linteau massif à clé ciselée, corbeaux."""
    fy = cell[1] * CELL + FLOOR
    cols = p.door_columns(side, cell)
    inward = TOWARD[OPPOSITE[side]]
    k = depth - 1
    (x0, z0), (x1, z1) = cols[0], cols[-1]
    ux, uz = (1, 0) if side in ("north", "south") else (0, 1)
    face = [(x0 + inward[0] * k, z0 + inward[1] * k), (x1 + inward[0] * k, z1 + inward[1] * k)]
    for (fx, fz), sign in ((face[0], -1), (face[1], 1)):
        for w in (1, 2):
            px, pz = fx + ux * sign * w, fz + uz * sign * w
            for y in range(fy, fy + DOOR_HEIGHT + 1):
                if p.inside(px, y, pz):
                    p.set(px, y, pz, BASALT_POL if w == 1 else TUFF_BRICKS)
            if p.inside(px, fy + 3, pz) and w == 1:
                p.set(px, fy + 3, pz, TUFF_BRICKS_CHISELED)
    for i in range(-2, 8):
        lx, lz = face[0][0] + ux * i, face[0][1] + uz * i
        for y in (fy + DOOR_HEIGHT + 1, fy + DOOR_HEIGHT + 2):
            if p.inside(lx, y, lz):
                key = i in (2, 3) and y == fy + DOOR_HEIGHT + 1
                p.set(lx, y, lz, BRONZE_CHISELED if key else (TUFF_BRICKS_CHISELED if y == fy + 7 else TUFF_POL))
    # Corbeaux : marches renversées aux coins hauts de l'ouverture, côté salle (arc trapu).
    for (fx, fz), facing in ((face[0], side_toward(ux, uz, 1)), (face[1], side_toward(ux, uz, -1))):
        cx, cz = fx + inward[0], fz + inward[1]
        if p.inside(cx, fy + DOOR_HEIGHT, cz) and p.get(cx, fy + DOOR_HEIGHT, cz) == AIR:
            p.set(cx, fy + DOOR_HEIGHT, cz, stairs("tuff_brick", facing, "top"))


def side_toward(ux, uz, sign):
    """Nom du côté horizontal dans la direction (ux, uz) * sign."""
    return FACING_OF[(ux * sign, uz * sign)]


def pillar(p, x0, z0, size, y0, y1, band=5):
    """Pilier carré gravé : fût de briques de tuf, bagues ciselées tous les `band`, base et chapiteau évasés."""
    for y in range(y0, y1 + 1):
        ring = (y - y0) % band == band - 1
        state = TUFF_BRICKS_CHISELED if ring else (TUFF_POL if y in (y0, y1) else TUFF_BRICKS)
        p.fill(x0, y, z0, x0 + size - 1, y, z0 + size - 1, state)
    for x in range(x0, x0 + size):
        for z, facing in ((z0 - 1, "south"), (z0 + size, "north")):
            flare(p, x, y0, z, facing, y1)
    for z in range(z0, z0 + size):
        for x, facing in ((x0 - 1, "east"), (x0 + size, "west")):
            flare(p, x, y0, z, facing, y1)


def flare(p, x, y0, z, facing, y1):
    if p.inside(x, y0, z) and p.get(x, y0, z) == AIR:
        p.set(x, y0, z, stairs("polished_tuff", facing))
    if p.inside(x, y1, z) and p.get(x, y1, z) == AIR:
        p.set(x, y1, z, stairs("tuff_brick", facing, "top"))


def rib(p, axis, at, lo, hi, y_floor, y_top):
    """Arc trapu en travers d'un passage : piédroits saillants et poutre sous la voûte, corbeaux renversés.

    `axis` 'x' : le passage court selon x, l'arc est dans le plan x = at, de z = lo à z = hi (murs compris)."""
    def put(u, y, state):
        x, z = (at, u) if axis == "x" else (u, at)
        if p.inside(x, y, z):
            p.set(x, y, z, state)
    for y in range(y_floor + 1, y_top + 1):
        put(lo, y, TUFF_BRICKS_CHISELED if (y - y_floor) % 4 == 0 else BASALT_POL)
        put(hi, y, TUFF_BRICKS_CHISELED if (y - y_floor) % 4 == 0 else BASALT_POL)
    for u in range(lo, hi + 1):
        put(u, y_top, TUFF_BRICKS if u not in (lo, hi) else BASALT_POL)
    a, b = ("south", "north") if axis == "x" else ("east", "west")
    put(lo + 1, y_top - 1, stairs("tuff_brick", a, "top"))
    put(hi - 1, y_top - 1, stairs("tuff_brick", b, "top"))


# ---------------------------------------------------------------- réexports (une seule importation pour les pièces)
from .decor import *  # noqa: E402,F401,F403
from .markers import *  # noqa: E402,F401,F403
