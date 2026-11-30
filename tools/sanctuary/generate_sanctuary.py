"""Génère le lieu central (blocs vanilla 1.21.1) : structure .nbt et plan JSON, même méthode que le kit sanctum.

    pip install nbtlib
    python tools/sanctuary/generate_sanctuary.py

Une salle octogonale de la DA « Magie et mécanique » : pierre sombre polie, cuivre ciré, verre teinté rétroéclairé,
lanternes et cristaux. Au centre, un astrolabe de cuivre suspendu au-dessus d'un bassin de lumière ; trois estrades
au fond des alcôves : le maître des donjons (nord, devant une porte de cristal), le maître des classes (est, trois
autels aux couleurs des classes), le marchand (ouest, comptoir et marchandises). Entrée au sud.

Contrôles avant écriture (le script s'arrête à la première faute) :
- traversée à pied depuis l'arrivée (hauteur 2, marche d'un bloc) : chaque personnage est à portée (3 blocs) d'une case
  accessible, et sa propre place est libre sur 3 blocs de haut, posée sur un bloc plein ;
- lumière : chaque case accessible a un niveau de lumière de bloc d'au moins 8 (calcul de propagation du kit) ;
- supports : lanternes debout, bougies et cristaux tiennent sur un bloc ;
- aucun conteneur (rien à remplir ni à vider dans un lieu partagé) ;
- déterminisme : construit deux fois, octets comparés.
"""
import json
import math
import sys
from collections import deque
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "kit"))
from generate_sanctum_kit import (AMETHYST, BARS, BASALT, BLACK, BLACK_BRICKS, BLACK_CHISELED, BLACK_WALL,  # noqa: E402
                                  BOOKSHELF, BULB, CHAIN, COPPER, COPPER_BLOCK, COPPER_CHISELED,
                                  COPPER_CHISELED_OX, COPPER_OXIDIZED, COPPER_WEATHERED, DEEP_BRICKS, DEEP_CHISELED,
                                  DEEP_POLISHED, DEEP_TILES, GILDED, GLASS_BLUE, GLASS_CYAN, GLASS_PURPLE, GOLD,
                                  GRATE, LANTERN, LANTERN_STAND, OCHRE, PEARL, SEA_LANTERN, base, candle, cluster,
                                  emission, is_floor, mc, no_collision, opaque, slab, stairs, structure_bytes)

ROOT = Path(__file__).resolve().parents[2]
RESOURCES = ROOT / "neoforge" / "src" / "main" / "resources" / "data" / "arcadia_dungeon"
NS = "arcadia_dungeon"
NAME = "hall"
W, H, D = 33, 18, 33
C = 16
R = 15          # demi-côté de l'octogone
CUT = 21        # coin coupé : |dx| + |dz| <= CUT
WALL_TOP = 11
CEIL = 12
MIN_LIGHT = 8
REACH = 3.0
N4 = ((1, 0), (-1, 0), (0, 1), (0, -1))
CONTAINERS = ("chest", "barrel", "shulker_box", "hopper", "dropper", "dispenser", "furnace", "smoker",
              "decorated_pot", "chiseled_bookshelf", "crafter", "brewing_stand", "lectern")

CRYING = mc("crying_obsidian")
GLASS_YELLOW = mc("yellow_stained_glass")
GLASS_LIME = mc("lime_stained_glass")
VERDANT = mc("verdant_froglight", axis="y")
TINTED = mc("tinted_glass")
FLETCHING = mc("fletching_table")
RAW_COPPER = mc("raw_copper_block")
LODESTONE = mc("lodestone")
COPPER_SLAB_TOP = slab("waxed_cut_copper", "top")
BLACK_SLAB = slab("polished_blackstone_brick")
DEEP_SLAB = slab("deepslate_tile")


