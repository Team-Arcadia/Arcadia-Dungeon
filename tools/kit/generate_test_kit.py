"""Génère le kit de test (blocs vanilla) : structures .nbt, manifeste JSON (schéma 2) et gabarit des GameTests.

    pip install nbtlib
    python tools/kit/generate_test_kit.py

La sortie est déterministe. Chaque pièce est contrôlée : toutes ses portes doivent être reliées
à pied.
"""
import gzip
import json
import random
from collections import deque
from pathlib import Path

from nbtlib import Compound, File, Int, List, String

ROOT = Path(__file__).resolve().parents[2]
RESOURCES = ROOT / "neoforge" / "src" / "main" / "resources" / "data" / "arcadia_dungeon"
GAMETEST = ROOT / "neoforge" / "src" / "gametest" / "resources" / "data" / "arcadia_dungeon"

NS = "arcadia_dungeon"
DATA_VERSION = 3955  # Minecraft 1.21.1
CELL, FLOOR = 16, 4
DOOR = range(5, 11)  # 6 blocs de large
DOOR_HEIGHT = 5
AIR = "minecraft:air"
SIDES = ("north", "east", "south", "west")


class Piece:
    def __init__(self, pid, kind, role="combat", weight=10, max_count=0, size=(1, 1, 1)):
        self.id, self.kind, self.role = pid, kind, role
        self.weight, self.max_count, self.size = weight, max_count, size
        self.w, self.h, self.d = (n * CELL for n in size)
        self.blocks, self.nbt, self.exits, self.points, self.markers = {}, {}, [], {}, []
        self.rng = random.Random(pid)

    def set(self, x, y, z, state):
        assert 0 <= x < self.w and 0 <= y < self.h and 0 <= z < self.d, (self.id, x, y, z)
        self.blocks[(x, y, z)] = state

    def wall(self):
        roll = self.rng.random()
        if roll < 0.12:
            return "minecraft:cracked_stone_bricks"
        if roll < 0.2:
            return "minecraft:mossy_stone_bricks"
        return "minecraft:stone_bricks"

    def door_columns(self, side, cell):
        cx, _, cz = cell
        if side == "north":
            return [(cx * CELL + u, 0) for u in DOOR]
        if side == "south":
            return [(cx * CELL + u, self.d - 1) for u in DOOR]
        if side == "west":
            return [(0, cz * CELL + u) for u in DOOR]
        return [(self.w - 1, cz * CELL + u) for u in DOOR]

    def shell(self, area, doors, height=7, floor="minecraft:stone_bricks"):
        """Sol, murs et plafond autour des colonnes `area`, avec les portes `doors`."""
        top = FLOOR + height + 1
        columns = {}  # (x, z) -> {niveau de sol: hauteur libre}
        for xz in area:
            columns.setdefault(xz, {})[FLOOR] = height
        door_columns = {}
        for side, cell in doors:
            self.exits.append({"side": side, "cell": list(cell)})
            for xz in self.door_columns(side, cell):
                door_columns.setdefault(xz, set()).add(cell[1] * CELL + FLOOR)
        footprint = set(columns) | set(door_columns)
        walls = {(x + dx, z + dz) for x, z in footprint for dx in (-1, 0, 1) for dz in (-1, 0, 1)}
        walls = {(x, z) for x, z in walls if 0 <= x < self.w and 0 <= z < self.d} - set(columns)
        for x, z in sorted(walls):
            for y in range(FLOOR, top + 1):
                self.set(x, y, z, self.wall())
        for x, z in sorted(columns):
            self.set(x, FLOOR, z, floor)
            for y in range(FLOOR + 1, top):
                self.set(x, y, z, AIR)
            light = x % 5 == 2 and z % 5 == 2
            self.set(x, top, z, "minecraft:sea_lantern" if light else "minecraft:deepslate_bricks")
        for (x, z), levels in sorted(door_columns.items()):
            for floor_y in sorted(levels):
                self.set(x, floor_y, z, floor)
                for y in range(floor_y + 1, floor_y + DOOR_HEIGHT + 1):
                    self.set(x, y, z, AIR)

    def pillar(self, x, z, height=7, state="minecraft:polished_deepslate"):
        for y in range(FLOOR + 1, FLOOR + height + 1):
            self.set(x, y, z, state)

    def mark(self, name, x, z, y=FLOOR + 1):
        """Point nommé (schéma 1 : player_spawns, wave_spawns, boss_spawns)."""
        self.points.setdefault(name, []).append([x, y, z])

    def marker(self, mid, mtype, pos=None, box=None, facing=None, params=None, links=None):
        """Marqueur typé (schéma 2, docs/KITS.md), en blocs locaux à la pièce."""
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
            entry["links"] = links
        self.markers.append(entry)

    def chest(self, mid, x, z, facing, loot="minecraft:chests/simple_dungeon"):
        """Coffre vide dans la structure, rempli en partie par son marqueur."""
        self.set(x, FLOOR + 1, z, f"minecraft:chest[facing={facing},type=single,waterlogged=false]")
        self.marker(mid, "chest", pos=(x, FLOOR + 1, z), facing=facing, params={"loot_table": loot})


