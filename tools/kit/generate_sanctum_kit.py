"""Génère le kit « sanctum » (blocs vanilla 1.21.1) : structures .nbt et manifeste JSON (schéma 2).

    pip install nbtlib
    python tools/kit/generate_sanctum_kit.py

Un sanctuaire arcano-mécanique : pierre sombre polie, cuivre ciré et oxydé, verre teinté rétroéclairé,
lanternes, cristaux d'améthyste, chaînes, eau et lave en accents.

Chaque pièce est contrôlée avant écriture (le script s'arrête à la première faute) :
- portes au contrat (sol y = 4 de la cellule, ouverture blocs 5 à 10, 5 de haut, cadre plein autour) ;
- traversée à pied de porte à porte (hauteur 2, marche d'un bloc), portes cachées fermées puis ouvertes ;
- étanchéité : l'air accessible ne sort de la pièce que par ses portes ;
- lumière : chaque case où l'on se tient a un niveau de lumière de bloc d'au moins 8 (calcul de propagation) ;
- supports : lanternes, bougies, cristaux et leviers tiennent sur un bloc ;
- marqueurs : règles de docs/KITS.md (identifiants, liens, paramètres, positions accessibles) ;
- déterminisme : le kit est construit deux fois et les octets comparés.
"""
import gzip
import io
import json
import random
import sys
from collections import deque
from pathlib import Path

from nbtlib import Compound, File, Int, List

sys.path.insert(0, str(Path(__file__).resolve().parent))
from generate_test_kit import block_state  # noqa: E402  (même format de palette)

ROOT = Path(__file__).resolve().parents[2]
RESOURCES = ROOT / "neoforge" / "src" / "main" / "resources" / "data" / "arcadia_dungeon"

NS = "arcadia_dungeon"
KIT = "sanctum"
KIT_VERSION = 3
DATA_VERSION = 3955  # Minecraft 1.21.1
CELL, FLOOR = 16, 4
DOOR = range(5, 11)
DOOR_HEIGHT = 5
MIN_LIGHT = 8
SIDES = ("north", "east", "south", "west")
N4 = ((1, 0), (-1, 0), (0, 1), (0, -1))
TOWARD = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
OPPOSITE = {"north": "south", "south": "north", "east": "west", "west": "east"}


# ---------------------------------------------------------------- blocs
def mc(name, **props):
    if not props:
        return f"minecraft:{name}"
    return f"minecraft:{name}[" + ",".join(f"{k}={v}" for k, v in sorted(props.items())) + "]"


def stairs(material, facing, half="bottom"):
    return mc(f"{material}_stairs", facing=facing, half=half, shape="straight", waterlogged="false")


def slab(material, kind="bottom"):
    return mc(f"{material}_slab", type=kind, waterlogged="false")


AIR = mc("air")
DEEP_BRICKS = mc("deepslate_bricks")
DEEP_CRACKED = mc("cracked_deepslate_bricks")
DEEP_TILES = mc("deepslate_tiles")
DEEP_TILES_CRACKED = mc("cracked_deepslate_tiles")
DEEP_POLISHED = mc("polished_deepslate")
DEEP_CHISELED = mc("chiseled_deepslate")
DEEP_COBBLED = mc("cobbled_deepslate")
BLACK = mc("polished_blackstone")
BLACK_BRICKS = mc("polished_blackstone_bricks")
BLACK_CHISELED = mc("chiseled_polished_blackstone")
BASALT = mc("polished_basalt", axis="y")
COPPER = mc("waxed_cut_copper")
COPPER_EXPOSED = mc("waxed_exposed_cut_copper")
COPPER_WEATHERED = mc("waxed_weathered_cut_copper")
COPPER_OXIDIZED = mc("waxed_oxidized_cut_copper")
COPPER_BLOCK = mc("waxed_copper_block")
COPPER_CHISELED = mc("waxed_chiseled_copper")
COPPER_CHISELED_OX = mc("waxed_oxidized_chiseled_copper")
GRATE = mc("waxed_copper_grate")
GRATE_OX = mc("waxed_oxidized_copper_grate")
BULB = mc("waxed_copper_bulb", lit="true", powered="false")
BULB_SOFT = mc("waxed_exposed_copper_bulb", lit="true", powered="false")
LANTERN = mc("lantern", hanging="true", waterlogged="false")
LANTERN_STAND = mc("lantern", hanging="false", waterlogged="false")
SOUL_LANTERN = mc("soul_lantern", hanging="true", waterlogged="false")
SOUL_LANTERN_STAND = mc("soul_lantern", hanging="false", waterlogged="false")
CHAIN = mc("chain", axis="y", waterlogged="false")
SEA_LANTERN = mc("sea_lantern")
OCHRE = mc("ochre_froglight", axis="y")
PEARL = mc("pearlescent_froglight", axis="y")
AMETHYST = mc("amethyst_block")
CALCITE = mc("calcite")
GLASS_BLUE = mc("light_blue_stained_glass")
GLASS_CYAN = mc("cyan_stained_glass")
GLASS_PURPLE = mc("purple_stained_glass")
WATER = mc("water", level="0")
WATER_FALLING = mc("water", level="8")
LAVA = mc("lava", level="0")
GOLD = mc("gold_block")
GILDED = mc("gilded_blackstone")
BOOKSHELF = mc("bookshelf")
COBWEB = mc("cobweb")
MOSS = mc("moss_block")
MOSS_CARPET = mc("moss_carpet")
BLACK_WALL = mc("polished_blackstone_wall")
DEEP_WALL = mc("deepslate_brick_wall")
BARS = mc("iron_bars")
HEAVY_CORE = mc("heavy_core", waterlogged="false")


def candle(n=3, color=""):
    return mc(f"{color}candle", candles=str(n), lit="true", waterlogged="false")


def cluster(facing="up"):
    return mc("amethyst_cluster", facing=facing, waterlogged="false")


def lever(facing):
    return mc("lever", face="wall", facing=facing, powered="false")


def rod(facing):
    return mc("lightning_rod", facing=facing, powered="false", waterlogged="false")


# ---------------------------------------------------------------- propriétés des blocs (contrôles)
def base(state):
    return None if state is None else state.split("[", 1)[0][len("minecraft:"):]


def props(state):
    if state is None or "[" not in state:
        return {}
    return dict(item.split("=") for item in state[:-1].split("[", 1)[1].split(","))


NO_COLLISION = {"air", "cave_air", "water", "lava", "lever", "cobweb", "light", "glow_lichen", "vine",
                "redstone_wire", "rail"}


def no_collision(state):
    """Vide pour le passage (un tapis ou une plaque aussi, comme dans les GameTests)."""
    if state is None:
        return True
    name = base(state)
    return (name in NO_COLLISION or name.endswith("_carpet") or name.endswith("pressure_plate")
            or name.endswith("torch") or name.endswith("_button"))


def is_fluid(state):
    return base(state) in ("water", "lava")


THIN = ("_wall", "_fence", "_pane", "iron_bars", "chain", "candle", "_bud", "amethyst_cluster", "end_rod",
        "lightning_rod", "trapdoor", "_door", "flower_pot", "potted_", "heavy_core", "campfire", "lectern",
        "grindstone", "decorated_pot", "bell")


def is_lantern(name):
    return name in ("lantern", "soul_lantern")


def is_floor(state):
    """Bloc sur lequel on se tient sans risque (ni muret, ni décor fin, ni fluide)."""
    if state is None or no_collision(state):
        return False
    name = base(state)
    return not is_lantern(name) and not any(t in name for t in THIN)


def is_wall_like(name):
    return name is not None and name.endswith("_wall") and not name.endswith("wall_torch")


TRANSPARENT = ("glass", "_pane", "iron_bars", "chain", "lantern", "torch", "candle", "_bud", "cluster", "lever",
               "_button", "pressure_plate", "_carpet", "_fence", "end_rod", "lightning_rod", "chest", "trapdoor",
               "_door", "heavy_core", "campfire", "cobweb", "copper_grate", "lectern", "grindstone", "potted_",
               "flower_pot", "azalea", "vine", "glow_lichen")


def opaque(state):
    """Arrête la lumière. Prudent : marches et dalles comptent comme pleines."""
    if state is None or no_collision(state):
        return False
    name = base(state)
    if name == "tinted_glass" or name == "sea_lantern":
        return True
    if is_wall_like(name):
        return False
    return not any(t in name for t in TRANSPARENT)


def emission(state):
    if state is None:
        return 0
    name, p = base(state), props(state)
    if name in ("lantern", "sea_lantern", "glowstone", "shroomlight", "lava", "jack_o_lantern", "beacon") \
            or name.endswith("froglight"):
        return 15
    if name.endswith("copper_bulb"):
        if p.get("lit") != "true":
            return 0
        for stage, level in (("oxidized", 4), ("weathered", 8), ("exposed", 12)):
            if stage in name:
                return level
        return 15
    if name in ("soul_lantern", "crying_obsidian"):
        return 10
    if name == "campfire":
        return 15 if p.get("lit") == "true" else 0
    if name == "soul_campfire":
        return 10 if p.get("lit") == "true" else 0
    if name == "blast_furnace":
        return 13 if p.get("lit") == "true" else 0
    if name == "end_rod":
        return 14
    if name.endswith("candle"):
        return 3 * int(p.get("candles", "1")) if p.get("lit") == "true" else 0
    if name == "amethyst_cluster":
        return 5
    if name == "magma_block":
        return 3
    return 0