class Hall:
    def __init__(self):
        self.blocks = {}
        self.npcs = []
        self.arrival = None

    @staticmethod
    def inside(x, y, z):
        return 0 <= x < W and 0 <= y < H and 0 <= z < D

    def set(self, x, y, z, state):
        assert self.inside(x, y, z), (x, y, z)
        self.blocks[(x, y, z)] = state

    def get(self, x, y, z):
        return self.blocks.get((x, y, z))


def in_octagon(x, z, r=R, cut=CUT):
    dx, dz = abs(x - C), abs(z - C)
    return dx <= r and dz <= r and dx + dz <= cut


def is_wall(x, z):
    """Bord de l'octogone : dedans, avec un voisin (8 directions) dehors."""
    if not in_octagon(x, z):
        return False
    return any(not in_octagon(x + dx, z + dz) for dx in (-1, 0, 1) for dz in (-1, 0, 1))


def radius(x, z):
    return math.hypot(x - C, z - C)


# ---------------------------------------------------------------- construction
def shell(h):
    """Sol, murs, plafond et coupole ; tout l'intérieur en air (la pose creuse le terrain)."""
    for x in range(W):
        for z in range(D):
            if not in_octagon(x, z):
                continue
            r = radius(x, z)
            if is_wall(x, z):
                for y in range(0, CEIL + 1):
                    state = BLACK_BRICKS
                    if y in (0, 1):
                        state = DEEP_TILES
                    elif y == 6:
                        state = COPPER
                    elif y == WALL_TOP:
                        state = BLACK_CHISELED
                    h.set(x, y, z, state)
                continue
            # Sol : dalles sombres, deux anneaux de cuivre, rayons de briques vers les estrades et l'entrée.
            ring = round(r)
            floor = DEEP_POLISHED if (x + z) % 2 == 0 else DEEP_TILES
            if ring == 5:
                floor = COPPER
            elif ring == 10:
                floor = mc("waxed_exposed_cut_copper")
            elif ring == 11 and (x + z) % 4 == 0:
                floor = COPPER_WEATHERED
            if (abs(x - C) <= 1 or abs(z - C) <= 1) and 5 < r < 13 and ring != 10:
                floor = BLACK_BRICKS
            h.set(x, 0, z, floor)
            for y in range(1, CEIL):
                h.set(x, y, z, mc("air"))
            # Plafond à caissons ; oculus au centre.
            if r > 4.5:
                h.set(x, CEIL, z, GRATE if (x % 4 == 0 and z % 4 == 0) else DEEP_TILES)
            else:
                h.set(x, CEIL, z, mc("air"))
    # Coupole de verre au-dessus de l'oculus.
    for x in range(C - 6, C + 7):
        for z in range(C - 6, C + 7):
            r = radius(x, z)
            if 4.5 < r <= 5.5:
                for y in (CEIL + 1, CEIL + 2):
                    h.set(x, y, z, COPPER_BLOCK if (x + z) % 3 == 0 else GLASS_CYAN)
            elif r <= 4.5:
                for y in (CEIL + 1, CEIL + 2):
                    h.set(x, y, z, mc("air"))
                h.set(x, CEIL + 3, z, COPPER_CHISELED if r > 3.5 else GLASS_BLUE)
    h.set(C, CEIL + 4, C, COPPER_CHISELED_OX)


def windows(h):
    """Vitraux bleutés dans les pans diagonaux, rétroéclairés par une lanterne de mer dans le mur."""
    for x in range(W):
        for z in range(D):
            if not is_wall(x, z):
                continue
            dx, dz = x - C, z - C
            if abs(dx) == R or abs(dz) == R:
                continue  # pans droits : alcôves et entrée
            if (x + z) % 3 == 1:
                for y in range(3, 9):
                    if y != 6:
                        h.set(x, y, z, GLASS_CYAN if y < 6 else GLASS_BLUE)