def rect(x0, x1, z0, z1):
    return {(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)}


def room_area():
    return rect(1, 14, 1, 14)


def corridor_area(*sides):
    area = rect(5, 10, 5, 10)
    arms = {"north": rect(5, 10, 1, 4), "south": rect(5, 10, 11, 14),
            "west": rect(1, 4, 5, 10), "east": rect(11, 14, 5, 10)}
    for side in sides:
        area |= arms[side]
    return area


def doors(*sides):
    return [(side, (0, 0, 0)) for side in sides]


def entrance():
    p = Piece("entrance", "start", "rest", weight=1, max_count=1)
    p.shell(room_area(), doors("south", "east", "west"), floor="minecraft:polished_andesite")
    for x in (6, 9):
        p.mark("player_spawns", x, 5)
    for x, z in ((3, 3), (12, 3)):
        p.pillar(x, z)
    return p


def corridor(pid, weight, *sides):
    p = Piece(pid, "corridor", weight=weight)
    p.shell(corridor_area(*sides), doors(*sides), height=6)
    p.mark("wave_spawns", 7, 7)
    # Emplacement facultatif tiré selon la seed (docs/PIEGES.md) : un piège de couloir en travers du bras nord,
    # armé par son rayon (on le voit, on passe entre deux coups).
    p.marker("hall_trap", "trap", pos=(5, FLOOR + 1, 3), facing="east",
             params={"pool": "corridor", "trigger": "beam", "length": 6, "chance": 0.3})
    return p


def junction(pid, weight, *sides):
    p = Piece(pid, "junction", weight=weight)
    p.shell(corridor_area(*sides), doors(*sides), height=6, floor="minecraft:andesite")
    p.mark("wave_spawns", 6, 8)
    p.mark("wave_spawns", 9, 8)
    return p


def pillar_room():
    p = Piece("pillar_room", "room", weight=12, max_count=4)
    p.shell(room_area(), doors("north", "south", "east"))
    for x, z in ((3, 3), (12, 3), (3, 12), (12, 12)):
        p.pillar(x, z)
    # Points de mobs typés : le centre reçoit deux fois plus de mobs.
    for mid, (x, z), weight in (("mobs_west", (3, 7), 1), ("mobs_east", (12, 8), 1), ("mobs_center", (7, 7), 2)):
        p.marker(mid, "mob_spawn", pos=(x, FLOOR + 1, z), params={"weight": weight} if weight > 1 else None)
    # Dalles piégées facultatives dans l'angle sud-ouest : piège de salle tiré selon la seed.
    p.marker("floor_trap", "trap", box=((5, FLOOR + 1, 10), (7, FLOOR + 1, 12)), facing="east",
             params={"pool": "room", "trigger": "plate", "chance": 0.3})
    return p


def rest_room():
    p = Piece("rest_room", "room", "rest", weight=5, max_count=2)
    p.shell(room_area(), doors("north", "south"), floor="minecraft:oak_planks")
    for x in (2, 3):
        for z in (6, 7, 8, 9):
            p.set(x, FLOOR + 1, z, "minecraft:red_carpet")
    for z in (6, 9):
        p.set(13, FLOOR + 1, z, "minecraft:barrel[facing=up,open=false]")
    p.set(13, FLOOR + 1, 8, "minecraft:lantern[hanging=false,waterlogged=false]")
    p.marker("campfire", "rest_point", pos=(7, FLOOR + 1, 8), params={"radius": 5, "heal": 2})
    return p


def trap_room():
    p = Piece("trap_room", "room", "trap", weight=7, max_count=3)
    p.shell(room_area(), doors("north", "south"), floor="minecraft:polished_blackstone")
    for x in range(1, 15):
        for z in (5, 6, 9, 10):
            safe = x in (3, 4) if z < 8 else x in (11, 12)
            if not safe:
                p.set(x, FLOOR, z, "minecraft:magma_block")
    p.mark("wave_spawns", 8, 12)
    # Piège à flèches dans le mur ouest : il balaie l'allée sûre du milieu.
    p.set(0, FLOOR + 2, 7, "minecraft:dispenser[facing=east,triggered=false]")
    p.marker("arrows", "arrow_trap", pos=(0, FLOOR + 2, 7), facing="east",
             params={"interval_seconds": 3, "damage": 3})
    # Allée sûre de l'est : un piège de salle toujours présent, son type tiré selon la seed.
    p.marker("lane_trap", "trap", box=((11, FLOOR + 1, 11), (13, FLOOR + 1, 13)), facing="west",
             params={"pool": "room", "trigger": "plate"})
    return p


