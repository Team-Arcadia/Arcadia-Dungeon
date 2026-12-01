"""Acte 5, signature : l'arène du sommet (`summit_arena`, 3 x 2 x 3, 48 x 32 x 48, salle du boss).

Arène à ciel ouvert : disque de pierre gravé plat sur 37 blocs de diamètre (cercles concentriques, rayons, filets de
cuivre, filons ambrés au ras du sol ; l'anneau des piliers du boss à 5,5 blocs du centre est marqué au sol), cercle
de dix monolithes gravés de 12 à 16 blocs (deux rompus, deux penchés), gradin enneigé, rochers du sommet en terrasses
de deux blocs (jamais praticables) et quatre pics aux angles ; entrée sous une arche trapue monumentale au sud, dans
l'axe du trône au nord : estrade, chevalier colossal, pylônes à bannières géantes, coffre du boss à ses pieds ;
grands braseros de lave sur les terrasses des diagonales. Bords : barrières au bord de la pièce, rien ne tombe.
"""
import math

from .ascent_lib import big_brazier, monolith, roughen, snow_cover
from .lib import *  # noqa: F401,F403
from .lib import _mix

C = 23.5
FLAT = 19.0
GRADIN = 21.5
PEAKS = ((1, 1), (46, 1), (1, 46), (46, 46))
MONOLITHS = ((0, 15, 0, False), (30, 13, 5, False), (60, 14, 0, False), (120, 14, 0, False),
             (150, 9, 0, True), (180, 16, 0, False), (210, 13, 0, False), (240, 12, 5, False),
             (300, 15, 0, False), (330, 9, 0, True))


def _r(x, z):
    return math.hypot(x - C, z - C)


def _odd(v):
    v = int(v)
    return v if v % 2 else v + 1


def terrain(p, x, z):
    """Hauteur du sol (y du bloc du dessus) : disque plat, gradin, puis terrasses de rocher et pics (pas de 2)."""
    r = _r(x, z)
    if r < GRADIN:
        return FLOOR
    if r < 23.2:
        return FLOOR + 1
    h = FLOOR + 3 + (r - 23.2) * 1.1 + p.noise(x, 0, z, 4, 51) * 4
    for px, pz in PEAKS:
        d = math.hypot(x - px, z - pz)
        h = max(h, 31 - 2.6 * d + p.noise(x, 1, z, 3, 53) * 3)
    if x in (1, 46) or z in (1, 46):
        h = max(h, FLOOR + 3)
    return min(_odd(h), p.h - 3)


