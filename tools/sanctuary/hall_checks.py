"""Contrôles du lieu central (appelés par generate_sanctuary.py) : traversée, portée des personnages, lumière, supports,
aucun conteneur. Le script s'arrête à la première faute."""
import math
from collections import deque

from generate_sanctum_kit import base, emission, is_floor, no_collision, opaque

N4 = ((1, 0), (-1, 0), (0, 1), (0, -1))
CONTAINERS = ("chest", "barrel", "shulker_box", "hopper", "dropper", "dispenser", "furnace", "smoker",
              "decorated_pot", "chiseled_bookshelf", "crafter", "brewing_stand", "lectern")


class Fault(Exception):
    pass


def require(cond, message):
    if not cond:
        raise Fault(message)


def standable(h, x, y, z):
    def free(xx, yy, zz):
        s = h.get(xx, yy, zz)
        return h.inside(xx, yy, zz) and no_collision(s) and base(s) != "lava"
    return free(x, y, z) and free(x, y + 1, z) and h.inside(x, y - 1, z) and is_floor(h.get(x, y - 1, z))


def walk(h, in_room):
    a = h.arrival
    start = (int(a["x"]), int(a["y"]), int(a["z"]))
    require(standable(h, *start), f"arrivée bloquée {start}")
    seen, queue = {start}, deque([start])
    while queue:
        x, y, z = queue.popleft()
        for dx, dz in N4:
            for dy in (0, 1, -1):
                t = (x + dx, y + dy, z + dz)
                if t in seen or not standable(h, *t):
                    continue
                if dy == 1 and not no_collision(h.get(x, y + 2, z)):
                    continue
                seen.add(t)
                queue.append(t)
    # On ne sort pas de la salle sans passer par l'entrée.
    for x, y, z in seen:
        require(in_room(x, z), f"case accessible hors de la salle {(x, y, z)}")
    return seen


def light_map(h):
    level, buckets = {}, [[] for _ in range(16)]
    for pos, state in h.blocks.items():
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
                if not h.inside(*t) or opaque(h.blocks.get(t)):
                    continue
                if level.get(t, 0) < current - 1:
                    level[t] = current - 1
                    buckets[current - 1].append(t)
    return level


def check(h, in_room, reach, min_light):
    for pos, state in h.blocks.items():
        name = base(state)
        require(not any(name == c or name.endswith("_" + c) for c in CONTAINERS), f"conteneur {name} en {pos}")
        x, y, z = pos
        if name in ("candle", "amethyst_cluster", "end_rod") or name.endswith("_candle") \
                or (name == "lantern" and "hanging=false" in state):
            below = h.get(x, y - 1, z)
            require(below is not None and not no_collision(below), f"{name} sans support en {pos}")
        if name == "lantern" and "hanging=true" in state:
            above = h.get(x, y + 1, z)
            require(above is not None and not no_collision(above), f"lanterne pendue sans attache en {pos}")
    cells = walk(h, in_room)
    for npc in h.npcs:
        x, y, z = int(npc["x"]), int(npc["y"]), int(npc["z"])
        require(is_floor(h.get(x, y - 1, z)), f"{npc['role']} sans sol")
        for dy in range(3):
            require(no_collision(h.get(x, y + dy, z)), f"{npc['role']} : place encombrée à y+{dy}")
        near = min(math.dist((npc["x"], npc["z"]), (cx + 0.5, cz + 0.5)) for cx, cy, cz in cells)
        require(near <= reach, f"{npc['role']} hors de portée ({near:.1f})")
    light = light_map(h)
    low = min(light.get(c, 0) for c in cells)
    dark = sorted(c for c in cells if light.get(c, 0) < min_light)
    require(not dark, f"{len(dark)} cases sous {min_light} de lumière, dont {dark[:5]}")
    return len(cells), low