def stairs():
    """Liaison verticale : porte basse au nord, porte haute au sud, 16 blocs plus haut."""
    p = Piece("stairs", "vertical", weight=7, max_count=3, size=(1, 2, 1))
    p.shell(room_area(), [("north", (0, 0, 0)), ("south", (0, 1, 0))], height=26)

    def step(xs, z, y, facing):
        for x in xs:
            for below in range(FLOOR + 1, y):
                p.set(x, below, z, "minecraft:stone_bricks")
            p.set(x, y, z, f"minecraft:stone_brick_stairs[facing={facing},half=bottom,shape=straight,waterlogged=false]")

    for i in range(8):  # première volée, vers le sud
        step(range(2, 5), 4 + i, FLOOR + 1 + i, "south")
    for x, z in rect(2, 13, 12, 14):  # palier
        p.set(x, FLOOR + 8, z, "minecraft:stone_bricks")
    for i in range(8):  # seconde volée, vers le nord
        step(range(11, 14), 11 - i, FLOOR + 9 + i, "north")
    top = FLOOR + CELL
    for x, z in rect(5, 13, 2, 3) | rect(5, 10, 4, 14):  # passerelle haute
        p.set(x, top, z, "minecraft:stone_bricks")
    for z in range(4, 14):
        p.set(5, top + 1, z, "minecraft:stone_brick_wall")
        p.set(10, top + 1, z, "minecraft:stone_brick_wall")
    for x, z in ((1, 7), (14, 7)):
        p.set(x, top + 3, z, "minecraft:sea_lantern")
    return p


def antechamber():
    p = Piece("antechamber", "antechamber", "rest", weight=10, max_count=1)
    p.shell(room_area(), doors("north", "south"), floor="minecraft:polished_blackstone_bricks")
    for z in (3, 7, 11):
        p.pillar(3, z, state="minecraft:chiseled_polished_blackstone")
        p.pillar(12, z, state="minecraft:chiseled_polished_blackstone")
        for x in (4, 11):
            p.set(x, FLOOR + 1, z, "minecraft:soul_lantern[hanging=false,waterlogged=false]")
    return p


def boss_room():
    p = Piece("boss_room", "boss", "boss", weight=10, max_count=1, size=(2, 1, 2))
    p.shell(rect(1, 30, 1, 30), [("north", (0, 0, 0))], height=10, floor="minecraft:polished_blackstone")
    for x, z in ((6, 8), (25, 8), (6, 23), (25, 23)):
        for dx in (0, 1):
            for dz in (0, 1):
                p.pillar(x + dx - (x > 15), z + dz - (z > 15), height=10)
    for x, z in rect(12, 19, 12, 19):
        p.set(x, FLOOR, z, "minecraft:gilded_blackstone")
    p.mark("boss_spawns", 16, 16)
    return p


def dead_end():
    p = Piece("dead_end", "dead_end", weight=10)
    p.shell(rect(3, 12, 1, 9), doors("north"), height=6)
    p.mark("wave_spawns", 7, 7)
    return p


def treasure():
    p = Piece("treasure", "dead_end", "treasure", weight=4, max_count=1)
    p.shell(rect(3, 12, 1, 11), doors("north"), height=6, floor="minecraft:polished_andesite")
    # Mur du caveau en z = 8, avec une porte cachée de 4 x 4 que le levier ouvre.
    for x in range(3, 13):
        for y in range(FLOOR + 1, FLOOR + 7):
            p.set(x, y, 8, "minecraft:cracked_stone_bricks" if x in range(6, 10) and y <= FLOOR + 4 else p.wall())
    p.marker("vault_door", "hidden_door", box=((6, FLOOR + 1, 8), (9, FLOOR + 4, 8)),
             params={"layer_seconds": 0.3})
    p.set(4, FLOOR + 2, 7, "minecraft:lever[face=wall,facing=north,powered=false]")
    p.marker("vault_lever", "lever", pos=(4, FLOOR + 2, 7), facing="north", links=["vault_door"])
    p.chest("vault_chest", 7, 10, "north")
    p.set(8, FLOOR + 1, 10, "minecraft:gold_block")
    return p


def build_pieces():
    # L'ordre fait partie du kit : le changer change les donjons obtenus à partir d'une seed.
    return [
        entrance(),
        corridor("corridor_straight", 20, "north", "south"),
        corridor("corridor_turn", 14, "north", "east"),
        junction("junction_t", 10, "north", "east", "west"),
        junction("crossroads", 6, "north", "east", "south", "west"),
        pillar_room(),
        rest_room(),
        trap_room(),
        stairs(),
        antechamber(),
        boss_room(),
        dead_end(),
        treasure(),
    ]