# ---------------------------------------------------------------- pièce
class Piece:
    def __init__(self, pid, kind, role="combat", weight=10, max_count=0, size=(1, 1, 1)):
        self.id, self.kind, self.role = pid, kind, role
        self.weight, self.max_count, self.size = weight, max_count, size
        self.w, self.h, self.d = (n * CELL for n in size)
        self.blocks, self.exits, self.points, self.markers = {}, [], {}, []
        self.door_cols = {}  # (x, z) -> niveau du sol de la porte
        self.rng = random.Random(f"{KIT}/{pid}")
        self.top = FLOOR + 1

    # -- blocs
    def inside(self, x, y, z):
        return 0 <= x < self.w and 0 <= y < self.h and 0 <= z < self.d

    def set(self, x, y, z, state):
        assert self.inside(x, y, z), (self.id, x, y, z)
        self.blocks[(x, y, z)] = state

    def get(self, x, y, z):
        return self.blocks.get((x, y, z))

    def fill(self, x0, y0, z0, x1, y1, z1, state):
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

    # -- murs, sols, plafonds
    def masonry(self, x, y, z):
        """Mur du sanctuaire : plinthe polie, briques sombres, bandeau de cuivre patiné au-dessus des portes."""
        level = (y - FLOOR) % CELL
        if y >= self.top - 1:
            return DEEP_POLISHED
        if y <= FLOOR and y < self.top - 1 and level != 1:
            if y == FLOOR or y < FLOOR:
                return DEEP_TILES
        if level == 1:
            return DEEP_POLISHED
        if level == DOOR_HEIGHT + 1:
            return COPPER_OXIDIZED
        return self.pick((0.05, DEEP_CRACKED), (0.04, DEEP_TILES), (1, DEEP_BRICKS))

    def tiles(self, x, z):
        return self.pick((0.04, DEEP_TILES_CRACKED), (1, DEEP_TILES))

    def door_columns(self, side, cell):
        cx, _, cz = cell
        if side == "north":
            return [(cx * CELL + u, 0) for u in DOOR]
        if side == "south":
            return [(cx * CELL + u, self.d - 1) for u in DOOR]
        if side == "west":
            return [(0, cz * CELL + u) for u in DOOR]
        return [(self.w - 1, cz * CELL + u) for u in DOOR]

    def shell(self, area, doors, height=8, floor=None, base=FLOOR, ceiling=None, cornice=True):
        """Sol à `base`, murs, plafond à FLOOR + height + 1 autour des colonnes `area`, portes `doors`."""
        self.area = set(area)
        self.top = top = FLOOR + height + 1
        assert top < self.h, (self.id, "plafond hors de la pièce")
        floor = floor or self.tiles
        ceiling = ceiling or (lambda x, z: DEEP_TILES)
        for side, cell in doors:
            self.exits.append({"side": side, "cell": list(cell)})
            for xz in self.door_columns(side, cell):
                self.door_cols[xz] = cell[1] * CELL + FLOOR
        footprint = self.area | set(self.door_cols)
        ring = {(x + dx, z + dz) for x, z in footprint for dx in (-1, 0, 1) for dz in (-1, 0, 1)}
        self.walls = {(x, z) for x, z in ring if 0 <= x < self.w and 0 <= z < self.d} - self.area
        for x, z in sorted(self.walls):
            for y in range(base, top + 1):
                self.set(x, y, z, self.masonry(x, y, z))
        for x, z in sorted(self.area):
            self.set(x, base, z, floor(x, z))
            for y in range(base + 1, top):
                self.set(x, y, z, AIR)
            self.set(x, top, z, ceiling(x, z))
        for (x, z), floor_y in sorted(self.door_cols.items()):
            self.set(x, floor_y, z, BLACK_BRICKS)
            for y in range(floor_y + 1, floor_y + DOOR_HEIGHT + 1):
                self.set(x, y, z, AIR)
        if cornice:
            self.cornice()
        self.door_frames()

    def wall_faces(self):
        """Colonnes de mur droites : (x, z, direction vers l'intérieur, coordonnée le long du mur)."""
        faces = []
        for x, z in sorted(self.walls):
            inner = [(dx, dz) for dx, dz in N4 if (x + dx, z + dz) in self.area]
            if len(inner) == 1:
                dx, dz = inner[0]
                faces.append((x, z, (dx, dz), z if dx else x))
        return faces

    def near_door(self, x, z, reach=1):
        return any(abs(x - dx) <= reach and abs(z - dz) <= reach for dx, dz in self.door_cols)

    def cornice(self):
        """Corniche en marches renversées le long des murs, sous le plafond."""
        y = self.top - 1
        for x, z, (dx, dz), _ in self.wall_faces():
            ix, iz = x + dx, z + dz
            if self.get(ix, y, iz) == AIR and not self.near_door(ix, iz, 0):
                facing = {(1, 0): "west", (-1, 0): "east", (0, 1): "north", (0, -1): "south"}[(dx, dz)]
                self.set(ix, y, iz, stairs("polished_deepslate", facing, "top"))

    def door_frames(self):
        """Montants en blackstone, linteau de cuivre ciré, clé de voûte ciselée."""
        for exit_ in self.exits:
            cols = self.door_columns(exit_["side"], exit_["cell"])
            floor_y = exit_["cell"][1] * CELL + FLOOR
            (x0, z0), (x1, z1) = cols[0], cols[-1]
            ux, uz = (1, 0) if exit_["side"] in ("north", "south") else (0, 1)
            for (fx, fz) in ((x0 - ux, z0 - uz), (x1 + ux, z1 + uz)):
                for y in range(floor_y + 1, floor_y + DOOR_HEIGHT + 1):
                    self.set(fx, y, fz, BULB if y == floor_y + 3 else BLACK_BRICKS)
                self.set(fx, floor_y + DOOR_HEIGHT + 1, fz, BLACK_CHISELED)
            for i in range(-1, len(cols) + 1):
                lx, lz = x0 + ux * i, z0 + uz * i
                key = i in (2, 3)
                self.set(lx, floor_y + DOOR_HEIGHT + 1, lz, COPPER_CHISELED if key else COPPER)

    def pilasters(self, spacing=4, offset=0, sconce=FLOOR + 3, lamp=BULB, y0=FLOOR + 1, y1=None):
        """Pilastres de blackstone dans les murs droits, avec une applique de cuivre allumée."""
        y1 = y1 if y1 is not None else self.top - 2
        for x, z, _, u in self.wall_faces():
            if u % spacing != offset or self.near_door(x, z):
                continue
            for y in range(y0, y1 + 1):
                state = BLACK
                if (y - FLOOR) % CELL == DOOR_HEIGHT + 1:
                    state = COPPER_CHISELED
                elif y == sconce:
                    state = lamp
                self.set(x, y, z, state)

    def studs(self, cells, state=BULB, y=FLOOR):
        for x, z in cells:
            self.set(x, y, z, state)

    def hang(self, x, z, length=2, lamp=LANTERN, top=None):
        """Chaîne depuis le plafond puis lanterne ; rend la hauteur de la lanterne."""
        top = top if top is not None else self.top
        for y in range(top - 1, top - 1 - length, -1):
            self.set(x, y, z, CHAIN)
        self.set(x, top - 1 - length, z, lamp)
        return top - 1 - length

    def chandelier(self, x, z, drop=3, top=None, lamp=LANTERN):
        """Lustre : moyeu de cuivre ciselé, bras de fer forgé (murets), quatre lanternes et des bougies."""
        top = top if top is not None else self.top
        for y in range(top - 1, top - drop, -1):
            self.set(x, y, z, CHAIN)
        y = top - drop
        self.set(x, y, z, COPPER_CHISELED)
        for dx, dz in N4:
            self.set(x + dx, y, z + dz, BLACK_WALL)
            self.set(x + dx, y - 1, z + dz, lamp)
            self.set(x + dx, y + 1, z + dz, candle(2))
        self.set(x, y - 1, z, CHAIN)
        self.set(x, y - 2, z, lamp)

    def column(self, x0, z0, x1, z1, y0, y1, ring=None):
        """Pilier de blackstone ; `ring` : hauteurs où une bague (de cuivre ou d'appliques) l'entoure."""
        ring = ring or {}
        for y in range(y0, y1 + 1):
            state = ring.get(y, BLACK_BRICKS if y in (y0, y1) else BLACK)
            self.fill(x0, y, z0, x1, y, z1, state)

    def window(self, side, u0, u1, y0, y1, depth=2, light=SEA_LANTERN, glass=None):
        """Vitrail rétroéclairé dans un mur épais : verre côté salle, lumière derrière, mur au fond."""
        glass = glass or (lambda u, y: GLASS_BLUE)
        for u in range(u0 - 1, u1 + 2):
            for y in range(y0 - 1, y1 + 2):
                edge = u in (u0 - 1, u1 + 1) or y in (y0 - 1, y1 + 1)
                for k in range(depth + 1):
                    x, z = self.wall_point(side, u, k)
                    if edge:
                        self.set(x, y, z, COPPER if k == depth else BLACK)
                    elif k == depth:
                        self.set(x, y, z, glass(u, y))
                    elif k == depth - 1:
                        self.set(x, y, z, light)
                    else:
                        self.set(x, y, z, DEEP_BRICKS)

    def wall_point(self, side, u, k):
        """Point d'un mur de bord : `u` le long du mur, `k` la profondeur depuis le bord (0 = dehors)."""
        if side == "north":
            return u, k
        if side == "south":
            return u, self.d - 1 - k
        if side == "west":
            return k, u
        return self.w - 1 - k, u

    # -- marqueurs
    def mark(self, name, x, y, z):
        self.points.setdefault(name, []).append([x, y, z])

    def marker(self, mid, mtype, pos=None, box=None, facing=None, params=None, links=None):
        entry = {"id": mid, "type": mtype}
        if box is not None:
            entry["box"] = {"min": list(box[0]), "max": list(box[1])}
        else:
            entry["pos"] = list(pos)
        if facing:
            entry["facing"] = facing
        if params:
            entry["params"] = params
        if links:
            entry["links"] = list(links)
        self.markers.append(entry)

    def trap_slot(self, mid, pool, pos=None, box=None, facing=None, trigger="plate", chance=1.0, **extra):
        """Emplacement de piège tiré selon la seed : famille, déclencheur, chance de base (docs/PIEGES.md)."""
        params = {"pool": pool, "trigger": trigger}
        if chance < 1:
            params["chance"] = chance
        params.update(extra)
        self.marker(mid, "trap", pos=pos, box=box, facing=facing, params=params)

    def spawn(self, mid, x, z, y=FLOOR + 1, weight=1, group=None):
        params = {}
        if group:
            params["group"] = group
        if weight > 1:
            params["weight"] = weight
        self.marker(mid, "mob_spawn", pos=(x, y, z), params=params or None)

    def chest(self, mid, x, y, z, facing, loot=None, items=None):
        self.set(x, y, z, mc("chest", facing=facing, type="single", waterlogged="false"))
        params = {"loot_table": loot} if loot else {"items": items}
        self.marker(mid, "chest", pos=(x, y, z), facing=facing, params=params)


def rect(x0, x1, z0, z1):
    return {(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)}


def doors(*sides):
    return [(side, (0, 0, 0)) for side in sides]


def corridor_area(*sides, half=3):
    lo, hi = 8 - half, 7 + half
    area = rect(lo, hi, lo, hi)
    arms = {"north": rect(lo, hi, 1, lo - 1), "south": rect(lo, hi, hi + 1, 14),
            "west": rect(1, lo - 1, lo, hi), "east": rect(hi + 1, 14, lo, hi)}
    for side in sides:
        area |= arms[side]
    return area


def runner(p, cells, state=BLACK_BRICKS, edge=COPPER_OXIDIZED):
    """Chemin au sol : dalles de blackstone bordées de cuivre patiné."""
    for x, z in sorted(cells):
        border = any((x + dx, z + dz) not in cells for dx, dz in N4)
        p.set(x, FLOOR, z, edge if border else state)


# ---------------------------------------------------------------- départ et couloirs
def entrance():
    """Vestibule : grand vitrail rétroéclairé au nord, moteur de cristal au centre, trois portes."""
    p = Piece("entrance", "start", "rest", weight=1, max_count=1)
    p.shell(rect(1, 14, 3, 14), doors("south", "east", "west"), height=9)
    p.window("north", 4, 11, 6, 11, depth=2,
             glass=lambda u, y: GLASS_PURPLE if y == 11 or u in (4, 11) else (GLASS_CYAN if u in (7, 8) else GLASS_BLUE))
    runner(p, rect(7, 8, 11, 14) | rect(1, 5, 7, 8) | rect(10, 14, 7, 8))
    # Estrade et moteur de cristal.
    p.fill(6, FLOOR + 1, 7, 9, FLOOR + 1, 10,
           lambda x, y, z: BLACK_CHISELED if (x in (6, 9) and z in (7, 10)) else BLACK_BRICKS)
    p.fill(7, FLOOR + 2, 8, 8, FLOOR + 2, 9, GRATE_OX)
    p.fill(7, FLOOR + 3, 8, 8, FLOOR + 3, 9, AMETHYST)
    for x, z in rect(7, 8, 8, 9):
        p.set(x, FLOOR + 4, z, cluster())
    for x, z in ((6, 7), (9, 7), (6, 10), (9, 10)):
        p.set(x, FLOOR + 2, z, candle(3))
    p.studs(((5, 6), (10, 6), (5, 11), (10, 11), (6, 9), (9, 9)), BULB)
    p.chandelier(7, 5, drop=3)
    for x, z in ((3, 5), (12, 5), (3, 12), (12, 12)):
        p.hang(x, z, length=3)
    p.pilasters(spacing=4, offset=2)
    for x in (2, 13):
        for z in (3, 14):
            p.set(x, FLOOR + 1, z, stairs("polished_deepslate", "south" if z == 3 else "north"))
    p.mark("player_spawns", 6, FLOOR + 1, 5)
    p.mark("player_spawns", 9, FLOOR + 1, 5)
    return p


def vaulted(p, axis="z", lo=5, hi=10, ribs=(3, 7, 12), lamp=LANTERN):
    """Arcs de voûte : piliers engagés et marches renversées, lanterne au centre de chaque travée."""
    y_top = p.top - 1
    for r in ribs:
        for side, x in (("lo", lo), ("hi", hi)):
            facing_in = ("east" if side == "lo" else "west") if axis == "z" else ("south" if side == "lo" else "north")
            px, pz = (x, r) if axis == "z" else (r, x)
            for y in range(FLOOR + 1, y_top):
                p.set(px, y, pz, BLACK if y != FLOOR + 3 else BULB_SOFT)
            p.set(px, y_top, pz, stairs("polished_blackstone", facing_in, "top"))
            p.set(px, FLOOR + 1, pz, BLACK_BRICKS)
        for k in range(lo + 1, hi):
            px, pz = (k, r) if axis == "z" else (r, k)
            p.set(px, p.top, pz, COPPER_OXIDIZED)