def summit_arena(piece):
    p = piece
    p.solid()
    tops = {}
    for x in range(1, 47):
        for z in range(1, 47):
            t = terrain(p, x, z)
            tops[(x, z)] = t
            for y in range(t + 1, p.h - 1):
                p.set(x, y, z, AIR)
            p.set(x, p.h - 1, z, BARRIER)
    p.open_sky = True
    for x in range(48):  # bord de la pièce : barrières au-dessus du rocher voisin (vue dégagée, rien ne tombe)
        for z in range(48):
            if 0 < x < 47 and 0 < z < 47:
                continue
            nx, nz = min(max(x, 1), 46), min(max(z, 1), 46)
            for y in range(tops[(nx, nz)] + 1, p.h):
                p.set(x, y, z, BARRIER)
    _floor(p)
    p.skin(skin_rock)
    p.exit("south", (1, 0, 2), depth=2)
    roughen(p, (1, FLOOR + 3, 1, 46, p.h - 3, 46), FLOOR + 3, passes=1, salt=55, thr=0.62)
    p.skin(skin_rock)
    _arch(p)
    _throne(p)
    for i, (deg, h, lean, broken) in enumerate(MONOLITHS):
        a = math.radians(deg)
        mx, mz = C + 21 * math.cos(a), C + 21 * math.sin(a)
        dx, dz = C - mx, C - mz
        facing = ("east" if dx > 0 else "west") if abs(dx) > abs(dz) else ("south" if dz > 0 else "north")
        monolith(p, int(round(mx)), int(round(mz)), h, facing, broken=broken, lean=lean, salt=i)
        if broken:  # éclats du sommet tombés vers l'extérieur
            ox, oz = int(round(mx - dx / 7)), int(round(mz - dz / 7))
            for k, (ax, az) in enumerate(((0, 0), (1, 0), (0, 1))):
                if _r(ox + ax, oz + az) > FLAT + 0.5 and p.get(ox + ax, FLOOR + 1, oz + az) == AIR:
                    p.set(ox + ax, FLOOR + 1, oz + az, BASALT_POL if k else TUFF_BRICKS_CHISELED)
    for i, (deg, x, z) in enumerate(((45, 41, 41), (135, 6, 41), (225, 6, 6), (315, 41, 6))):
        a = math.radians(deg)
        bx, bz = int(round(C + 24.5 * math.cos(a))), int(round(C + 24.5 * math.sin(a)))
        base_y = max(tops[(bx + dx, bz + dz)] for dx in (-1, 0, 1) for dz in (-1, 0, 1))
        for dx in (-2, -1, 0, 1, 2):
            for dz in (-2, -1, 0, 1, 2):
                for y in range(FLOOR + 1, base_y + 1):
                    p.set(bx + dx, y, bz + dz, TUFF_BRICKS if abs(dx) < 2 and abs(dz) < 2 else rock(p, bx, y, bz))
                for y in range(base_y + 1, p.h - 1):
                    if abs(dx) < 2 and abs(dz) < 2:
                        p.set(bx + dx, y, bz + dz, AIR)
        big_brazier(p, bx, base_y + 1, bz, height=3)
        zone_decor(p, f"brazier_embers_{i}", "embers", (bx - 1, base_y + 5, bz - 1), (bx + 1, base_y + 12, bz + 1),
                   1.2)
    snow_cover(p, (1, FLOOR + 2, 1, 46, p.h - 2, 46), chance=0.7, salt=57, blocks=0.4)
    for x in range(1, 47):  # neige soufflée sur le gradin, jamais sur le disque
        for z in range(1, 47):
            r = _r(x, z)
            if 19 <= x <= 28 and z >= 38:
                continue
            if GRADIN <= r < 23.2 and p.get(x, FLOOR + 2, z) == AIR and is_floor(p.get(x, FLOOR + 1, z)) \
                    and _mix(p.seed, x, z, 59) < 0.55:
                p.set(x, FLOOR + 2, z, SNOW_LAYER)
            elif FLAT + 0.6 <= r < GRADIN and p.get(x, FLOOR + 1, z) == AIR and _mix(p.seed, x, z, 61) < 0.25:
                p.set(x, FLOOR + 1, z, SNOW_LAYER)
    p.marker("boss", "boss_spawn", pos=(24, FLOOR + 1, 24))
    for i, (lo, hi) in enumerate((((1, FLOOR + 1, 1), (6, FLOOR + 5, 38)), ((41, FLOOR + 1, 1), (46, FLOOR + 5, 38)),
                                  ((7, FLOOR + 1, 1), (40, FLOOR + 5, 5)))):  # brume rasante sur les bords
        zone_decor(p, f"arena_mist_{i}", "mist", lo, hi, 2.5)
    for i, (lo, hi) in enumerate((((1, FLOOR + 9, 1), (4, FLOOR + 14, 46)), ((43, FLOOR + 9, 1), (46, FLOOR + 14, 46)),
                                  ((5, FLOOR + 9, 1), (42, FLOOR + 14, 3)))):  # nuées hautes, hors du cercle
        zone_decor(p, f"peak_mist_{i}", "mist", lo, hi, 2.0)
    return p