# ---------------------------------------------------------------- contrôle et écriture
def check_walkable(piece):
    """Toutes les portes doivent être reliées à pied (marche d'un bloc au maximum)."""
    soft = ("minecraft:air", "minecraft:red_carpet")

    def name(x, y, z):
        return piece.blocks.get((x, y, z), "void").split("[")[0]

    def free(x, y, z):
        return name(x, y, z) in soft

    def standable(x, y, z):
        below = name(x, y - 1, z)
        return (free(x, y, z) and free(x, y + 1, z)
                and below not in (*soft, "void", "minecraft:stone_brick_wall"))

    def doorway(exit_):
        floor_y = exit_["cell"][1] * CELL + FLOOR
        x, z = piece.door_columns(exit_["side"], exit_["cell"])[2]
        return x, floor_y + 1, z

    start = doorway(piece.exits[0])
    assert standable(*start), f"{piece.id} : porte bloquée {start}"
    seen, queue = {start}, deque([start])
    while queue:
        x, y, z = queue.popleft()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                target = (x + dx, y + dy, z + dz)
                if target not in seen and standable(*target):
                    seen.add(target)
                    queue.append(target)
    for exit_ in piece.exits:
        assert doorway(exit_) in seen, f"{piece.id} : porte {exit_} inaccessible"
    for kind, points in piece.points.items():
        for point in points:
            assert tuple(point) in seen, f"{piece.id} : point {kind} {point} inaccessible"
    for marker in piece.markers:
        if marker["type"] == "trap":
            assert piece.kind not in ("start", "boss") and piece.role != "rest", \
                f"{piece.id} : piège {marker['id']} dans une pièce sans piège"
            lo = marker.get("pos") or marker["box"]["min"]
            hi = marker.get("pos") or marker["box"]["max"]
            for x in range(lo[0], hi[0] + 1):
                for z in range(lo[2], hi[2] + 1):
                    assert (x, lo[1], z) in seen, f"{piece.id} : piège {marker['id']} hors du chemin en {(x, z)}"
        if marker["type"] in ("mob_spawn", "boss_spawn", "rest_point"):
            assert tuple(marker["pos"]) in seen, f"{piece.id} : marqueur {marker['id']} inaccessible"


def block_state(state):
    if "[" in state:
        name, raw = state[:-1].split("[", 1)
        properties = dict(item.split("=") for item in raw.split(","))
        return Compound({"Name": String(name),
                         "Properties": Compound({k: String(v) for k, v in properties.items()})})
    return Compound({"Name": String(state)})


def write_structure(path, size, blocks, nbt):
    palette, index, entries = [], {}, []
    for position in sorted(blocks):
        state = blocks[position]
        if state not in index:
            index[state] = len(palette)
            palette.append(block_state(state))
        entry = Compound({"pos": List[Int]([Int(v) for v in position]), "state": Int(index[state])})
        if position in nbt:
            entry["nbt"] = nbt[position]
        entries.append(entry)
    data = File({"DataVersion": Int(DATA_VERSION),
                 "size": List[Int]([Int(v) for v in size]),
                 "palette": List[Compound](palette),
                 "blocks": List[Compound](entries),
                 "entities": List[Compound]([])})
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, "wb") as raw, gzip.GzipFile(fileobj=raw, mode="wb", filename="", mtime=0) as out:
        data.write(out)


def main():
    manifest = {
        "schema_version": 2,
        "version": 3,
        "generation": {"min_pieces": 12, "max_pieces": 24, "min_boss_depth": 5,
                       "min_level": -1, "max_level": 2, "max_radius": 12},
        "pieces": [],
    }
    for piece in build_pieces():
        check_walkable(piece)
        write_structure(RESOURCES / "structure" / "test" / f"{piece.id}.nbt",
                        (piece.w, piece.h, piece.d), piece.blocks, piece.nbt)
        manifest["pieces"].append({
            "id": piece.id, "structure": f"{NS}:test/{piece.id}", "kind": piece.kind, "role": piece.role,
            "weight": piece.weight, "max_count": piece.max_count, "size": list(piece.size),
            "exits": piece.exits, "points": piece.points,
        })
        if piece.markers:
            manifest["pieces"][-1]["markers"] = piece.markers
        print(f"{piece.id:18s} {piece.w}x{piece.h}x{piece.d}  {len(piece.blocks)} blocs")
    target = RESOURCES / "dungeon_kit" / "test.json"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8", newline="\n")
    write_structure(GAMETEST / "structure" / "empty.nbt", (1, 1, 1), {(0, 0, 0): AIR}, {})


if __name__ == "__main__":
    main()