def pillars(h):
    for px, pz in ((C - 8, C - 8), (C + 8, C - 8), (C - 8, C + 8), (C + 8, C + 8)):
        for y in range(1, CEIL):
            h.set(px, y, pz, BASALT)
        h.set(px, 1, pz, BLACK_CHISELED)
        h.set(px, 5, pz, OCHRE)
        h.set(px, 9, pz, OCHRE)
        h.set(px, CEIL - 1, pz, COPPER_CHISELED)
        for dx, dz in N4:
            h.set(px + dx, 1, pz + dz, BLACK_SLAB)


def centerpiece(h):
    """Bassin de lumière, socle et astrolabe de cuivre suspendu sous l'oculus."""
    for x in range(C - 2, C + 3):
        for z in range(C - 2, C + 3):
            edge = abs(x - C) == 2 or abs(z - C) == 2
            corner = abs(x - C) == 2 and abs(z - C) == 2
            h.set(x, 0, z, COPPER_CHISELED if edge else SEA_LANTERN)
            if edge:
                h.set(x, 1, z, BLACK_WALL if not corner else BLACK_CHISELED)
                if corner:
                    h.set(x, 2, z, LANTERN_STAND)
    h.set(C, 1, C, DEEP_CHISELED)
    h.set(C, 2, C, AMETHYST)
    h.set(C, 3, C, cluster("up"))
    # Astrolabe : un anneau de cuivre suspendu au-dessus des têtes, rayons vers un cœur de lumière, chaîne vers
    # l'oculus. Rien sous 7 blocs : la vue de l'entrée vers les alcôves reste dégagée.
    for y in range(9, CEIL + 4):
        h.set(C, y, C, CHAIN)
    ring_y = 8
    h.set(C, ring_y, C, PEARL)
    for a in range(24):
        t = a * math.tau / 24
        x, z = C + round(3.2 * math.cos(t)), C + round(3.2 * math.sin(t))
        h.set(x, ring_y, z, COPPER_CHISELED_OX if a % 6 == 0 else GRATE)
    for dx, dz in N4:
        for r in (1, 2):
            h.set(C + dx * r, ring_y, C + dz * r, BARS if r == 1 else COPPER_CHISELED)


def lights(h):
    """Lanternes pendues entre les caissons et ampoules de cuivre dans l'anneau du sol."""
    for x in range(W):
        for z in range(D):
            if not in_octagon(x, z, R - 2, CUT - 3):
                continue
            r = radius(x, z)
            if r < 5.5:
                continue
            if x % 6 == 4 and z % 6 == 4:
                h.set(x, CEIL - 1, z, CHAIN)
                h.set(x, CEIL - 2, z, CHAIN)
                h.set(x, CEIL - 3, z, LANTERN)
    for a in range(8):
        t = a * math.tau / 8 + math.tau / 16
        x, z = C + round(10 * math.cos(t)), C + round(10 * math.sin(t))
        h.set(x, 0, z, BULB)


def alcove(h, side):
    """Alcôve d'un pan droit : estrade d'une marche, renfoncement de 2 blocs dans un mur épaissi."""
    # Repère local : u le long du mur, v vers l'intérieur ; (u, v) -> (x, z).
    if side == "north":
        to = lambda u, v: (C + u, C - R + v)  # noqa: E731
        yaw = 0.0
    elif side == "east":
        to = lambda u, v: (C + R - v, C + u)  # noqa: E731
        yaw = 90.0
    else:
        to = lambda u, v: (C - R + v, C - u)  # noqa: E731
        yaw = -90.0
    # Estrade : 7 de large, 3 de profondeur, une marche devant.
    for u in range(-3, 4):
        for v in range(1, 4):
            x, z = to(u, v)
            h.set(x, 0, z, BLACK)
            top = BLACK_BRICKS if abs(u) == 3 else COPPER_CHISELED if v == 2 and u == 0 else BLACK
            if abs(u) == 2 and v == 3:
                top = BULB  # lumière au ras de l'estrade
            h.set(x, 1, z, top)
        x, z = to(u, 4)
        h.set(x, 1, z, BLACK_SLAB)
    # Colonnes de cuivre aux bords, lumière en haut.
    for u in (-4, 4):
        x, z = to(u, 1)
        for y in range(1, WALL_TOP):
            h.set(x, y, z, COPPER_BLOCK if y % 4 else COPPER_CHISELED)
        h.set(x, 7, z, OCHRE)
    npc = to(0, 2)
    return to, yaw, npc