def corridor_straight():
    p = Piece("hall_straight", "corridor", weight=20)
    p.shell(corridor_area("north", "south"), doors("north", "south"), height=6)
    vaulted(p, ribs=(3, 8, 12))
    runner(p, rect(7, 8, 1, 14))
    for z in (5, 10):
        p.hang(7, z, length=1)
        p.hang(8, z, length=1)
    for z in (1, 14):
        for x in (6, 9):
            p.set(x, FLOOR, z, BULB)
    for z in (5, 10):
        p.set(4, FLOOR + 4, z, BULB)
        p.set(11, FLOOR + 4, z, BULB)
    p.spawn("mobs", 7, 7)
    # Emplacement facultatif tiré selon la seed (docs/PIEGES.md) : piège de couloir en travers, en cycle.
    p.trap_slot("hall_trap", "corridor", pos=(6, FLOOR + 1, 10), facing="east", trigger="cyclic", chance=0.3,
                cooldown_seconds=2.5)
    return p


def corridor_crystal():
    """Couloir aux vitrines de géode : améthyste derrière le verre, lumière froide."""
    p = Piece("hall_crystal", "corridor", weight=8, max_count=3)
    p.shell(corridor_area("north", "south", half=2), doors("north", "south"), height=6)
    p.fill(5, FLOOR + 1, 1, 5, FLOOR + 5, 2, BLACK_BRICKS)
    p.fill(10, FLOOR + 1, 1, 10, FLOOR + 5, 2, BLACK_BRICKS)
    p.fill(5, FLOOR + 1, 13, 5, FLOOR + 5, 14, BLACK_BRICKS)
    p.fill(10, FLOOR + 1, 13, 10, FLOOR + 5, 14, BLACK_BRICKS)
    p.area -= rect(5, 5, 1, 2) | rect(10, 10, 1, 2) | rect(5, 5, 13, 14) | rect(10, 10, 13, 14)
    for wx, inner, out in ((5, 6, 4), (10, 9, 11)):
        for z in range(3, 13):
            vitrine = 4 <= z <= 11 and z not in (7, 8)
            for y in range(FLOOR + 1, p.top):
                if vitrine and FLOOR + 2 <= y <= FLOOR + 4:
                    p.set(wx, y, z, GLASS_PURPLE if y == FLOOR + 4 else GLASS_BLUE)
                    p.set(out, y, z, AMETHYST)
                    p.set(out - (1 if wx == 5 else -1), y, z, DEEP_BRICKS)
                elif vitrine and y in (FLOOR + 1, FLOOR + 5):
                    p.set(wx, y, z, COPPER if y == FLOOR + 5 else BLACK)
    # Cristaux dans les vitrines (sur l'améthyste, à l'intérieur du mur épais).
    for z in range(4, 12):
        if z in (7, 8):
            continue
        for y in (FLOOR + 2, FLOOR + 3):
            p.set(4, y, z, AMETHYST)
            p.set(11, y, z, AMETHYST)
    for wx in (4, 11):
        for z in range(4, 12):
            if z not in (7, 8):
                p.set(wx, FLOOR + 4, z, cluster("up") if (z % 2) else SEA_LANTERN)
                p.set(wx, FLOOR + 1, z, SEA_LANTERN if z % 3 == 0 else AMETHYST)
    for x in (4, 11):
        for z in (7, 8):
            for y in range(FLOOR + 1, p.top):
                p.set(x, y, z, BLACK if y != FLOOR + 3 else BULB)
    runner(p, rect(7, 8, 1, 14), state=DEEP_POLISHED, edge=COPPER_OXIDIZED)
    for z in (4, 11):
        p.hang(7, z, length=1, lamp=SOUL_LANTERN)
        p.hang(8, z, length=1, lamp=LANTERN)
    for z in (1, 7, 8, 14):
        p.set(7, FLOOR, z, BULB)
    p.spawn("mobs", 8, 7)
    p.trap_slot("hall_trap", "corridor", pos=(6, FLOOR + 1, 10), facing="east", trigger="beam", chance=0.25)
    return p


def corridor_turn():
    p = Piece("hall_turn", "corridor", weight=14)
    p.shell(corridor_area("north", "east"), doors("north", "east"), height=6)
    runner(p, rect(7, 8, 1, 8) | rect(7, 14, 7, 8))
    # Engrenage suggéré dans l'angle extérieur : roue de cuivre et de blackstone.
    for (x, z) in ((5, 10), (6, 10), (5, 9)):
        p.set(x, FLOOR + 1, z, BLACK_BRICKS)
    p.fill(5, FLOOR + 2, 10, 5, FLOOR + 4, 10, GRATE)
    p.set(5, FLOOR + 5, 10, BULB)
    p.set(6, FLOOR + 2, 10, COPPER_CHISELED)
    p.set(5, FLOOR + 2, 9, COPPER_CHISELED)
    p.set(6, FLOOR + 3, 10, candle(2))
    p.set(5, FLOOR + 3, 9, candle(2))
    for x, z in ((7, 3), (11, 7)):
        p.hang(x, z, length=1)
    p.hang(8, 8, length=2)
    p.set(4, FLOOR + 4, 2, BULB)
    p.set(13, FLOOR + 4, 11, BULB)
    p.set(11, FLOOR + 4, 4, BULB)
    p.set(4, FLOOR + 4, 7, BULB)
    p.set(9, FLOOR + 4, 11, BULB)
    p.spawn("mobs", 8, 6)
    p.trap_slot("hall_trap", "corridor", pos=(6, FLOOR + 1, 3), facing="east", trigger="beam", chance=0.25)
    return p


def junction_t():
    p = Piece("hall_junction", "junction", weight=10)
    p.shell(corridor_area("north", "east", "west"), doors("north", "east", "west"), height=6)
    runner(p, rect(7, 8, 1, 8) | rect(1, 14, 7, 8))
    # Médaillon de cuivre au croisement.
    for x, z in rect(6, 9, 6, 9):
        if (x, z) in rect(7, 8, 7, 8):
            p.set(x, FLOOR, z, BULB)
        elif x in (6, 9) and z in (6, 9):
            p.set(x, FLOOR, z, COPPER_CHISELED)
    # Niche au sud : console mécanique.
    p.set(7, FLOOR + 1, 10, mc("crafter", crafting="false", orientation="north_up", triggered="false"))
    p.set(8, FLOOR + 1, 10, mc("crafter", crafting="false", orientation="north_up", triggered="false"))
    p.set(7, FLOOR + 2, 10, candle(3))
    p.set(8, FLOOR + 2, 10, HEAVY_CORE)
    p.set(6, FLOOR + 1, 10, BLACK_CHISELED)
    p.set(9, FLOOR + 1, 10, BLACK_CHISELED)
    p.fill(6, FLOOR + 2, 11, 9, FLOOR + 4, 11, lambda x, y, z: BULB if (x, y) in ((6, FLOOR + 3), (9, FLOOR + 3)) else GRATE_OX)
    p.hang(7, 4, length=1)
    p.hang(3, 8, length=1)
    p.hang(12, 7, length=1)
    p.hang(8, 8, length=2)
    for x, z in ((4, 3), (11, 3), (2, 4), (13, 4), (2, 11), (13, 11)):
        p.set(x, FLOOR + 4, z, BULB)
    p.spawn("mobs_west", 5, 7)
    p.spawn("mobs_east", 10, 8)
    p.trap_slot("arm_trap", "corridor", pos=(12, FLOOR + 1, 6), facing="south", trigger="beam", chance=0.2)
    return p


def crossroads():
    """Rotonde au pilier de cristal."""
    p = Piece("hall_cross", "junction", weight=6, max_count=3)
    area = corridor_area("north", "east", "south", "west") | (rect(3, 12, 3, 12) - rect(3, 3, 3, 3)
                                                             - rect(12, 12, 3, 3) - rect(3, 3, 12, 12) - rect(12, 12, 12, 12))
    p.shell(area, doors("north", "east", "south", "west"), height=7)
    ring = {(x, z) for x, z in area if 3 <= x <= 12 and 3 <= z <= 12} - rect(4, 11, 4, 11)
    for x, z in sorted(area):
        if (x, z) in ring:
            p.set(x, FLOOR, z, DEEP_POLISHED)
    runner(p, rect(7, 8, 1, 14) | rect(1, 14, 7, 8))
    # Pilier central : socle de blackstone, fût de grilles allumées, couronne d'améthyste.
    p.column(7, 7, 8, 8, FLOOR + 1, p.top - 1, ring={FLOOR + 2: GRATE_OX, FLOOR + 3: SEA_LANTERN,
                                                    FLOOR + 4: GRATE_OX, FLOOR + 5: AMETHYST, FLOOR + 6: COPPER_CHISELED})
    for x, z, f in ((6, 7, "west"), (6, 8, "west"), (9, 7, "east"), (9, 8, "east"),
                    (7, 6, "north"), (8, 6, "north"), (7, 9, "south"), (8, 9, "south")):
        p.set(x, FLOOR + 5, z, cluster(f))
    for x, z in ((7, 7), (8, 8), (7, 8), (8, 7)):
        p.set(x, FLOOR, z, BLACK_CHISELED)
    for x, z in ((4, 4), (11, 4), (4, 11), (11, 11)):
        p.hang(x, z, length=2)
    for x, z in ((3, 4), (4, 3), (12, 4), (11, 3), (3, 11), (4, 12), (12, 11), (11, 12)):
        p.set(x, FLOOR, z, BULB)
    p.spawn("mobs_north", 5, 5)
    p.spawn("mobs_south", 10, 10)
    p.trap_slot("arm_trap", "corridor", pos=(6, FLOOR + 1, 2), facing="east", trigger="cyclic", chance=0.2,
                cooldown_seconds=3)
    return p


def stairs_hall():
    """Liaison verticale : porte basse au nord, porte haute au sud, deux volées et un palier sous un lustre."""
    p = Piece("hall_stairs", "vertical", weight=7, max_count=3, size=(1, 2, 1))
    p.shell(rect(1, 14, 1, 14), [("north", (0, 0, 0)), ("south", (0, 1, 0))], height=26, cornice=False)
    p.pilasters(spacing=5, offset=2, sconce=FLOOR + 3)
    for x, z, (dx, dz), u in p.wall_faces():
        if u % 5 == 2 and not p.near_door(x, z) and not p.near_door(x, z - CELL):
            p.set(x, FLOOR + 13, z, BULB)
            p.set(x, FLOOR + 20, z, BULB)

    def step(xs, z, y, facing):
        for x in xs:
            for below in range(FLOOR + 1, y):
                p.set(x, below, z, DEEP_BRICKS if below < y - 1 else DEEP_POLISHED)
            p.set(x, y, z, stairs("deepslate_brick", facing))

    for i in range(8):  # première volée, vers le sud
        step(range(2, 5), 4 + i, FLOOR + 1 + i, "south")
    for x, z in rect(2, 13, 12, 14):  # palier
        for y in range(FLOOR + 1, FLOOR + 8):
            p.set(x, y, z, DEEP_BRICKS)
        p.set(x, FLOOR + 8, z, BLACK_BRICKS if (x + z) % 2 else DEEP_POLISHED)
    for i in range(8):  # seconde volée, vers le nord
        step(range(11, 14), 11 - i, FLOOR + 9 + i, "north")
    top = FLOOR + CELL
    for x, z in rect(5, 13, 2, 3) | rect(5, 10, 4, 14):  # passerelle haute
        p.set(x, top, z, DEEP_POLISHED if x in (5, 10) else BLACK_BRICKS)
    for z in range(4, 14):
        p.set(5, top + 1, z, BLACK_WALL)
        p.set(10, top + 1, z, BLACK_WALL)
    for z in (6, 10):
        p.set(5, top + 2, z, LANTERN_STAND)
        p.set(10, top + 2, z, LANTERN_STAND)
    # Garde-corps des volées.
    for i in range(8):
        p.set(5, FLOOR + 2 + i, 4 + i, BLACK_WALL)
        if 11 - i >= 4:
            p.set(10, FLOOR + 10 + i, 11 - i, BLACK_WALL)
    for x in range(5, 11):
        p.set(x, FLOOR + 9, 12, BLACK_WALL)
    for x, z in ((7, 13), (2, 13), (13, 13)):
        p.set(x, FLOOR + 9, z, candle(4))
    p.chandelier(7, 8, drop=5)
    for x, z in ((3, 2), (12, 2), (2, 7), (13, 7), (7, 2), (6, 9), (9, 10), (9, 6), (6, 5)):
        p.set(x, FLOOR, z, BULB)
    for x, z in ((3, 9), (12, 5)):
        p.set(x, FLOOR + 1, z, BULB)
    for z in (5, 9):  # appliques le long des volées
        p.set(0, FLOOR + 7, z, BULB)
        p.set(15, FLOOR + 15, z + 1, BULB)
    for x, z in rect(2, 13, 12, 14):
        if x in (4, 8, 12) and z == 13:
            p.set(x, FLOOR + 8, z, BULB)
    for x, z in ((7, 5), (8, 12), (7, 9)):
        p.set(x, top, z, BULB)
    p.spawn("mobs_low", 7, 6)
    p.spawn("mobs_landing", 8, 13, y=FLOOR + 9)
    return p


