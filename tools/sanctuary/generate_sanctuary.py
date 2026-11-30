"""Génère le lieu central (blocs vanilla 1.21.1) : structure .nbt et plan JSON, même méthode que le kit sanctum.

    pip install nbtlib
    python tools/sanctuary/generate_sanctuary.py

Une salle octogonale de la DA « Magie et mécanique » : pierre sombre polie, cuivre ciré, verre teinté rétroéclairé,
lanternes et cristaux, colonnes à base et chapiteau, nervures de cuivre au plafond, rose des vents et couronne dentée
au sol, pilastres de cuivre, quatre panneaux de machinerie sur les pans diagonaux (fond sombre cerclé de cuivre, moyeu
de lumière, vitraux rétroéclairés de part et d'autre, conduite et bouche de vapeur). Au centre, un bassin de lumière
sous l'astrolabe (dessiné en maillage côté client, client.sanctuary) ; trois estrades au fond des alcôves : le maître
des donjons (nord, porte de cristal, tables de cartes et projecteurs), le maître des classes (est, quatre vitraux et
quatre socles aux couleurs des classes), le marchand (ouest, comptoir et marchandises). Entrée au sud, en arche.

Les engrenages, l'astrolabe, les conduites, les cristaux flottants et les effets des stands sont dessinés par le client
aux places fixées ici (repère du lieu : client.sanctuary.HallFrame) ; les blocs leur laissent la place.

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
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "kit"))
sys.path.insert(0, str(Path(__file__).resolve().parent))
from generate_sanctum_kit import (AMETHYST, BASALT, BLACK, BLACK_BRICKS, BLACK_CHISELED, BLACK_WALL,  # noqa: E402
                                  BOOKSHELF, BULB, CHAIN, COPPER, COPPER_BLOCK, COPPER_CHISELED,
                                  COPPER_CHISELED_OX, COPPER_OXIDIZED, COPPER_WEATHERED, DEEP_CHISELED,
                                  DEEP_POLISHED, DEEP_TILES, GILDED, GLASS_BLUE, GLASS_CYAN, GLASS_PURPLE, GOLD,
                                  GRATE, GRATE_OX, LANTERN, LANTERN_STAND, OCHRE, PEARL, SEA_LANTERN, cluster, mc,
                                  rod, slab, stairs, structure_bytes)
from hall_checks import Fault, check  # noqa: E402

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
# Engrenages muraux (côté client : HallFrame) : hauteur du grand, décalage le long du mur du grand et du petit.
GEAR_CY = 7.0
BIG_H = 1.9
SMALL_H, SMALL_DY = -1.0, 1.2
PIPE_A, PIPE_B = 13, 6   # conduites : cases (±13, ±6) et (±6, ±13) du centre

CRYING = mc("crying_obsidian")
GLASS_YELLOW = mc("yellow_stained_glass")
GLASS_LIME = mc("lime_stained_glass")
GLASS_RED = mc("red_stained_glass")
VERDANT = mc("verdant_froglight", axis="y")
SHROOM = mc("shroomlight")
FLETCHING = mc("fletching_table")
CARTOGRAPHY = mc("cartography_table")
RAW_COPPER = mc("raw_copper_block")
LODESTONE = mc("lodestone")
END_ROD = mc("end_rod", facing="up")
EXPOSED_CUT = mc("waxed_exposed_cut_copper")
COPPER_SLAB_TOP = slab("waxed_cut_copper", "top")
BLACK_SLAB = slab("polished_blackstone_brick")
DEEP_SLAB = slab("deepslate_tile")
FACING = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}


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
def floor_state(x, z):
    """Sol : dalles sombres, couronne dentée de cuivre autour du bassin, anneau extérieur, rose des vents à 8 branches."""
    dx, dz = x - C, z - C
    r = radius(x, z)
    ring = round(r)
    floor = DEEP_POLISHED if (x + z) % 2 == 0 else DEEP_TILES
    if ring == 5:
        floor = COPPER
    elif ring == 6 and gear_tooth(dx, dz):
        floor = COPPER_CHISELED
    elif ring == 10:
        floor = EXPOSED_CUT
    elif ring == 11 and (x + z) % 4 == 0:
        floor = COPPER_WEATHERED
    if 5 < r < 13 and ring != 10:
        if abs(dx) <= 1 or abs(dz) <= 1:
            floor = BLACK_BRICKS
        elif abs(dx) == abs(dz):
            floor = COPPER_OXIDIZED
    return floor


def gear_tooth(dx, dz):
    a = math.degrees(math.atan2(dz, dx)) % 30
    return a < 6 or a > 24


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
            h.set(x, 0, z, floor_state(x, z))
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


def diagonals(h):
    """Pans diagonaux : panneau de machinerie (fonds sombres cerclés de cuivre derrière le grand et le petit engrenage
    dessinés par le client, moyeu de lumière), vitraux rétroéclairés de part et d'autre, conduite de vapeur (tige de
    cuivre gainée côté client) sur une bouche de vapeur au sol. Les engrenages sont décalés le long du mur (h) pour que
    la colonne devant le pan n'en cache pas le moyeu."""
    for x in range(W):
        for z in range(D):
            if not is_wall(x, z):
                continue
            dx, dz = x - C, z - C
            if abs(dx) == R or abs(dz) == R:
                continue  # pans droits : alcôves et entrée
            s, t = abs(dx) + abs(dz), abs(dx) - abs(dz)
            for y in range(2, WALL_TOP):
                hh, vv = t * 0.7071, y + 0.5 - GEAR_CY
                big = math.hypot(hh - BIG_H, vv)
                small = math.hypot(hh - SMALL_H, vv - SMALL_DY)
                if s == CUT - 1:
                    if big < 0.8:
                        h.set(x, y, z, OCHRE)
                    elif big < 2.6 or small < 1.35:
                        h.set(x, y, z, DEEP_TILES)
                    elif big < 3.2 or small < 1.8:
                        h.set(x, y, z, COPPER_CHISELED)
                    elif abs(t) in (6, 8) and 3 <= y <= 9 and y != 6:
                        h.set(x, y, z, GLASS_CYAN if y < 6 else GLASS_BLUE)
                elif s == CUT and 5 <= abs(t) <= 9 and 3 <= y <= 9 and y != 6:
                    h.set(x, y, z, SEA_LANTERN)
    for sx in (-1, 1):
        for sz in (-1, 1):
            for a, b in ((PIPE_A, PIPE_B), (PIPE_B, PIPE_A)):
                px, pz = C + sx * a, C + sz * b
                h.set(px, 0, pz, GRATE)
                for y in range(1, CEIL):
                    h.set(px, y, pz, rod("up"))