def _floor(p):
    """Disque gravé : sceau de bronze au centre, anneau des piliers (r 5,5) marqué, cercles de cuivre et de tuf
    ciselé, huit rayons, filons ambrés au ras du sol ; gradin de dalles."""
    for x in range(1, 47):
        for z in range(1, 47):
            r = _r(x, z)
            if r >= 23.2:
                continue
            a = (math.degrees(math.atan2(z - C, x - C)) + 360) % 360
            spoke = min(abs(a - k * 45) for k in range(9)) * math.pi / 180 * r < 0.75
            n = _mix(p.seed, x, z, 63)
            if r >= GRADIN:
                st = TUFF_BRICKS if n < 0.7 else COBBLED
                y = FLOOR + 1
                p.set(x, y, z, st)
                p.set(x, FLOOR, z, TUFF_BRICKS)
                continue
            if r < 1.6:
                st = BRONZE_BLOCK
            elif r < 2.6:
                st = BRONZE_CHISELED
            elif r < 3.4:
                st = CU_OXIDIZED
            elif 5.0 <= r < 6.0:
                st = AMBER if spoke else TUFF_BRICKS_CHISELED
            elif 9.2 <= r < 9.9:
                st = AMBER_DENSE if min(abs(a - k * 22.5) for k in range(17)) * math.pi / 180 * r < 0.6 else BRONZE
            elif 13.6 <= r < 14.6:
                st = AMBER if min(abs(a - k * 22.5 - 11.25) for k in range(-1, 17)) * math.pi / 180 * r < 0.6 else (
                    TUFF_BRICKS_CHISELED)
            elif 17.4 <= r < 18.2:
                st = AMBER_DENSE if min(abs(a - k * 15 - 7.5) for k in range(-1, 25)) * math.pi / 180 * r < 0.6 else (
                    CU_OXIDIZED)
            elif 18.2 <= r < FLAT:
                st = TUFF_BRICKS_CHISELED
            elif r >= FLAT:
                st = TUFF_BRICKS if n < 0.6 else (DEEP_TILES if n < 0.85 else DEEP_TILES_CRACKED)
            elif spoke and r > 3.4:
                st = TUFF_BRICKS
            else:
                st = TUFF_POL if n < 0.72 else (DEEP_TILES if n < 0.9 else TUFF)
            p.set(x, FLOOR, z, st)
    for i, deg in enumerate((22.5, 112.5, 202.5, 292.5)):  # filons ambrés : fêlures lumineuses au ras du sol
        a = math.radians(deg)
        r = 7.0
        wobble = 0.0
        while r < 17.0:
            wobble += (_mix(p.seed, i, int(r * 4), 65) - 0.5) * 0.25
            x, z = int(round(C + r * math.cos(a + wobble / r * 4))), int(round(C + r * math.sin(a + wobble / r * 4)))
            if 9.2 > _r(x, z) or _r(x, z) >= 9.9:
                p.set(x, FLOOR, z, AMBER_DENSE if _mix(p.seed, x, z, 67) < 0.3 else AMBER)
            r += 0.5


def _arch(p):
    """Arche trapue monumentale de l'entrée : piles de maçonnerie, passage de 8 sur 8, linteau à clés de bronze,
    corniche, braseros et bannières sur la face nord."""
    for x in range(14, 34):
        for z in range(40, 47):
            passage = 20 <= x <= 27
            for y in range(FLOOR, FLOOR + 15):
                if passage and FLOOR < y <= FLOOR + 8:
                    p.set(x, y, z, AIR)
                    continue
                if passage and y == FLOOR:
                    p.set(x, y, z, TUFF_BRICKS_CHISELED if x in (20, 27) else (BRONZE if (x + z) % 3 == 0 else
                                                                               TUFF_POL))
                    continue
                edge = x in (14, 33) or z in (40, 46)
                if y >= FLOOR + 13:
                    st = TUFF_BRICKS_CHISELED if y == FLOOR + 13 else TUFF_POL
                elif passage:
                    st = BRONZE_CHISELED if x in (23, 24) and y == FLOOR + 9 else (
                        TUFF_BRICKS_CHISELED if y == FLOOR + 9 else TUFF_BRICKS)
                elif x in (19, 28):
                    st = BASALT_POL if (y - FLOOR) % 4 else TUFF_BRICKS_CHISELED
                else:
                    st = (TUFF_BRICKS_CHISELED if (y - FLOOR) % 6 == 0 else masonry(p, x, y, z)) if edge else \
                        TUFF_BRICKS
                p.set(x, y, z, st)
        for z in (39, 47):
            if p.get(x, FLOOR + 14, z) == AIR:
                p.set(x, FLOOR + 14, z, stairs("tuff_brick", "south" if z == 39 else "north", "top"))
    for z in range(40, 47):  # corbeaux du passage
        p.set(20, FLOOR + 8, z, stairs("tuff_brick", "west", "top"))
        p.set(27, FLOOR + 8, z, stairs("tuff_brick", "east", "top"))
    for x, inward in ((19, 1), (28, -1)):  # parois du passage : arcature aveugle, frise de bronze, lampes ambrées
        for z in range(40, 47):
            for y in range(FLOOR + 1, FLOOR + 8):
                if z in (40, 43, 46):
                    st = BASALT_POL if (y - FLOOR) % 3 else TUFF_BRICKS_CHISELED
                elif y == FLOOR + 1:
                    st = TUFF_POL
                elif y == FLOOR + 6:
                    st = CU_CHISELED_OX if z % 2 else BRONZE_CHISELED
                elif y == FLOOR + 5:
                    st = stairs("tuff_brick", "east" if inward > 0 else "west", "top")
                else:
                    st = DEEP_TILES if (y + z) % 2 else TUFF_BRICKS
                p.set(x, y, z, st)
            p.set(x + inward, FLOOR + 7, z, stairs("tuff_brick", "west" if inward > 0 else "east", "top"))
        for z in (41, 45):
            niche_lamp(p, x, FLOOR + 3, z, (inward, 0))
            niche_lamp(p, x, FLOOR + 3, z + 1, (inward, 0))
        for i, z in enumerate((42, 44)):
            banner_decor(p, f"passage_banner_{x}_{i}", x + inward, FLOOR + 6, z, "east" if inward > 0 else "west",
                         length=3, variant=3 + i)
    for x in range(14, 34):  # face sud (bord de la pièce) : maçonnerie autour de la porte
        for y in range(FLOOR, FLOOR + 15):
            if not (21 <= x <= 26 and FLOOR < y <= FLOOR + 5):
                p.set(x, y, 47, TUFF_BRICKS if p.get(x, y, 47) != AIR else AIR)
    for x in (16, 31):
        p.set(x, FLOOR + 15, 43, BRONZE_CHISELED)
        p.set(x, FLOOR + 16, 43, campfire())
    for i, x in enumerate((17, 30)):
        banner_decor(p, f"arch_banner_{i}", x, FLOOR + 12, 39, "north", length=8, variant=3, scale=1.5)
    for x in (18, 29):
        p.set(x, FLOOR + 1, 39, TUFF_BRICKS_CHISELED)
        p.set(x, FLOOR + 2, 39, LANTERN_STAND)
    for z in range(16, 40):  # allée de l'axe, de l'arche au disque
        for x in range(22, 26):
            r = _r(x, z)
            if 6.0 <= r < FLAT and not (9.2 <= r < 9.9 or 13.6 <= r < 14.6):
                p.set(x, FLOOR, z, CU_OXIDIZED if x in (22, 25) else TUFF_BRICKS_CHISELED)