def dungeon_master(h):
    to, yaw, (x, z) = alcove(h, "north")
    # Porte de cristal dans le mur : cadre de cuivre ciselé, obsidienne pleureuse, verre violet.
    for u in range(-2, 3):
        for y in range(2, 10):
            wx, wz = to(u, 0)
            frame = abs(u) == 2 or y in (2, 9)
            h.set(wx, y, wz, COPPER_CHISELED if frame else (CRYING if (u + y) % 2 == 0 else GLASS_PURPLE))
    for u in (-1, 1):
        wx, wz = to(u, 1)
        h.set(wx, 2, wz, cluster("up"))
    lx, lz = to(0, 1)
    h.set(lx, 10, lz, COPPER_CHISELED_OX)
    h.set(lx, 9, lz, LANTERN)
    h.npcs.append({"role": "dungeon_master", "x": x + 0.5, "y": 2.0, "z": z + 0.5, "yaw": yaw})


def class_master(h):
    to, yaw, (x, z) = alcove(h, "east")
    # Trois autels aux couleurs des classes : vitrail rétroéclairé et bougies.
    for u, glass, light, color in ((-2, GLASS_YELLOW, OCHRE, "yellow_"), (0, GLASS_BLUE, PEARL, "light_blue_"),
                                   (2, GLASS_LIME, VERDANT, "lime_")):
        wx, wz = to(u, 0)
        for y in range(3, 9):
            h.set(wx, y, wz, light if y == 5 else glass)
        h.set(wx, 2, wz, BLACK_CHISELED)
        h.set(wx, 9, wz, COPPER_CHISELED)
        ax, az = to(u, 1)
        if u != 0:
            h.set(ax, 2, az, BLACK_CHISELED)
            h.set(ax, 3, az, candle(4, color))
    for u in (-3, 3):
        for y in range(2, 6):
            wx, wz = to(u, 1)
            h.set(wx, y, wz, BOOKSHELF)
    h.npcs.append({"role": "class_master", "x": x + 0.5, "y": 2.0, "z": z + 0.5, "yaw": yaw})


def merchant(h):
    to, yaw, (x, z) = alcove(h, "west")
    # Comptoir devant le marchand (dalles de cuivre), marchandises derrière, balance pendue.
    for u in range(-2, 3):
        cx, cz = to(u, 4)
        if u in (-1, 0, 1):
            h.set(cx, 1, cz, COPPER_SLAB_TOP)
        else:
            h.set(cx, 1, cz, COPPER_BLOCK)
            h.set(cx, 2, cz, LANTERN_STAND)
    for u, stack in ((-3, (FLETCHING, RAW_COPPER)), (3, (GOLD, GILDED)), (-2, (COPPER_BLOCK,)), (2, (LODESTONE,))):
        bx, bz = to(u, 1)
        for i, state in enumerate(stack):
            h.set(bx, 2 + i, bz, state)
    for u in range(-2, 3):
        wx, wz = to(u, 0)
        for y in range(3, 8):
            h.set(wx, y, wz, BOOKSHELF if y < 7 else COPPER)
    gx, gz = to(-2, 1)
    h.set(gx, 3, gz, cluster("up"))
    sx, sz = to(0, 1)
    for y in (8, 9, 10):
        h.set(sx, y, sz, CHAIN)
    h.set(sx, 7, sz, LANTERN)
    h.npcs.append({"role": "merchant", "x": x + 0.5, "y": 2.0, "z": z + 0.5, "yaw": yaw})