# ---------------------------------------------------------------- salles de combat
def room_pillars():
    p = Piece("hall_pillars", "room", weight=12, max_count=4)
    p.shell(rect(1, 14, 1, 14), doors("north", "south", "east"), height=8)
    runner(p, rect(7, 8, 1, 14) | rect(7, 14, 7, 8))
    for x0, z0 in ((3, 3), (11, 3), (3, 11), (11, 11)):
        p.column(x0, z0, x0 + 1, z0 + 1, FLOOR + 1, p.top - 1,
                 ring={FLOOR + 3: BULB, FLOOR + 6: COPPER_CHISELED, FLOOR + 7: COPPER})
        for dx, dz in ((-1, 0), (2, 1), (0, -1), (1, 2)):
            x, z = x0 + dx, z0 + dz
            p.set(x, FLOOR + 1, z, stairs("polished_blackstone", {(-1, 0): "east", (2, 1): "west",
                                                                   (0, -1): "south", (1, 2): "north"}[(dx, dz)]))
    for x, z in rect(6, 9, 6, 9):
        p.set(x, FLOOR, z, COPPER_CHISELED if (x + z) % 2 else COPPER)
    p.studs(((7, 7), (8, 8)), BULB)
    p.chandelier(7, 7, drop=4)
    p.pilasters(spacing=4, offset=1)
    for x, z in ((1, 7), (14, 2), (2, 14), (1, 1), (14, 14), (14, 12), (1, 12), (12, 1)):
        p.set(x, FLOOR, z, BULB)
    p.spawn("mobs_west", 3, 7)
    p.spawn("mobs_east", 12, 9)
    p.spawn("mobs_center", 9, 5, weight=2)
    # Dalles piégées facultatives au sud du centre : piège de salle tiré selon la seed.
    p.trap_slot("floor_trap", "room", box=((6, FLOOR + 1, 10), (9, FLOOR + 1, 11)), facing="east", trigger="plate",
                chance=0.35)
    return p


def room_bridges():
    """Passerelles au-dessus d'un bassin de lave, garde-corps et lanternes."""
    p = Piece("lava_bridges", "room", weight=8, max_count=2)
    p.shell(rect(1, 14, 1, 14), doors("north", "south", "east"), height=8, base=0,
            floor=lambda x, z: mc("magma_block") if (x + z) % 5 == 0 else BLACK)
    walk = rect(5, 10, 1, 2) | rect(5, 10, 13, 14) | rect(6, 9, 3, 12) | rect(10, 14, 6, 9) | rect(4, 11, 5, 10)
    for x, z in sorted(p.area):
        p.set(x, 1, z, LAVA)
        for y in (2, 3):
            p.set(x, y, z, AIR)
        p.set(x, FLOOR, z, AIR)
    for x, z in sorted(walk):
        p.set(x, FLOOR, z, BLACK_BRICKS if (x, z) not in rect(6, 9, 6, 9) else COPPER_CHISELED)
        p.set(x, 3, z, stairs("polished_blackstone", "south", "top") if (x + z) % 4 == 0 else BLACK)
    for x, z in rect(7, 8, 7, 8):
        p.set(x, FLOOR, z, BULB)
    # Garde-corps : murets au bord des passerelles, sauf vers les portes.
    rail = set()
    for x, z in sorted(walk):
        for dx, dz in N4:
            n = (x + dx, z + dz)
            if n in p.area and n not in walk:
                rail.add((x, z))
    for x, z in sorted(rail):
        p.set(x, FLOOR + 1, z, BLACK_WALL)
    for x, z in sorted(rail):
        if (x + z) % 4 == 1:
            p.set(x, FLOOR + 2, z, LANTERN_STAND)
    # Piles sous les passerelles, chaînes de suspension.
    for x, z in ((6, 3), (9, 3), (6, 12), (9, 12), (12, 6), (12, 9), (4, 5), (4, 10), (11, 5), (11, 10)):
        p.fill(x, 1, z, x, 3, z, BLACK_BRICKS)
    for x, z in ((6, 4), (9, 4), (6, 11), (9, 11), (13, 6), (13, 9)):
        for y in range(FLOOR + 2, p.top):
            if p.get(x, y, z) == AIR:
                p.set(x, y, z, CHAIN)
        p.set(x, FLOOR + 1, z, BLACK_WALL)
    p.pilasters(spacing=4, offset=2, sconce=FLOOR + 3, y0=0)
    p.chandelier(7, 7, drop=3)
    p.spawn("mobs_north", 7, 4)
    p.spawn("mobs_platform", 8, 9, weight=2, group="arcadia_dungeon:sanctum_marksman")
    p.spawn("mobs_east", 12, 7)
    p.trap_slot("walk_trap", "room", box=((7, FLOOR + 1, 4), (8, FLOOR + 1, 6)), facing="east", trigger="plate",
                chance=0.3)
    return p


def room_flooded():
    """Salle inondée : eau d'un bloc éclairée par le fond, chaussées de pierre, cascade dans une niche."""
    p = Piece("flooded_hall", "room", weight=7, max_count=2)
    p.shell(rect(1, 14, 1, 14), doors("north", "south", "west"), height=8, base=FLOOR - 1,
            floor=lambda x, z: SEA_LANTERN if (x % 4 == 2 and z % 4 == 2) else mc("dark_prismarine"))
    causeway = rect(5, 10, 1, 2) | rect(5, 10, 13, 14) | rect(1, 2, 5, 10) | rect(6, 9, 1, 14) | rect(1, 9, 6, 9)
    for x, z in sorted(p.area):
        if (x, z) in causeway:
            p.set(x, FLOOR, z, BLACK_BRICKS if 6 <= x <= 9 or 6 <= z <= 9 else DEEP_POLISHED)
        else:
            p.set(x, FLOOR, z, WATER)
    for x, z in sorted(causeway):
        if any((x + dx, z + dz) in p.area and (x + dx, z + dz) not in causeway for dx, dz in N4):
            p.set(x, FLOOR, z, COPPER_OXIDIZED)
    for x0, z0 in ((3, 3), (11, 3), (3, 11), (11, 11)):
        p.fill(x0, FLOOR, z0, x0 + 1, FLOOR, z0 + 1, BLACK_BRICKS)
        p.column(x0, z0, x0 + 1, z0 + 1, FLOOR + 1, p.top - 1,
                 ring={FLOOR + 3: BULB, FLOOR + 7: COPPER_CHISELED_OX})
    # Cascade : source dans une niche du mur est, chute jusqu'au bassin.
    for z in (11, 12):
        for y in range(FLOOR, p.top):
            p.set(15, y, z, DEEP_BRICKS)
        p.set(14, p.top - 1, z, WATER)
        for y in range(FLOOR + 1, p.top - 1):
            p.set(14, y, z, WATER_FALLING)
        p.set(14, FLOOR, z, WATER)
        p.set(13, p.top - 1, z, GRATE_OX)
    p.set(14, p.top - 1, 10, GRATE_OX)
    p.set(14, p.top - 1, 13, GRATE_OX)
    p.pilasters(spacing=4, offset=0, sconce=FLOOR + 3, lamp=BULB, y0=FLOOR)
    for x, z in ((7, 4), (8, 11)):
        p.hang(x, z, length=2)
    p.hang(4, 7, length=2)
    p.studs(((7, 7), (8, 8)), BULB)
    p.spawn("mobs_west", 3, 8)
    p.spawn("mobs_pool", 12, 7, y=FLOOR, group="minecraft:drowned", weight=2)
    p.spawn("mobs_south", 7, 12)
    p.trap_slot("causeway_trap", "room", box=((2, FLOOR + 1, 6), (4, FLOOR + 1, 8)), facing="east",
                trigger="plate", chance=0.3)
    return p


def room_gallery():
    """Galerie à deux niveaux : tribunes au-dessus, tireurs en hauteur."""
    p = Piece("gallery", "room", weight=8, max_count=2)
    p.shell(rect(1, 14, 1, 14), doors("north", "south"), height=10)
    balcony_y = FLOOR + 5
    runner(p, rect(7, 8, 1, 14))
    for x0, x1, rail_x in ((1, 3, 4), (12, 14, 11)):
        for x in range(x0, x1 + 1):
            for z in range(1, 10):
                p.set(x, balcony_y, z, BLACK_BRICKS if x != rail_x - (1 if rail_x == 4 else -1) else DEEP_POLISHED)
            for i, z in enumerate(range(14, 9, -1)):  # escalier vers le nord
                y = FLOOR + 1 + i
                for below in range(FLOOR + 1, y):
                    p.set(x, below, z, DEEP_BRICKS)
                p.set(x, y, z, stairs("deepslate_brick", "north"))
        for z in range(1, 10):
            p.set(rail_x, balcony_y, z, COPPER_OXIDIZED)
            p.set(rail_x, balcony_y + 1, z, BLACK_WALL)
        for z in (3, 7):
            p.set(rail_x, balcony_y + 2, z, LANTERN_STAND)
        for z in (2, 5, 8):  # consoles sous la tribune
            p.set(rail_x, balcony_y - 1, z, stairs("polished_blackstone", "east" if rail_x == 4 else "west", "top"))
        for z in (3, 7):
            for y in range(FLOOR + 1, balcony_y):
                p.set(rail_x, y, z, BLACK if y != FLOOR + 2 else BULB)
    # Tuyaux de cuivre le long des murs nord et sud, au-dessus des portes.
    for z in (1, 14):
        for x in range(5, 11):
            p.set(x, p.top - 2, z, rod("east"))
    p.chandelier(7, 5, drop=4)
    p.chandelier(8, 10, drop=4)
    for x, z in ((7, 1), (8, 14), (5, 7), (10, 8), (6, 12), (9, 3)):
        p.set(x, FLOOR, z, BULB)
    for x, z in ((2, 1), (13, 1), (2, 5), (13, 5), (1, 9), (14, 9)):
        p.set(x, balcony_y, z, BULB)
    for x in (1, 14):
        for z in (2, 6):
            p.set(0 if x == 1 else 15, balcony_y + 2, z, BULB)
    for x, z in ((2, 3), (13, 3), (2, 7), (13, 7)):
        p.set(x, FLOOR, z, BULB)
    p.spawn("mobs_floor", 7, 8, weight=2)
    p.spawn("mobs_west_balcony", 2, 4, y=balcony_y + 1, group="arcadia_dungeon:sanctum_marksman")
    p.spawn("mobs_east_balcony", 13, 6, y=balcony_y + 1, group="arcadia_dungeon:sanctum_marksman")
    # Grande salle : tourelle ou pluie de boulons au milieu de la nef, tirée selon la seed.
    p.trap_slot("nave_trap", "hall", box=((6, FLOOR + 1, 10), (9, FLOOR + 1, 12)), trigger="proximity", chance=0.35,
                radius=6)
    return p


