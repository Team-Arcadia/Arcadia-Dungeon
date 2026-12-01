"""Analyse d'une pièce (marche, lumière) et finitions communes : lumière complétée, élagage, liaisons des murets."""
from collections import deque

from .lib import (AIR, AMBER, AMBER_DENSE, LANTERN, LANTERN_STAND, MIN_LIGHT, N4, N6, base, emission, full_cube,
                  is_floor, is_wall_like, mc, no_collision, opaque, wall)


def opened_state(p, open_doors=True):
    """Blocs de la pièce, portes cachées ouvertes si demandé."""
    if not open_doors:
        return p.blocks
    blocks = dict(p.blocks)
    for m in p.markers:
        if m["type"] == "hidden_door":
            lo, hi = m["box"]["min"], m["box"]["max"]
            for x in range(lo[0], hi[0] + 1):
                for y in range(lo[1], hi[1] + 1):
                    for z in range(lo[2], hi[2] + 1):
                        blocks[(x, y, z)] = AIR
    return blocks


def walk(p, blocks, start=None):
    """Cases (pieds) atteintes à pied depuis la première sortie : hauteur 2, marche d'un bloc, place pour sauter."""
    def at(x, y, z):
        return blocks.get((x, y, z))

    def free(x, y, z):
        if not p.inside(x, y, z):
            return False
        s = at(x, y, z)
        return no_collision(s) and base(s) != "lava"

    def standable(x, y, z):
        return (free(x, y, z) and free(x, y + 1, z) and base(at(x, y + 1, z)) != "water"
                and p.inside(x, y - 1, z) and is_floor(at(x, y - 1, z)) and base(at(x, y, z)) != "cobweb")

    start = start or p.doorway(0)
    if not standable(*start):
        return set()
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


def light_map(p, blocks):
    """Lumière de bloc propagée dans la pièce seule (marches et dalles comptées opaques)."""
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
            for dx, dy, dz in N6:
                t = (x + dx, y + dy, z + dz)
                if not p.inside(*t) or opaque(blocks.get(t)):
                    continue
                if level.get(t, 0) < current - 1:
                    level[t] = current - 1
                    buckets[current - 1].append(t)
    return level


def _propagate(p, blocks, level, pos, value):
    level[pos] = max(level.get(pos, 0), value)
    queue = deque([pos])
    while queue:
        x, y, z = queue.popleft()
        cur = level[(x, y, z)]
        if cur <= 1:
            continue
        for dx, dy, dz in N6:
            t = (x + dx, y + dy, z + dz)
            if not p.inside(*t) or opaque(blocks.get(t)):
                continue
            if level.get(t, 0) < cur - 1:
                level[t] = cur - 1
                queue.append(t)


def _replaceable(p, blocks, pos):
    state = blocks.get(pos)
    return (state is not None and full_cube(state) and pos not in p.protected and emission(state) == 0
            and base(state) not in ("chest", "barrel"))


def _interior(p, pos, reach=1):
    """Hors de la coque de bord et à `reach` cases des portes au moins : on y loge une source sans toucher aux
    ouvertures."""
    x, y, z = pos
    return 1 <= x <= p.w - 2 and 1 <= z <= p.d - 2 and 0 < y < p.h - 1 and not p.near_door(x, z, reach)


def _plinth_vein(p, blocks, cell):
    """Filon en plinthe : nœud de filon dense pris dans la paroi brute (jamais dans une statue ni un pilier) au
    ras du sol ou à hauteur de main, prolongé d'un éclat en diagonale quand la paroi continue : une fêlure, pas
    un carré."""
    x, y, z = cell
    for dy in (0, 1):
        for dx, dz in N4:
            face = (x + dx, y + dy, z + dz)
            if face in p.filler and _interior(p, face, 0) and _replaceable(p, blocks, face):
                found = [(face, AMBER_DENSE)]
                for side in (1, -1):  # le long du mur, un cran plus haut
                    more = (face[0] + dz * side, face[1] + 1, face[2] + dx * side)
                    front = (more[0] - dx, more[1], more[2] - dz)
                    if (more in p.filler and _interior(p, more, 0) and _replaceable(p, blocks, more)
                            and no_collision(blocks.get(front))):
                        found.append((more, AMBER))
                        break
                return found, face
    return None, None