def pilasters(h):
    """Pilastres de cuivre aux angles des pans droits, grilles d'aération et ampoules entre eux et l'alcôve."""
    sides = (lambda u: (C + u, C - R), lambda u: (C + R, C + u), lambda u: (C - R, C - u), lambda u: (C - u, C + R))
    for to in sides:
        for u in (-6, 6):
            x, z = to(u)
            for y in range(2, WALL_TOP):
                h.set(x, y, z, COPPER_CHISELED if y in (2, 10) else COPPER_BLOCK if y != 6 else OCHRE)
        for u in (-5, 5):
            x, z = to(u)
            for y in (3, 4):
                h.set(x, y, z, GRATE_OX)
            h.set(x, 8, z, BULB)


def pillars(h):
    """Colonnes : base à gradins, fût de basalte cerclé de lumière, chapiteau de cuivre en encorbellement."""
    for px, pz in ((C - 8, C - 8), (C + 8, C - 8), (C - 8, C + 8), (C + 8, C + 8)):
        for y in range(1, CEIL):
            h.set(px, y, pz, BASALT)
        h.set(px, 1, pz, BLACK_CHISELED)
        h.set(px, 2, pz, COPPER_CHISELED)
        h.set(px, 5, pz, OCHRE)
        h.set(px, 9, pz, OCHRE)
        h.set(px, CEIL - 1, pz, COPPER_CHISELED)
        for (dx, dz), facing in FACING.items():
            back = FACING[(-dx, -dz)]
            h.set(px + dx, 1, pz + dz, stairs("polished_blackstone_brick", back))
            h.set(px + dx, CEIL - 1, pz + dz, stairs("waxed_cut_copper", back, "top"))
        for dx in (-1, 1):
            for dz in (-1, 1):
                h.set(px + dx, 1, pz + dz, BLACK_SLAB)