def room_engine():
    """Salle des machines sur deux cellules : cuve de lave vitrée, piston de cuivre, volants suggérés."""
    p = Piece("engine_hall", "room", weight=6, max_count=1, size=(2, 1, 1))
    p.shell(rect(1, 30, 1, 14), [("west", (0, 0, 0)), ("east", (1, 0, 0)), ("south", (0, 0, 0))], height=9)
    runner(p, rect(1, 30, 7, 8))
    # Moteur central : deux cylindres sur socle, cuves de lave vitrées, pistons de cuivre jusqu'au plafond.
    for z0 in (3, 10):
        p.fill(13, FLOOR + 1, z0, 18, FLOOR + 1, z0 + 2, BLACK_BRICKS)
        for x in (13, 18):
            p.fill(x, FLOOR + 2, z0, x, FLOOR + 4, z0 + 2, lambda x, y, z: BULB if y == FLOOR + 3 and z == z0 + 1 else BLACK)
        for x in range(14, 18):
            for z in range(z0, z0 + 3):
                inner = x in (15, 16) and z == z0 + 1
                for y in (FLOOR + 2, FLOOR + 3):
                    p.set(x, y, z, LAVA if inner else GLASS_CYAN)
                p.set(x, FLOOR + 4, z, COPPER_CHISELED if inner else COPPER)
        for x in (15, 16):
            for y in range(FLOOR + 5, p.top):
                p.set(x, y, z0 + 1, COPPER_BLOCK if y % 2 else GRATE)
        for x in (14, 17):
            p.set(x, FLOOR + 5, z0 + 1, LANTERN_STAND)
    p.area -= rect(13, 18, 3, 5) | rect(13, 18, 10, 12)
    # Volants : roues de blackstone à rayons de cuivre dans le mur nord.
    for cx in (6, 25):
        for dx in range(-2, 3):
            for dy in range(-2, 3):
                x, y = cx + dx, FLOOR + 4 + dy
                r = abs(dx) + abs(dy)
                if r == 0:
                    p.set(x, y, 0, BULB)
                elif dx == 0 or dy == 0:
                    p.set(x, y, 0, COPPER if r < 2 else COPPER_CHISELED)
                elif abs(dx) == 2 and abs(dy) == 2:
                    continue
                else:
                    p.set(x, y, 0, BLACK)
    # Mêmes roues contre le mur sud (sans porte de ce côté sur la seconde cellule).
    for cx in (25,):
        for dx in range(-2, 3):
            for dy in range(-2, 3):
                x, y = cx + dx, FLOOR + 4 + dy
                r = abs(dx) + abs(dy)
                if abs(dx) == 2 and abs(dy) == 2:
                    continue
                p.set(x, y, 15, BULB if r == 0 else (COPPER if dx == 0 or dy == 0 else BLACK))
    p.pilasters(spacing=5, offset=0)
    for x in (9, 22):
        p.chandelier(x, 7, drop=3)
    for x in (4, 27):
        p.hang(x, 8, length=2)
    for x, z in ((2, 2), (29, 2), (2, 13), (29, 13), (11, 2), (20, 2), (11, 13), (20, 13), (5, 4), (26, 11),
                 (5, 11), (26, 4)):
        p.set(x, FLOOR, z, BULB)
    p.spawn("mobs_west", 5, 8)
    p.spawn("mobs_east", 26, 7)
    p.spawn("mobs_engine_north", 15, 2, weight=2)
    p.spawn("mobs_engine_south", 16, 13)
    p.trap_slot("engine_trap", "hall", box=((22, FLOOR + 1, 6), (25, FLOOR + 1, 9)), facing="west",
                trigger="proximity", chance=0.4, radius=6)
    return p


# ---------------------------------------------------------------- pièges
def trap_arrows():
    """Galerie des rouages : arc entre deux bobines, pistons muraux armés par les plaques, lame pendulaire."""
    p = Piece("arrow_gallery", "corridor", "trap", weight=7, max_count=2)
    area = rect(6, 9, 1, 14) | rect(5, 10, 1, 1) | rect(5, 10, 14, 14)
    p.shell(area, doors("north", "south"), height=5)
    for z in range(2, 14):
        p.set(7, FLOOR, z, BLACK_BRICKS)
        p.set(8, FLOOR, z, BLACK_BRICKS)
    # Niches de cuivre ciselé dans les murs, là où étaient les distributeurs.
    for i, z in enumerate((3, 5, 7, 9, 11, 13)):
        wall_x = 5 if i % 2 == 0 else 10
        p.set(wall_x, FLOOR + 2, z, COPPER_CHISELED)
        p.set(wall_x, FLOOR + 1, z, BLACK_CHISELED)
        p.set(wall_x, FLOOR + 3, z, COPPER_CHISELED_OX)
    # Arc entre deux bobines en travers du couloir, armé par un rayon arcanique : on a le temps de passer.
    p.marker("arc_gate", "trap", pos=(6, FLOOR + 1, 3), facing="east",
             params={"kind": "tesla_coils", "trigger": "beam", "length": 4, "cooldown_seconds": 3})
    # Pistons muraux : une plaque de chaque côté les arme, l'un après l'autre (chaînage).
    p.marker("piston_west", "trap", pos=(6, FLOOR + 1, 6), facing="east",
             params={"kind": "piston_wall", "trigger": "linked", "length": 4}, links=["piston_east"])
    p.marker("piston_east", "trap", pos=(9, FLOOR + 1, 10), facing="west",
             params={"kind": "piston_wall", "trigger": "linked", "length": 4})
    # Lame pendulaire qui balaie le couloir en travers, en cycle.
    # Piège de couloir en cycle au milieu : lame pendulaire, scie, vapeur ou piston, tiré selon la seed.
    p.marker("blade", "trap", pos=(6, FLOOR + 1, 8), facing="east",
             params={"kind": "pendulum", "pool": "corridor", "trigger": "cyclic", "length": 4, "cooldown_seconds": 1.5})
    traps = ["piston_west"]
    for z in (4, 12):
        for x in (7, 8):
            p.set(x, FLOOR + 1, z, mc("heavy_weighted_pressure_plate", power="0"))
    p.marker("plate_north", "trigger_zone", box=((6, FLOOR + 1, 4), (9, FLOOR + 1, 4)),
             params={"once": False, "cooldown_seconds": 4}, links=traps)
    p.marker("plate_south", "trigger_zone", box=((6, FLOOR + 1, 12), (9, FLOOR + 1, 12)),
             params={"once": False, "cooldown_seconds": 4}, links=traps)
    for z in range(2, 14):  # conduites de cuivre le long des murs, au-dessus des têtes
        for x in (6, 9):
            p.set(x, FLOOR + 4, z, rod("north"))
    for z in (2, 6, 10, 14):
        p.set(7 if z % 4 == 2 else 8, p.top, z, BULB)
    for z in (4, 8, 12):
        p.set(8 if z % 8 == 4 else 7, p.top, z, BULB)
    for x, z in ((8, 7), (8, 9)):
        p.set(x, p.top, z, BULB)
    for z in (1, 14):
        p.set(5, FLOOR, z, BULB)
        p.set(10, FLOOR, z, BULB)
    p.spawn("mobs", 8, 8, group="arcadia_dungeon:sanctum_marksman")
    return p


def trap_pits():
    """Salle des fosses : dalles à piques, fosse qui s'effondre sur un lit de piques, jet de flammes, embuscade."""
    p = Piece("pit_hall", "room", "trap", weight=6, max_count=2)
    p.shell(rect(1, 14, 1, 14), doors("north", "south"), height=7)
    # Chemin sûr en blackstone (lisible), dalles piégées en grille de cuivre oxydé.
    safe = rect(5, 10, 1, 2) | rect(2, 3, 2, 13) | rect(5, 10, 13, 14) | rect(2, 10, 2, 3) | rect(2, 10, 12, 13)
    for x, z in sorted(p.area):
        p.set(x, FLOOR, z, BLACK_BRICKS if (x, z) in safe else DEEP_TILES)
    spikes = [((7, 4, 4), (9, 4, 5)), ((11, 4, 4), (13, 4, 6)), ((11, 4, 9), (13, 4, 11)), ((4, 4, 9), (5, 4, 11))]
    for i, (lo, hi) in enumerate(spikes):
        for x in range(lo[0], hi[0] + 1):
            for z in range(lo[2], hi[2] + 1):
                p.set(x, FLOOR, z, GRATE_OX)
        # Type de départ, puis famille : le piège posé est tiré selon la seed (la grande dalle accepte aussi
        # tourelle et pluie de boulons).
        kind = ("gear_grinder", "collapse_rift", "bolt_rain", "chain_snare")[i]
        pool = "hall" if i == 2 else "room"
        p.marker(f"spikes_{i + 1}", "trap", box=((lo[0], FLOOR + 1, lo[2]), (hi[0], FLOOR + 1, hi[2])),
                 facing="east" if lo[0] < 8 else "west", params={"kind": kind, "pool": pool, "trigger": "plate"})
    # Fosse : le sol (y = 4) s'effondre ; dessous, cuvette fermée, lit de piques, marche pour remonter.
    p.fill(5, FLOOR - 2, 6, 10, FLOOR - 2, 9, DEEP_TILES)
    p.fill(5, FLOOR - 1, 6, 10, FLOOR - 1, 9, DEEP_BRICKS)
    p.fill(6, FLOOR - 1, 7, 9, FLOOR - 1, 8, AIR)
    p.set(6, FLOOR - 1, 7, BLACK_BRICKS)
    for x, z in rect(6, 9, 7, 8):
        p.set(x, FLOOR, z, COPPER_OXIDIZED if (x, z) != (6, 7) else DEEP_TILES)
    p.marker("collapse", "pit", box=((6, FLOOR, 7), (9, FLOOR, 8)), params={"delay_seconds": 0.8, "restore_seconds": 8})
    p.marker("pit_spikes", "spike_trap", box=((7, FLOOR - 1, 7), (9, FLOOR - 1, 8)),
             params={"trigger": "cyclic", "damage": 3, "interval_seconds": 1.5})
    # Jet de flammes dans le mur est, armé par une dalle du chemin.
    p.set(15, FLOOR + 1, 3, mc("blast_furnace", facing="west", lit="true"))
    p.marker("flames", "trap", pos=(14, FLOOR + 1, 3), facing="west",
             params={"kind": "steam_vents", "trigger": "linked", "length": 5})
    # Tourelle de cristal dans l'angle de la sortie : sort quand on s'approche.
    p.marker("turret", "trap", pos=(13, FLOOR + 1, 13),
             params={"kind": "crystal_turret", "trigger": "proximity", "radius": 7, "cooldown_seconds": 8})
    p.marker("flame_plate", "trigger_zone", box=((8, FLOOR + 1, 2), (10, FLOOR + 1, 3)),
             params={"once": False, "cooldown_seconds": 5}, links=["flames"])
    # Embuscade : en approchant de la sortie sud, une vague sort des niches.
    p.marker("ambush", "wave_trigger", pos=(12, FLOOR + 1, 13), params={"group": "arcadia_dungeon:sanctum_soldier", "count": 3})
    p.marker("ambush_zone", "trigger_zone", box=((5, FLOOR + 1, 12), (10, FLOOR + 1, 13)), links=["ambush"])
    p.pilasters(spacing=4, offset=0)
    for x, z in ((7, 3), (3, 7), (11, 13), (7, 10), (12, 8)):
        p.hang(x, z, length=2)
    for x, z in ((1, 1), (14, 1), (1, 14), (14, 14), (1, 8), (14, 8), (4, 5), (10, 10)):
        p.set(x, FLOOR, z, BULB)
    return p


# ---------------------------------------------------------------- trésor, repos, antichambre, boss
def treasure():
    """Caveau : salle de garde, mur fissuré qui s'ouvre au levier, coffre sur un socle d'or."""
    p = Piece("vault", "dead_end", "treasure", weight=4, max_count=1)
    p.shell(rect(3, 12, 1, 13), doors("north"), height=6)
    for x in range(3, 13):
        for y in range(FLOOR + 1, p.top):
            door = x in range(6, 10) and y <= FLOOR + 4
            p.set(x, y, 9, DEEP_CRACKED if door else p.masonry(x, y, 9))
    p.marker("vault_door", "hidden_door", box=((6, FLOOR + 1, 9), (9, FLOOR + 4, 9)), params={"layer_seconds": 0.3})
    # Le levier se cache contre un pilier, du côté de l'ombre.
    p.column(3, 6, 3, 6, FLOOR + 1, p.top - 1, ring={FLOOR + 4: COPPER_CHISELED})
    p.set(4, FLOOR + 2, 6, lever("east"))
    p.marker("vault_lever", "lever", pos=(4, FLOOR + 2, 6), facing="east", links=["vault_door"])
    p.column(12, 6, 12, 6, FLOOR + 1, p.top - 1, ring={FLOOR + 4: COPPER_CHISELED})
    # Caveau.
    for x, z in rect(4, 11, 10, 13):
        p.set(x, FLOOR, z, GILDED if (x + z) % 3 == 0 else BLACK_BRICKS)
    p.fill(6, FLOOR + 1, 12, 9, FLOOR + 1, 12, BLACK_CHISELED)
    p.set(7, FLOOR + 1, 12, GOLD)
    p.chest("vault_chest", 7, FLOOR + 2, 12, "north", loot="minecraft:chests/ancient_city")
    p.set(8, FLOOR + 2, 12, candle(4))
    p.set(6, FLOOR + 2, 12, cluster())
    p.set(9, FLOOR + 2, 12, cluster())
    p.fill(4, FLOOR + 1, 13, 11, FLOOR + 1, 13, AMETHYST)
    for x in (4, 11):
        p.set(x, FLOOR + 2, 13, cluster())
        p.set(x, FLOOR, 11, OCHRE)
    p.hang(7, 11, length=2)
    p.hang(8, 11, length=2)
    # Salle de garde.
    for z in (2, 5, 8):
        if z != 5:
            p.set(3, FLOOR, z, BULB)
        p.set(12, FLOOR, z, BULB)
    p.hang(7, 4, length=2, lamp=SOUL_LANTERN)
    p.hang(9, 6, length=1)
    p.set(5, FLOOR, 7, BULB)
    p.set(10, FLOOR, 3, BULB)
    p.set(4, FLOOR, 2, BULB)
    p.spawn("guard", 8, 5, group="minecraft:stray")
    return p