def entrance(h):
    """Arche de 5 sur 5 au sud ; ampoules de part et d'autre ; arrivée juste à l'intérieur, face au centre."""
    z = C + R
    for x in range(C - 2, C + 3):
        h.set(x, 0, z, BLACK_BRICKS)
        for y in range(1, 6):
            h.set(x, y, z, mc("air"))
        h.set(x, 6, z, COPPER_CHISELED)
    for x in (C - 3, C + 3):
        for y in range(1, 7):
            h.set(x, y, z, COPPER_BLOCK if y % 3 else BULB)
        h.set(x, 7, z, OCHRE)
    for x in (C - 3, C + 3):
        h.set(x, 1, z - 1, BLACK_CHISELED)
        h.set(x, 2, z - 1, LANTERN_STAND)
    h.arrival = {"x": C + 0.5, "y": 1.0, "z": z - 2 + 0.5, "yaw": 180.0}


def build():
    h = Hall()
    shell(h)
    windows(h)
    pillars(h)
    centerpiece(h)
    lights(h)
    dungeon_master(h)
    class_master(h)
    merchant(h)
    entrance(h)
    return h


# ---------------------------------------------------------------- contrôles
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


def walk(h):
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
        require(in_octagon(x, z), f"case accessible hors de la salle {(x, y, z)}")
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


def check(h):
    for pos, state in h.blocks.items():
        name = base(state)
        require(not any(name == c or name.endswith("_" + c) for c in CONTAINERS), f"conteneur {name} en {pos}")
        x, y, z = pos
        if name in ("candle", "amethyst_cluster") or name.endswith("_candle") \
                or (name == "lantern" and "hanging=false" in state):
            below = h.get(x, y - 1, z)
            require(below is not None and not no_collision(below), f"{name} sans support en {pos}")
        if name == "lantern" and "hanging=true" in state:
            above = h.get(x, y + 1, z)
            require(above is not None and not no_collision(above), f"lanterne pendue sans attache en {pos}")
    cells = walk(h)
    for npc in h.npcs:
        x, y, z = int(npc["x"]), int(npc["y"]), int(npc["z"])
        require(is_floor(h.get(x, y - 1, z)), f"{npc['role']} sans sol")
        for dy in range(3):
            require(no_collision(h.get(x, y + dy, z)), f"{npc['role']} : place encombrée à y+{dy}")
        near = min(math.dist((npc["x"], npc["z"]), (cx + 0.5, cz + 0.5)) for cx, cy, cz in cells)
        require(near <= REACH, f"{npc['role']} hors de portée ({near:.1f})")
    light = light_map(h)
    low = min(light.get(c, 0) for c in cells)
    dark = sorted(c for c in cells if light.get(c, 0) < MIN_LIGHT)
    require(not dark, f"{len(dark)} cases sous {MIN_LIGHT} de lumière, dont {dark[:5]}")
    return len(cells), low


# ---------------------------------------------------------------- sortie
def render():
    h = build()
    files = {f"structure/sanctuary/{NAME}.nbt": structure_bytes((W, H, D), h.blocks)}
    layout = {"schema_version": 1, "structure": f"{NS}:sanctuary/{NAME}", "size": {"x": W, "y": H, "z": D},
              "arrival": h.arrival, "npcs": h.npcs}
    files[f"dungeon_sanctuary/{NAME}.json"] = (json.dumps(layout, indent=2) + "\n").encode("utf-8")
    return h, files


def main():
    h, files = render()
    try:
        cells, low = check(h)
    except Fault as fault:
        print(f"ÉCHEC {fault}")
        sys.exit(1)
    _, again = render()
    assert again == files, "sortie non déterministe : deux constructions diffèrent"
    for path, data in files.items():
        target = RESOURCES / path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
    print(f"{NAME} {W}x{H}x{D}  {len(h.blocks)} blocs  {cells} cases accessibles  lumière min {low}  "
          f"personnages {len(h.npcs)}")


if __name__ == "__main__":
    main()