def ribs(h):
    """Nervures de cuivre au plafond : huit rayons de l'oculus aux murs (dalles hautes sous les caissons)."""
    for k in range(8):
        a = k * math.tau / 8
        for step in range(12, 30):
            r = step / 2
            x, z = C + round(r * math.cos(a)), C + round(r * math.sin(a))
            if in_octagon(x, z) and not is_wall(x, z) and h.get(x, CEIL - 1, z) == mc("air"):
                h.set(x, CEIL - 1, z, COPPER_SLAB_TOP)


def centerpiece(h):
    """Bassin de lumière et socle de cristal ; l'astrolabe flotte au-dessus (maillage client), une chaîne le relie
    à l'oculus par une couronne de cuivre."""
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
    # Rien sous 6 blocs : la vue de l'entrée vers les alcôves passe sous l'astrolabe.
    for y in range(CEIL, CEIL + 4):
        h.set(C, y, C, CHAIN)
    h.set(C, CEIL - 1, C, COPPER_CHISELED_OX)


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
    # Arc de cuivre au-dessus de l'alcôve.
    for u in range(-3, 4):
        x, z = to(u, 1)
        h.set(x, 10, z, COPPER_SLAB_TOP if abs(u) < 3 else COPPER_CHISELED)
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
    # Tables de cartes de part et d'autre, chacune avec son projecteur (la carte holographique est côté client).
    for u in (-2, 2):
        tx, tz = to(u, 2)
        h.set(tx, 2, tz, CARTOGRAPHY)
        h.set(tx, 3, tz, END_ROD)
    lx, lz = to(0, 1)
    h.set(lx, 10, lz, COPPER_CHISELED_OX)
    h.npcs.append({"role": "dungeon_master", "x": x + 0.5, "y": 2.0, "z": z + 0.5, "yaw": yaw})


def class_master(h):
    to, yaw, (x, z) = alcove(h, "east")
    # Quatre vitraux rétroéclairés aux couleurs des classes (gardien, mage, ingénieur, chasseur) ; quatre socles en
    # arc autour du personnage, où flottent les armes des classes (côté client).
    for u, glass, light in ((-3, GLASS_YELLOW, OCHRE), (-1, GLASS_BLUE, PEARL), (1, GLASS_LIME, VERDANT),
                            (3, GLASS_RED, SHROOM)):
        wx, wz = to(u, 0)
        for y in range(3, 9):
            h.set(wx, y, wz, light if y == 5 else glass)
        h.set(wx, 2, wz, BLACK_CHISELED)
        h.set(wx, 9, wz, COPPER_CHISELED)
    for u, v in ((-3, 2), (-2, 3), (2, 3), (3, 2)):
        px, pz = to(u, v)
        h.set(px, 2, pz, BULB)  # socle de cuivre allumé
    for u in (-2, 0, 2):
        wx, wz = to(u, 0)
        for y in range(3, 9):
            h.set(wx, y, wz, GRATE_OX if y != 5 else COPPER_CHISELED)
    h.npcs.append({"role": "class_master", "x": x + 0.5, "y": 2.0, "z": z + 0.5, "yaw": yaw})


def merchant(h):
    to, yaw, (x, z) = alcove(h, "west")
    # Comptoir devant le marchand (dalles de cuivre), marchandises derrière, balance pendue ; la balance à engrenages
    # et les piles de pièces du comptoir sont côté client.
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
    for y in (8, 9):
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
    h.set(C - 2, 5, z, stairs("waxed_cut_copper", "west", "top"))
    h.set(C + 2, 5, z, stairs("waxed_cut_copper", "east", "top"))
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
    diagonals(h)
    pilasters(h)
    pillars(h)
    ribs(h)
    centerpiece(h)
    lights(h)
    dungeon_master(h)
    class_master(h)
    merchant(h)
    entrance(h)
    return h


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
        cells, low = check(h, in_octagon, REACH, MIN_LIGHT)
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