def _throne(p):
    """Trône du champion au nord, dans l'axe : estrade à trois degrés, chevalier colossal, pylônes et bannières
    géantes, braseros ; coffre du boss au pied de l'estrade."""
    for x in range(15, 33):
        for z in range(1, 11):
            lv = 1 if z >= 9 else (2 if z >= 7 else 3)
            if (x in (15, 32)) and lv > 1:
                lv -= 1
            for y in range(FLOOR + 1, FLOOR + lv + 1):
                front = (z in (9, 7) and y == FLOOR + lv)
                p.set(x, y, z, stairs("tuff_brick", "north") if front and 16 <= x <= 31 else (
                    TUFF_BRICKS_CHISELED if y == FLOOR + lv and (x + z) % 4 == 0 else TUFF_BRICKS))
            for y in range(FLOOR + lv + 1, p.h - 1):
                if p.get(x, y, z) is not None and (x, y, z) in p.filler:
                    p.set(x, y, z, AIR)
            p.set(x, p.h - 1, z, BARRIER)
    statue(p, 24, FLOOR + 4, 4, "south", colossal=True)
    for x0 in (16, 30):
        pillar(p, x0, 2, 2, FLOOR + 4, FLOOR + 22, band=4)
        p.set(x0, FLOOR + 23, 2, BRONZE_CHISELED)
        p.set(x0 + 1, FLOOR + 23, 3, BRONZE_CHISELED)
        p.set(x0, FLOOR + 23, 3, campfire())
        banner_decor(p, f"throne_banner_{x0}", x0 if x0 < 20 else x0 + 1, FLOOR + 21, 4, "south", length=12,
                     variant=0, scale=2.0)
        p.set(x0 if x0 < 20 else x0 + 1, FLOOR + 22, 4, CU_CHISELED_OX)
    for x in (17, 30):
        brazier(p, x, FLOOR + 4, 6)
    p.set(24, FLOOR + 1, 9, TUFF_BRICKS_CHISELED)
    chest(p, "boss_chest", 24, FLOOR + 2, 9, "south", style="boss")
    for x in (21, 27):
        p.set(x, FLOOR + 2, 9, LANTERN_STAND)