def _ceiling_lamp(p, blocks, cell):
    """Lanterne pendue sous la voûte (jamais dans le passage) : juste sous un plafond bas, au bout d'une chaîne
    sous un plafond haut (lanterne à 4 blocs au-dessus des pieds)."""
    x, y, z = cell
    if not _interior(p, cell):
        return None, None
    for dy in range(3, 13):
        pos = (x, y + dy, z)
        if not p.inside(*pos):
            return None, None
        if not no_collision(blocks.get(pos)):
            if not full_cube(blocks.get(pos)) or base(blocks.get(pos)) == "barrier":
                return None, None
            lamp = (x, y + min(dy - 1, 4), z)
            chain = [((x, yy, z), mc("chain", axis="y", waterlogged="false")) for yy in range(lamp[1] + 1, y + dy)]
            return chain + [(lamp, LANTERN)], lamp
    return None, None


def _pedestal(p, blocks, cell):
    """Lanterne sur piédestal (muret coiffé, on ne le gravit pas) au bord du passage : case voisine adossée à une
    paroi ou à un muret, loin des portes et des marqueurs."""
    x, y, z = cell
    taken = set()
    for m in p.markers:
        if "pos" in m:
            taken.add(tuple(m["pos"]))
        elif "box" in m and m.get("type") in ("mob_spawn", "chest", "fragment", "rest_point"):
            lo, hi = m["box"]["min"], m["box"]["max"]
            taken |= {(a, b, c) for a in range(lo[0], hi[0] + 1) for b in range(lo[1], hi[1] + 1)
                      for c in range(lo[2], hi[2] + 1)}
    best = None
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            pos = (x + dx, y, z + dz)
            if (dx, dz) == (0, 0) or not _interior(p, pos, 2) or pos in taken:
                continue
            if not (blocks.get(pos) == AIR and blocks.get((pos[0], y + 1, pos[2])) == AIR
                    and full_cube(blocks.get((pos[0], y - 1, pos[2])))):
                continue
            backs = sum(1 for a, c in N4 if not no_collision(blocks.get((pos[0] + a, y, pos[2] + c))))
            if backs and (best is None or backs > best[0]):
                best = (backs, pos)
    if best is None:
        return None, None
    px, py, pz = best[1]
    lamp = (px, py + 1, pz)
    return [((px, py, pz), wall("polished_tuff")), (lamp, LANTERN_STAND)], lamp


def _lamp_spot(p, blocks, cell):
    """Source à ajouter pour une case trop sombre, intégrée au décor : filon en plinthe dans la paroi voisine,
    sinon lanterne pendue sous la voûte ou sur piédestal, sinon (pièce ouverte) une dalle de roche à filon prise
    dans le sol, jamais un cube lumineux posé."""
    for near in [cell] + [(cell[0] + dx, cell[1], cell[2] + dz) for dx, dz in N4]:
        found, src = _plinth_vein(p, blocks, near)
        if found:
            return found, src
    found, src = _ceiling_lamp(p, blocks, cell)
    if found:
        return found, src
    found, src = _pedestal(p, blocks, cell)
    if found:
        return found, src
    x, y, z = cell
    below = (x, y - 1, z)
    if _replaceable(p, blocks, below):
        return [(below, AMBER_DENSE)], below
    st = blocks.get(below)
    if st and base(st).endswith("_stairs") and "half=bottom" in st and below not in p.protected:
        return [(below, AMBER_DENSE)], below  # une marche devient un bloc de roche à filon de même hauteur
    for dy in range(2, 7):
        pos = (x, y + dy, z)
        if not no_collision(blocks.get(pos)):
            if _replaceable(p, blocks, pos):
                return [(pos, AMBER_DENSE)], pos
            break
    near = sorted(((abs(dx) + abs(dy) + abs(dz), (x + dx, y + dy, z + dz)) for dx in range(-3, 4)
                   for dy in range(-3, 4) for dz in range(-3, 4)))
    for _, pos in near:
        if _replaceable(p, blocks, pos) and any(not opaque(blocks.get((pos[0] + a, pos[1] + b, pos[2] + c)))
                                                and p.inside(pos[0] + a, pos[1] + b, pos[2] + c) for a, b, c in N6):
            return [(pos, AMBER_DENSE)], pos
    return None, None