def rest_fountain():
    """Salle de repos : bassin, colonne de cristal, bancs, lumière douce."""
    p = Piece("fountain", "room", "rest", weight=5, max_count=2)
    p.shell(rect(1, 14, 1, 14), doors("north", "south"), height=8,
            floor=lambda x, z: CALCITE if (x + z) % 2 == 0 else DEEP_POLISHED)
    runner(p, rect(7, 8, 1, 4) | rect(7, 8, 11, 14), state=DEEP_POLISHED)
    # Bassin : margelle en marches, eau d'un bloc, colonne au centre.
    for x, z in rect(4, 11, 5, 10):
        rim = x in (4, 11) or z in (5, 10)
        p.set(x, FLOOR, z, SEA_LANTERN if (x, z) in ((5, 6), (10, 9), (5, 9), (10, 6)) else mc("dark_prismarine"))
        if rim:
            p.set(x, FLOOR + 1, z, BLACK_BRICKS)
        else:
            p.set(x, FLOOR + 1, z, WATER)
    p.column(7, 7, 8, 8, FLOOR + 1, FLOOR + 3, ring={FLOOR + 2: CALCITE, FLOOR + 3: AMETHYST})
    for x, z in rect(7, 8, 7, 8):
        p.set(x, FLOOR + 4, z, cluster())
    for x, z in ((4, 5), (11, 5), (4, 10), (11, 10)):
        p.set(x, FLOOR + 2, z, candle(4))
    for x, z in ((4, 7), (11, 8)):
        p.set(x, FLOOR + 2, z, LANTERN_STAND)
    # Verdure sur des bacs de mousse, bancs le long des murs.
    for x, z in ((2, 2), (13, 2), (2, 13), (13, 13)):
        p.set(x, FLOOR, z, MOSS)
        p.set(x, FLOOR + 1, z, mc("flowering_azalea"))
    for z in range(5, 11):
        p.set(1, FLOOR + 1, z, stairs("polished_deepslate", "west"))
        p.set(14, FLOOR + 1, z, stairs("polished_deepslate", "east"))
    for x, z in ((3, 3), (12, 12), (12, 3), (3, 12)):
        p.set(x, FLOOR + 1, z, MOSS_CARPET)
    p.window("east", 5, 10, FLOOR + 3, FLOOR + 6, depth=2, light=OCHRE,
             glass=lambda u, y: GLASS_PURPLE if y == FLOOR + 6 else GLASS_BLUE)
    p.window("west", 5, 10, FLOOR + 3, FLOOR + 6, depth=2, light=OCHRE,
             glass=lambda u, y: GLASS_PURPLE if y == FLOOR + 6 else GLASS_BLUE)
    p.area -= rect(1, 2, 4, 11) | rect(13, 14, 4, 11)
    p.chandelier(7, 7, drop=3, lamp=LANTERN)
    for x, z in ((3, 3), (12, 3), (3, 12), (12, 12)):
        p.hang(x, z, length=2)
    for x, z in ((2, 4), (13, 4), (2, 11), (13, 11), (4, 2), (11, 2), (4, 13), (11, 13), (7, 3), (8, 12)):
        p.set(x, FLOOR, z, BULB_SOFT)
    p.marker("fountain_rest", "rest_point", pos=(7, FLOOR + 1, 4), params={"radius": 6, "heal": 2})
    return p


def antechamber():
    """Antichambre : allée qui se resserre, braseros d'âmes, grande porte du gardien au sud."""
    p = Piece("antechamber", "antechamber", "rest", weight=10, max_count=1)
    p.shell(rect(1, 14, 1, 14), doors("north", "south"), height=9,
            floor=lambda x, z: BLACK_BRICKS if 5 <= x <= 10 else DEEP_POLISHED)
    runner(p, rect(6, 9, 1, 14), state=BLACK, edge=COPPER)
    for z in (3, 7, 11):
        for x in (6, 9):
            p.set(x, FLOOR, z, BULB)
    # Colonnade : statues de gardiens (piliers à tête de cuivre), braseros d'âmes.
    for z in (3, 7, 11):
        for x in (2, 13):
            p.column(x, z, x, z, FLOOR + 1, p.top - 1, ring={FLOOR + 4: COPPER_CHISELED_OX, FLOOR + 5: BULB_SOFT})
        for x in (4, 11):
            p.set(x, FLOOR + 1, z, BLACK_CHISELED)
            p.set(x, FLOOR + 2, z, SOUL_LANTERN_STAND)
    # Grande porte : cadre élargi de cuivre et d'améthyste autour de l'ouverture du sud.
    for x in range(2, 14):
        for y in range(FLOOR + 1, p.top):
            if x in range(5, 11) and y <= FLOOR + DOOR_HEIGHT:
                continue
            edge = x in (2, 3, 12, 13) or y >= FLOOR + DOOR_HEIGHT + 3
            if x in (3, 12) and y <= FLOOR + 7:
                state = BLACK_BRICKS
            elif y == FLOOR + DOOR_HEIGHT + 2 and 4 <= x <= 11:
                state = COPPER_CHISELED if x in (7, 8) else COPPER
            elif y == FLOOR + DOOR_HEIGHT + 3 and x in (7, 8):
                state = AMETHYST
            elif x in (4, 11) and y <= FLOOR + DOOR_HEIGHT + 1:
                state = BLACK_CHISELED if y % 2 else BLACK_BRICKS
            else:
                state = BLACK if edge else DEEP_BRICKS
            p.set(x, y, 14, state)
    p.area -= rect(2, 13, 14, 14) - rect(5, 10, 14, 14)
    p.hang(7, 5, length=3, lamp=SOUL_LANTERN)
    p.hang(8, 9, length=3, lamp=SOUL_LANTERN)
    p.hang(7, 12, length=2)
    for x, z in ((1, 1), (14, 1), (1, 5), (14, 5), (1, 9), (14, 9), (1, 13), (14, 13), (3, 1), (12, 1)):
        p.set(x, FLOOR, z, BULB_SOFT)
    p.pilasters(spacing=4, offset=1, lamp=BULB_SOFT)
    p.marker("last_rest", "rest_point", pos=(7, FLOOR + 1, 2), params={"radius": 4, "heal": 2})
    return p


def boss_arena():
    """Arène sur 2 × 2 cellules : balcon d'entrée, grand escalier, arène en contrebas, murs de lave vitrés."""
    p = Piece("arena", "boss", "boss", weight=10, max_count=1, size=(2, 1, 2))
    low = 1  # sol de l'arène, trois blocs sous les portes
    p.shell(rect(1, 30, 1, 30), [("north", (0, 0, 0))], height=10, base=low,
            ceiling=lambda x, z: BULB if (x % 6 == 3 and z % 6 == 3) else DEEP_TILES)
    for x, z in sorted(p.area):
        if z <= 4:
            for y in range(low, FLOOR):
                p.set(x, y, z, DEEP_BRICKS)
            p.set(x, FLOOR, z, BLACK_BRICKS if 5 <= x <= 10 else DEEP_POLISHED)
        else:
            ring = abs(x - 15.5) + abs(z - 18.5)
            if ring < 4:
                state = GILDED if (x + z) % 2 else BLACK_CHISELED
            elif ring < 5:
                state = COPPER_CHISELED
            elif x % 6 == 3 and z % 6 == 0:
                state = BULB
            else:
                state = DEEP_TILES if (x // 4 + z // 4) % 2 else DEEP_POLISHED
            p.set(x, low, z, state)
    # Garde-corps du balcon et grand escalier central.
    for x in range(1, 31):
        if not 4 <= x <= 27:
            p.set(x, FLOOR + 1, 4, BLACK_WALL)
    for i, z in enumerate((5, 6, 7)):
        y = FLOOR - 1 - i
        for x in range(4, 28):
            for below in range(low, y):
                p.set(x, below, z, DEEP_BRICKS)
            lit = (x - 4) % 6 == 2 and z != 6
            p.set(x, y, z, BULB if lit else stairs("polished_blackstone_brick", "north"))
    for x in (3, 28):
        for z in (5, 6, 7):
            for y in range(low, FLOOR + 1):
                p.set(x, y, z, BLACK_BRICKS)
            p.set(x, FLOOR + 1, z, BLACK_WALL)
        p.set(x, FLOOR + 2, 5, LANTERN_STAND)
    # Murs de lave derrière le verre, à l'est et à l'ouest, entre des pilastres.
    for wx, glass_x in ((1, 2), (30, 29)):
        for z in range(9, 30):
            pil = z % 5 == 4
            for y in range(low + 1, p.top - 1):
                if pil:
                    p.set(wx, y, z, BLACK if y != FLOOR + 2 else BULB)
                    p.set(glass_x, y, z, BLACK if y != FLOOR + 2 else BULB)
                else:
                    p.set(wx, y, z, LAVA if y < p.top - 2 else BLACK)
                    p.set(glass_x, y, z, mc("orange_stained_glass") if y < p.top - 2 else COPPER)
            p.set(glass_x, low, z, BLACK_BRICKS)
            p.set(wx, low, z, BLACK_BRICKS)
    p.area -= {(x, z) for x in (1, 2, 29, 30) for z in range(9, 30)}
    # Piliers pour se couvrir.
    for x0, z0 in ((7, 12), (23, 12), (7, 24), (23, 24), (15, 27), (11, 18), (19, 18)):
        if (x0, z0) in ((11, 18), (19, 18)):
            continue
        p.column(x0, z0, x0 + 1, z0 + 1, low + 1, p.top - 1,
                 ring={low + 3: BULB, low + 6: COPPER_CHISELED, low + 7: COPPER, p.top - 1: BLACK_BRICKS})
    # Trône du gardien : estrade au sud, cristaux, lumière d'âme.
    for x in range(13, 19):
        p.set(x, low + 1, 29, BLACK_CHISELED)
        p.set(x, low + 1, 30, BLACK_CHISELED)
    p.fill(14, low + 2, 30, 17, low + 6, 30, lambda x, y, z: AMETHYST if (x in (15, 16) and y == low + 6) else BLACK)
    p.fill(15, low + 2, 30, 16, low + 5, 30, PEARL)
    for x in (13, 18):
        p.set(x, low + 2, 29, SOUL_LANTERN_STAND)
    # Lustres.
    for x, z in ((10, 14), (21, 14), (10, 23), (21, 23), (15, 19)):
        p.chandelier(x, z, drop=4)
    for x, z in ((5, 2), (11, 2), (17, 2), (23, 2), (29, 2)):
        p.hang(x, z, length=2)
    for x in (2, 13, 19, 26):
        p.set(x, FLOOR, 2, BULB)
    for x, z in ((3, 9), (28, 9), (15, 9), (16, 29), (4, 29), (27, 29), (8, 30), (23, 30)):
        p.set(x, low, z, BULB)
    p.pilasters(spacing=6, offset=1, sconce=FLOOR + 3, y0=low + 1)
    p.marker("boss", "boss_spawn", pos=(15, low + 1, 19))
    return p


# ---------------------------------------------------------------- culs-de-sac
def dead_end_shrine():
    """Petit oratoire : niche de cristal, bougies, vitrail."""
    p = Piece("shrine", "dead_end", weight=10)
    p.shell(rect(3, 12, 1, 10), doors("north"), height=6)
    for x in range(5, 11):
        for y in range(FLOOR + 1, p.top):
            p.set(x, y, 11, AMETHYST if (x in (6, 9) or y >= FLOOR + 4) else DEEP_BRICKS)
    p.fill(7, FLOOR + 1, 10, 8, FLOOR + 1, 10, BLACK_CHISELED)
    p.fill(7, FLOOR + 2, 10, 8, FLOOR + 2, 10, CALCITE)
    p.set(7, FLOOR + 3, 10, cluster())
    p.set(8, FLOOR + 3, 10, cluster())
    p.area -= {(7, 10), (8, 10)}
    for x in (5, 10):
        p.set(x, FLOOR + 1, 10, BLACK_BRICKS)
        p.set(x, FLOOR + 2, 10, candle(4))
    for x, z in ((4, 2), (11, 2), (4, 9), (11, 9), (7, 6)):
        p.set(x, FLOOR, z, BULB_SOFT)
    p.set(6, FLOOR, 4, BULB)
    p.set(9, FLOOR, 8, BULB)
    p.hang(8, 5, length=2)
    p.pilasters(spacing=4, offset=1, lamp=BULB_SOFT)
    return p


def dead_end_collapsed():
    """Passage effondré : éboulis, conduite de cuivre tombée, toiles d'araignée."""
    p = Piece("collapsed", "dead_end", weight=6)
    p.shell(rect(4, 11, 1, 11), doors("north"), height=6)
    for x, z in sorted(p.area):
        if z >= 8:
            h = 3 if z >= 10 else (2 if z == 9 else 1)
            h += 1 if (x in (5, 10) and z >= 9) else 0
            for y in range(FLOOR + 1, FLOOR + 1 + h):
                p.set(x, y, z, p.pick((0.5, DEEP_COBBLED), (0.3, DEEP_TILES_CRACKED), (1, DEEP_CRACKED)))
    for x in (5, 6, 9, 10):
        p.set(x, FLOOR + 1, 6, rod("east"))
    p.set(7, FLOOR + 1, 6, GRATE_OX)
    p.set(8, FLOOR + 1, 7, slab("cobbled_deepslate"))
    for x, z, y in ((4, 1, p.top - 1), (11, 1, p.top - 1), (4, 7, p.top - 1), (11, 7, p.top - 1)):
        p.set(x, y, z, COBWEB)
    for x, z in ((4, 3), (11, 3), (5, 6), (10, 7), (7, 2)):
        p.set(x, FLOOR, z, BULB)
    p.set(7, FLOOR + 4, 11, BULB)
    p.hang(8, 4, length=2)
    p.spawn("mobs", 7, 4, group="minecraft:cave_spider")
    return p


def dead_end_archive():
    """Archive : rayonnages, lutrin, coffret de pièces."""
    p = Piece("archive", "dead_end", weight=5, max_count=3)
    p.shell(rect(2, 13, 1, 11), doors("north"), height=6)
    for z in (3, 5, 7, 9):
        for x in (2, 13):
            for y in range(FLOOR + 1, p.top - 1):
                p.set(x, y, z, BOOKSHELF if y < FLOOR + 4 else DEEP_POLISHED)
            p.set(x, FLOOR + 4, z, BULB_SOFT if z in (5, 9) else BOOKSHELF)
    for x in range(4, 12):
        for y in range(FLOOR + 1, FLOOR + 4):
            p.set(x, y, 11, BOOKSHELF if x not in (7, 8) else (BLACK if y < FLOOR + 3 else BULB_SOFT))
    p.area -= rect(4, 11, 11, 11)
    p.set(7, FLOOR + 1, 9, mc("lectern", facing="north", has_book="false", powered="false"))
    p.set(8, FLOOR + 1, 9, BLACK_CHISELED)
    p.set(8, FLOOR + 2, 9, candle(3))
    p.chest("archive_chest", 5, FLOOR + 1, 10, "north",
            items=[{"item": "minecraft:amethyst_shard", "count": 4}, {"item": "minecraft:copper_ingot", "count": 6},
                   {"item": "minecraft:experience_bottle", "count": 2}])
    for x, z in ((4, 2), (11, 2), (4, 7), (11, 7), (7, 5), (10, 10), (3, 10), (12, 10), (5, 8)):
        p.set(x, FLOOR, z, BULB_SOFT)
    p.hang(8, 4, length=2)
    p.spawn("mobs", 8, 6, group="arcadia_dungeon:sanctum_marksman")
    return p


def build_pieces():
    # L'ordre fait partie du kit : le changer change les donjons obtenus à partir d'une seed.
    pieces = [
        entrance(),
        corridor_straight(),
        corridor_crystal(),
        corridor_turn(),
        junction_t(),
        crossroads(),
        stairs_hall(),
        room_pillars(),
        room_bridges(),
        room_flooded(),
        room_gallery(),
        room_engine(),
        trap_arrows(),
        trap_pits(),
        treasure(),
        rest_fountain(),
        antechamber(),
        boss_arena(),
        dead_end_shrine(),
        dead_end_collapsed(),
        dead_end_archive(),
    ]
    for piece in pieces:
        connect(piece)
    return pieces


# ---------------------------------------------------------------- formes de connexion
def connect(piece):
    """Calcule les liaisons des murets, vitres et barreaux (comme le jeu à la pose)."""
    dirs = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
    for (x, y, z), state in sorted(piece.blocks.items()):
        name = base(state)
        wall, pane = is_wall_like(name), name.endswith("_pane") or name == "iron_bars"
        if not wall and not pane:
            continue
        links = {}
        for side, (dx, dz) in dirs.items():
            other = piece.get(x + dx, y, z + dz)
            oname = base(other)
            joined = other is not None and (oname == name or (wall and is_wall_like(oname)) or opaque(other)
                                            or (pane and oname is not None and (oname.endswith("_pane") or oname == "iron_bars"
                                                                                 or "glass" in oname)))
            links[side] = joined
        if wall:
            above = piece.get(x, y + 1, z)
            straight = (links["north"] and links["south"] and not links["east"] and not links["west"]) or \
                       (links["east"] and links["west"] and not links["north"] and not links["south"])
            up = not straight or (above is not None and not no_collision(above))
            piece.blocks[(x, y, z)] = mc(name, up=str(up).lower(), waterlogged="false",
                                         **{s: ("low" if j else "none") for s, j in links.items()})
        else:
            piece.blocks[(x, y, z)] = mc(name, waterlogged="false", **{s: str(j).lower() for s, j in links.items()})


# ---------------------------------------------------------------- contrôles
class Fault(Exception):
    pass


def require(cond, piece, message):
    if not cond:
        raise Fault(f"{piece.id} : {message}")


def doorway(piece, exit_):
    floor_y = exit_["cell"][1] * CELL + FLOOR
    x, z = piece.door_columns(exit_["side"], exit_["cell"])[2]
    return x, floor_y + 1, z


def check_doors(piece):
    """Sol plein, ouverture vide de 6 × 5, cadre plein autour, rien d'autre ouvert sur le bord."""
    for exit_ in piece.exits:
        cols = piece.door_columns(exit_["side"], exit_["cell"])
        floor_y = exit_["cell"][1] * CELL + FLOOR
        for x, z in cols:
            require(is_floor(piece.get(x, floor_y, z)), piece, f"porte {exit_} : sol absent en {(x, floor_y, z)}")
            for y in range(floor_y + 1, floor_y + DOOR_HEIGHT + 1):
                require(piece.get(x, y, z) == AIR, piece, f"porte {exit_} : ouverture bouchée en {(x, y, z)}")
            require(not no_collision(piece.get(x, floor_y + DOOR_HEIGHT + 1, z)), piece,
                    f"porte {exit_} : linteau absent au-dessus de {(x, z)}")
        (x0, z0), (x1, z1) = cols[0], cols[-1]
        ux, uz = (1, 0) if exit_["side"] in ("north", "south") else (0, 1)
        for fx, fz in ((x0 - ux, z0 - uz), (x1 + ux, z1 + uz)):
            for y in range(floor_y + 1, floor_y + DOOR_HEIGHT + 1):
                require(not no_collision(piece.get(fx, y, fz)), piece, f"porte {exit_} : montant absent en {(fx, y, fz)}")
        cx, cy, cz = doorway(piece, exit_)
        require((cx, cz) in [(c[0], c[1]) for c in cols], piece, "porte mal placée")
        side_ok = {"north": cz == 0, "south": cz == piece.d - 1, "west": cx == 0, "east": cx == piece.w - 1}
        require(side_ok[exit_["side"]], piece, f"sortie {exit_} hors du bord")


def opened_state(piece, open_doors):
    """Blocs de la pièce, portes cachées ouvertes si demandé (les fosses restent fermées)."""
    if not open_doors:
        return piece.blocks
    blocks = dict(piece.blocks)
    for m in piece.markers:
        if m["type"] == "hidden_door":
            lo, hi = m["box"]["min"], m["box"]["max"]
            for x in range(lo[0], hi[0] + 1):
                for y in range(lo[1], hi[1] + 1):
                    for z in range(lo[2], hi[2] + 1):
                        blocks[(x, y, z)] = AIR
    return blocks


def walk(piece, blocks):
    """Cases où l'on se tient, atteintes depuis la première porte (hauteur 2, marche d'un bloc)."""
    def at(x, y, z):
        return blocks.get((x, y, z))

    def free(x, y, z):
        if not piece.inside(x, y, z):
            return False
        s = at(x, y, z)
        return no_collision(s) and base(s) != "lava"

    def standable(x, y, z):
        feet, head = at(x, y, z), at(x, y + 1, z)
        return (free(x, y, z) and free(x, y + 1, z) and base(head) != "water"
                and piece.inside(x, y - 1, z) and is_floor(at(x, y - 1, z))
                and base(at(x, y - 1, z)) not in ("magma_block",) and base(feet) != "cobweb")

    start = doorway(piece, piece.exits[0])
    require(standable(*start), piece, f"porte bloquée {start}")
    seen, queue = {start}, deque([start])
    while queue:
        x, y, z = queue.popleft()
        for dx, dz in N4:
            for dy in (0, 1, -1):
                t = (x + dx, y + dy, z + dz)
                if t in seen or not standable(*t):
                    continue
                if dy == 1 and not free(x, y + 2, z):
                    continue
                if dy == -1 and not free(t[0], y + 1, t[2]):
                    continue
                seen.add(t)
                queue.append(t)
    return seen


def check_walk(piece):
    closed = walk(piece, piece.blocks)
    for exit_ in piece.exits:
        require(doorway(piece, exit_) in closed, piece, f"porte {exit_} inaccessible depuis la première")
    for kind, points in piece.points.items():
        for point in points:
            require(tuple(point) in closed, piece, f"point {kind} {point} inaccessible")
    for m in piece.markers:
        if m["type"] in ("mob_spawn", "boss_spawn", "rest_point", "wave_trigger"):
            require(tuple(m["pos"]) in closed, piece, f"marqueur {m['id']} {m['pos']} hors des cases accessibles")
    opened = walk(piece, opened_state(piece, True))
    for m in piece.markers:
        if m["type"] == "chest":
            x, y, z = m["pos"]
            near = any((x + dx, y + dy, z + dz) in opened for dx, dz in N4 for dy in (-1, 0, 1))
            require(near, piece, f"coffre {m['id']} hors d'atteinte, porte cachée ouverte")
        if m["type"] == "lever":
            x, y, z = m["pos"]
            near = any((x + dx, yy, z + dz) in closed for dx, dz in N4 + ((0, 0),) for yy in (y - 2, y - 1, y))
            require(near, piece, f"levier {m['id']} hors d'atteinte")
    return closed, opened


def check_sealed(piece, open_doors):
    """L'air accessible ne quitte la pièce que par l'ouverture des portes."""
    blocks = opened_state(piece, open_doors)
    openings = set()
    for exit_ in piece.exits:
        floor_y = exit_["cell"][1] * CELL + FLOOR
        for x, z in piece.door_columns(exit_["side"], exit_["cell"]):
            for y in range(floor_y + 1, floor_y + DOOR_HEIGHT + 1):
                openings.add((x, y, z))
    start = doorway(piece, piece.exits[0])
    seen, queue = {start}, deque([start])
    while queue:
        x, y, z = queue.popleft()
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            t = (x + dx, y + dy, z + dz)
            if t in seen:
                continue
            if not piece.inside(*t):
                require((x, y, z) in openings, piece, f"ouverture sur le vide près de {(x, y, z)}")
                continue
            state = blocks.get(t)
            require(state is not None or not open_doors, piece, f"bloc absent (vide) atteint en {t}")
            require(state is not None, piece, f"bloc absent (vide) atteint en {t}")
            if no_collision(state):
                seen.add(t)
                queue.append(t)


def light_map(piece, blocks):
    level = {}
    buckets = [[] for _ in range(16)]
    for pos, state in blocks.items():
        e = emission(state)
        if e:
            level[pos] = e
            buckets[e].append(pos)
    for current in range(15, 1, -1):
        for x, y, z in buckets[current]:
            if level.get((x, y, z)) != current:
                continue
            for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                t = (x + dx, y + dy, z + dz)
                if not piece.inside(*t) or opaque(blocks.get(t)):
                    continue
                if level.get(t, 0) < current - 1:
                    level[t] = current - 1
                    buckets[current - 1].append(t)
    return level


def check_light(piece, closed, opened):
    """Cases accessibles portes fermées : lumière portes fermées ; les autres : portes ouvertes."""
    shut, open_ = light_map(piece, piece.blocks), light_map(piece, opened_state(piece, True))
    light = {c: shut.get(c, 0) for c in closed}
    light.update({c: open_.get(c, 0) for c in opened - closed})
    dark = sorted((v, c) for c, v in light.items() if v < MIN_LIGHT)
    lights = list(light.values())
    require(not dark, piece, f"{len(dark)} cases sous {MIN_LIGHT} de lumière, dont {dark[:12]}")
    return min(lights), sum(lights) / len(lights)


ATTACHED_BELOW = ("candle", "amethyst_cluster", "_bud", "flowering_azalea", "azalea", "moss_carpet", "lectern")


def check_supports(piece):
    """Ce qui doit tenir sur un bloc tient : lanternes, bougies, cristaux, leviers, tapis."""
    for (x, y, z), state in sorted(piece.blocks.items()):
        name, p = base(state), props(state)
        if is_lantern(name):
            if p.get("hanging") == "true":
                above = piece.get(x, y + 1, z)
                require(base(above) == "chain" or is_floor(above) or is_wall_like(base(above)), piece,
                        f"lanterne suspendue dans le vide en {(x, y, z)}")
            else:
                below = piece.get(x, y - 1, z)
                require(is_wall_like(base(below)) or is_floor(below), piece, f"lanterne posée dans le vide en {(x, y, z)}")
        elif name == "amethyst_cluster":
            dx, dy, dz = {"up": (0, -1, 0), "down": (0, 1, 0), "north": (0, 0, 1), "south": (0, 0, -1),
                          "east": (-1, 0, 0), "west": (1, 0, 0)}[p["facing"]]
            require(is_floor(piece.get(x + dx, y + dy, z + dz)), piece, f"cristal sans support en {(x, y, z)}")
        elif any(t in name for t in ATTACHED_BELOW):
            below = piece.get(x, y - 1, z)
            require(below is not None and not no_collision(below) and not is_lantern(base(below)), piece,
                    f"{name} sans support en {(x, y, z)}")
        elif name == "lever":
            dx, dz = TOWARD[p["facing"]]
            require(is_floor(piece.get(x - dx, y, z - dz)), piece, f"levier sans mur en {(x, y, z)}")
        elif name == "chain":
            pass


def check_fluids(piece):
    """Une source ne coule nulle part : à côté et dessous, du fluide ou un bloc plein ; une chute tombe sur quelque chose."""
    for (x, y, z), state in sorted(piece.blocks.items()):
        if not is_fluid(state):
            continue
        falling = props(state).get("level") != "0"
        around = ((0, -1, 0),) if falling else ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0))
        for dx, dy, dz in around:
            n = piece.get(x + dx, y + dy, z + dz)
            require(n is not None and (base(n) == base(state) or not no_collision(n)), piece,
                    f"{base(state)} qui s'écoule en {(x, y, z)} vers {(x + dx, y + dy, z + dz)}")
            require(not (is_fluid(n) and base(n) != base(state)), piece, f"eau contre lave en {(x, y, z)}")