def _reserved(p):
    """Cases à ne jamais occuper : points des marqueurs, chute des chaînes et bannières de décor."""
    out = set()
    for m in p.markers:
        if "pos" not in m:
            continue
        x, y, z = m["pos"]
        out.add((x, y, z))
        params = m.get("params") or {}
        if m.get("type") == "decor" and params.get("kind") in ("chain", "banner"):
            out |= {(x, y - k, z) for k in range(int(params.get("length", 1)) + 2)}
    return out


def _complete(p, blocks, cells, shared):
    reserved = _reserved(p)
    level = light_map(p, blocks)
    dark = {c for c in cells if level.get(c, 0) < MIN_LIGHT}
    skipped = set()
    while dark - skipped:
        cell = min(dark - skipped, key=lambda c: (level.get(c, 0), c))
        found, source = _lamp_spot(p, blocks, cell)
        if found is not None and any(spot in reserved for spot, _ in found):
            found = None
        if found is None:
            skipped.add(cell)
            continue
        for spot, lamp in found:
            p.set(*spot, lamp)
            if not shared:
                blocks[spot] = lamp
            if opaque(lamp):
                level.pop(spot, None)
        _propagate(p, blocks, level, source, max(emission(lamp) for _, lamp in found))
        dark = {c for c in dark if level.get(c, 0) < MIN_LIGHT}


def auto_light(p):
    """Complète l'éclairage : sous chaque case encore sous 8, un filon dans la paroi voisine, une lanterne pendue ou
    sur piédestal, en dernier recours une dalle de roche à filon dans le sol, portes cachées fermées puis ouvertes. À appeler après le décor : il ne fait que combler."""
    closed = walk(p, p.blocks)
    _complete(p, p.blocks, closed, True)
    opened_blocks = opened_state(p, True)
    opened = walk(p, opened_blocks) - closed
    if opened:
        _complete(p, opened_blocks, opened, False)


def prune(p):
    """Retire le remplissage de roche qui ne touche (26 voisins) aucun bloc non plein : seule la peau reste."""
    keep = set()
    for (x, y, z), state in p.blocks.items():
        if not full_cube(state):
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    for dz in (-1, 0, 1):
                        keep.add((x + dx, y + dy, z + dz))
    for pos in sorted(p.filler):
        if pos not in keep:
            del p.blocks[pos]
    p.filler &= keep


def connect(p):
    """Liaisons des murets, vitres et barreaux (comme le jeu à la pose)."""
    dirs = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
    for (x, y, z), state in sorted(p.blocks.items()):
        name = base(state)
        is_wall, pane = is_wall_like(name), name.endswith("_pane") or name == "iron_bars"
        if not is_wall and not pane:
            continue
        links = {}
        for side, (dx, dz) in dirs.items():
            other = p.get(x + dx, y, z + dz)
            oname = base(other)
            joined = other is not None and (oname == name or (is_wall and is_wall_like(oname)) or opaque(other)
                                            or (pane and oname is not None and (oname.endswith("_pane")
                                                                                 or oname == "iron_bars"
                                                                                 or "glass" in oname)))
            links[side] = joined
        if is_wall:
            above = p.get(x, y + 1, z)
            straight = (links["north"] and links["south"] and not links["east"] and not links["west"]) or \
                       (links["east"] and links["west"] and not links["north"] and not links["south"])
            up = not straight or (above is not None and not no_collision(above))
            p.blocks[(x, y, z)] = mc(name, up=str(up).lower(), waterlogged="false",
                                     **{s: ("low" if j else "none") for s, j in links.items()})
        else:
            p.blocks[(x, y, z)] = mc(name, waterlogged="false", **{s: str(j).lower() for s, j in links.items()})


def finish(p, light=True):
    """Fin de pièce : lumière complétée, élagage du remplissage, liaisons des murets. Rend la pièce."""
    if light:
        auto_light(p)
    prune(p)
    connect(p)
    return p