MARKER_TYPES = {"mob_spawn", "boss_spawn", "chest", "rest_point", "arrow_trap", "spike_trap", "fire_jet", "pit",
                "hidden_door", "lever", "trigger_zone", "wave_trigger", "trap"}


def check_markers(piece):
    """Règles de docs/KITS.md (le chargement du kit refait la validation complète)."""
    ids = [m["id"] for m in piece.markers]
    require(len(ids) == len(set(ids)), piece, "identifiants de marqueurs en double")
    by_id = {m["id"]: m for m in piece.markers}
    targeted = {link for m in piece.markers if m["type"] == "trigger_zone" for link in m.get("links", [])}
    for m in piece.markers:
        require(m["type"] in MARKER_TYPES, piece, f"type inconnu {m['type']}")
        require(len(m["id"]) <= 32 and all(c.isdigit() or c == "_" or "a" <= c <= "z" for c in m["id"]), piece,
                f"identifiant {m['id']}")
        points = [m["pos"]] if "pos" in m else [m["box"]["min"], m["box"]["max"]]
        for pt in points:
            require(piece.inside(*pt), piece, f"{m['id']} hors de la pièce")
        params = m.get("params", {})
        for link in m.get("links", []):
            require(link in by_id and link != m["id"], piece, f"{m['id']} : lien {link} absent")
        if m["type"] == "lever":
            require(m.get("links") and all(by_id[l]["type"] in ("hidden_door", "trap") for l in m["links"]), piece,
                    f"levier {m['id']}")
        if m["type"] == "trigger_zone":
            require(m.get("links"), piece, f"zone {m['id']} sans lien")
            for l in m["links"]:
                t = by_id[l]
                require(t["type"] in ("hidden_door", "wave_trigger", "trap") or t.get("params", {}).get("trigger") == "linked",
                        piece, f"zone {m['id']} vise {l} qui n'est pas lié")
            require(not (params.get("once", True) and "cooldown_seconds" in params), piece, f"{m['id']} : cooldown inutile")
        if m["type"] in ("arrow_trap", "spike_trap", "fire_jet", "pit") and params.get("trigger") == "linked":
            require(m["id"] in targeted, piece, f"piège {m['id']} lié mais jamais visé")
            require("interval_seconds" not in params, piece, f"{m['id']} : intervalle inutile")
        if m["type"] == "wave_trigger":
            require(m["id"] in targeted, piece, f"vague {m['id']} jamais déclenchée")
        if m["type"] == "chest":
            require(("loot_table" in params) != ("items" in params), piece, f"coffre {m['id']}")
            require(base(piece.get(*m["pos"])) == "chest", piece, f"coffre {m['id']} sans bloc de coffre")
        if m["type"] in ("arrow_trap", "fire_jet"):
            require(m.get("facing") in SIDES, piece, f"{m['id']} : orientation")
        if m["type"] == "trap":
            require(params.get("trigger", "plate") != "linked" or m["id"] in targeted
                    or any(m["id"] in o.get("links", []) for o in piece.markers), piece, f"piège {m['id']} jamais déclenché")
            if "pos" in m:
                require(no_collision(piece.get(*m["pos"])), piece, f"piège {m['id']} : noyau dans un bloc")
            require(piece.kind not in ("start", "boss") and piece.role not in ("rest", "boss"), piece,
                    f"piège {m['id']} dans une pièce sans piège")
            if "pool" in params:
                lo = m.get("pos") or m["box"]["min"]
                hi = m.get("pos") or m["box"]["max"]
                for x in range(lo[0], hi[0] + 1):
                    for z in range(lo[2], hi[2] + 1):
                        require(no_collision(piece.get(x, lo[1], z)) and no_collision(piece.get(x, lo[1] + 1, z))
                                and not no_collision(piece.get(x, lo[1] - 1, z)), piece,
                                f"piège {m['id']} : emplacement non praticable en {(x, lo[1], z)}")
                if params["pool"] == "corridor":
                    step = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}[m.get("facing", "north")]
                    for k in range(params.get("length", 4)):
                        x, z = lo[0] + step[0] * k, lo[2] + step[1] * k
                        require(no_collision(piece.get(x, lo[1], z)), piece,
                                f"piège {m['id']} : ligne coupée par un bloc en {(x, lo[1], z)}")
        if m["type"] == "boss_spawn":
            require(piece.kind == "boss", piece, "boss_spawn hors de la salle du boss")
        if m["type"] in ("hidden_door", "pit"):
            lo, hi = m["box"]["min"], m["box"]["max"]
            volume = (hi[0] - lo[0] + 1) * (hi[1] - lo[1] + 1) * (hi[2] - lo[2] + 1)
            require(volume <= 1024, piece, f"{m['id']} trop grand")
            for x in range(lo[0], hi[0] + 1):
                for y in range(lo[1], hi[1] + 1):
                    for z in range(lo[2], hi[2] + 1):
                        require(not no_collision(piece.get(x, y, z)), piece, f"{m['id']} : bloc vide en {(x, y, z)}")
    require(not (piece.points.get("wave_spawns") and any(m["type"] == "mob_spawn" for m in piece.markers)),
            piece, "wave_spawns et mob_spawn ensemble")


def check_kit(pieces):
    kinds = [p.kind for p in pieces]
    for k in ("start", "antechamber", "boss"):
        assert k in kinds, f"kit sans pièce {k}"
    for p in pieces:
        if p.kind == "antechamber":
            require(len(p.exits) == 2, p, "une antichambre a deux sorties")
        if p.kind in ("boss", "dead_end"):
            require(len(p.exits) == 1, p, "une sortie seulement")
        if p.kind == "start":
            require(p.points.get("player_spawns"), p, "départ sans player_spawns")
    assert any(p.kind == "dead_end" and p.size == (1, 1, 1) and p.max_count == 0 for p in pieces), \
        "il faut un cul-de-sac 1 × 1 × 1 illimité"


def check(piece):
    check_doors(piece)
    check_supports(piece)
    check_fluids(piece)
    check_markers(piece)
    check_sealed(piece, open_doors=False)
    check_sealed(piece, open_doors=True)
    closed, opened = check_walk(piece)
    return check_light(piece, closed, opened)


# ---------------------------------------------------------------- écriture
def structure_bytes(size, blocks):
    palette, index, entries = [], {}, []
    for position in sorted(blocks):
        state = blocks[position]
        if state not in index:
            index[state] = len(palette)
            palette.append(block_state(state))
        entries.append(Compound({"pos": List[Int]([Int(v) for v in position]), "state": Int(index[state])}))
    data = File({"DataVersion": Int(DATA_VERSION),
                 "size": List[Int]([Int(v) for v in size]),
                 "palette": List[Compound](palette),
                 "blocks": List[Compound](entries),
                 "entities": List[Compound]([])})
    raw = io.BytesIO()
    with gzip.GzipFile(fileobj=raw, mode="wb", filename="", mtime=0) as out:
        data.write(out)
    return raw.getvalue()


def manifest(pieces):
    result = {
        "schema_version": 2,
        "version": KIT_VERSION,
        "generation": {"min_pieces": 14, "max_pieces": 26, "min_boss_depth": 6,
                       "min_level": -1, "max_level": 2, "max_radius": 12},
        "pieces": [],
    }
    for piece in pieces:
        entry = {"id": piece.id, "structure": f"{NS}:{KIT}/{piece.id}", "kind": piece.kind, "role": piece.role,
                 "weight": piece.weight, "max_count": piece.max_count, "size": list(piece.size),
                 "exits": piece.exits, "points": piece.points}
        if piece.markers:
            entry["markers"] = piece.markers
        result["pieces"].append(entry)
    return json.dumps(result, indent=2) + "\n"


def render():
    pieces = build_pieces()
    files = {f"structure/{KIT}/{p.id}.nbt": structure_bytes((p.w, p.h, p.d), p.blocks) for p in pieces}
    files[f"dungeon_kit/{KIT}.json"] = manifest(pieces).encode("utf-8")
    return pieces, files


def main():
    pieces, files = render()
    check_kit(pieces)
    failures = []
    for piece in pieces:
        try:
            low, mean = check(piece)
            print(f"{piece.id:16s} {piece.kind:11s} {piece.w}x{piece.h}x{piece.d}  {len(piece.blocks):6d} blocs  "
                  f"lumière min {low:2d} moy {mean:4.1f}  marqueurs {len(piece.markers)}")
        except Fault as fault:
            failures.append(str(fault))
            print(f"ÉCHEC {fault}")
    if failures:
        sys.exit(1)
    _, again = render()
    assert again == files, "sortie non déterministe : deux constructions diffèrent"
    folder = RESOURCES / "structure" / KIT
    folder.mkdir(parents=True, exist_ok=True)
    for stale in folder.glob("*.nbt"):
        if f"structure/{KIT}/{stale.name}" not in files:
            stale.unlink()
    for path, data in files.items():
        target = RESOURCES / path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
    print(f"{len(pieces)} pièces écrites, sortie déterministe")


if __name__ == "__main__":
    main()
