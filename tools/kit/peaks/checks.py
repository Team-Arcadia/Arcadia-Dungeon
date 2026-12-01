"""Contrôles du kit « peaks » (sur le modèle du sanctum), arrêt à la première faute de chaque pièce.

- portes au contrat : sol plein, ouverture 6 x 5 vide, montants et linteau pleins, sur le bord ;
- traversée à pied de la première sortie à chacune des autres, portes cachées fermées puis ouvertes (les zones
  `collapse` sont de l'air dans la structure, donc franchissables ; aucune ne recouvre une case d'apparition) ;
- étanchéité : l'air accessible ne sort que par les portes (ciel des pièces extérieures fermé par des barrières) ;
- lumière >= 8 sur toute case où l'on se tient ; supports ; fluides ;
- marqueurs : règles de docs/KITS.md, positions accessibles, coffre posé, pas de piège au départ, chez le boss ni au
  repos ; règles du kit : toute pièce side a un `chest`, fragments 1 à 8 aux pièces prévues.
"""
from collections import deque

from .analysis import light_map, opened_state, walk
from .lib import (AIR, CELL, DOOR_HEIGHT, FLOOR, MIN_LIGHT, N4, N6, SIDES, TOWARD, base, is_fluid, is_floor,
                  is_lantern, is_wall_like, no_collision, props)

FRAGMENTS = {1: "hall_of_colossi", 2: "great_shaft", 3: "great_forge", 4: "cloud_ledge", 5: "summit_shrine",
             6: "mine_vein_alcove", 7: "heart_reliquary", 8: "eyrie"}
MARKER_TYPES = {"mob_spawn", "boss_spawn", "chest", "rest_point", "arrow_trap", "spike_trap", "fire_jet", "pit",
                "hidden_door", "lever", "trigger_zone", "wave_trigger", "trap", "fragment", "decor", "collapse"}
TRAP_TYPES = {"arrow_trap", "spike_trap", "fire_jet", "pit", "trap"}
TRAP_KINDS = {"rockfall"}  # pièges de montagne seulement : aucun mécanisme d'horlogerie dans ce kit
VANILLA_GLOW = ("froglight", "shroomlight", "glowstone", "sea_lantern", "stained_glass")
NO_COLLAPSE_ROLES = ("rest", "boss")


class Fault(Exception):
    pass


def require(cond, piece, message):
    if not cond:
        raise Fault(f"{piece.id} : {message}")


def check_doors(p):
    """Sol plein, ouverture vide de 6 x 5, cadre plein autour, sur le bord."""
    for e in p.exits:
        cols = p.door_columns(e["side"], e["cell"])
        fy = e["cell"][1] * CELL + FLOOR
        for x, z in cols:
            require(is_floor(p.get(x, fy, z)), p, f"porte {e} : sol absent en {(x, fy, z)}")
            for y in range(fy + 1, fy + DOOR_HEIGHT + 1):
                require(p.get(x, y, z) == AIR, p, f"porte {e} : ouverture bouchée en {(x, y, z)}")
            require(not no_collision(p.get(x, fy + DOOR_HEIGHT + 1, z)), p, f"porte {e} : linteau absent en {(x, z)}")
        (x0, z0), (x1, z1) = cols[0], cols[-1]
        ux, uz = (1, 0) if e["side"] in ("north", "south") else (0, 1)
        for fx, fz in ((x0 - ux, z0 - uz), (x1 + ux, z1 + uz)):
            for y in range(fy + 1, fy + DOOR_HEIGHT + 1):
                require(not no_collision(p.get(fx, y, fz)), p, f"porte {e} : montant absent en {(fx, y, fz)}")
        cx, _, cz = cols[2][0], 0, cols[2][1]
        side_ok = {"north": cz == 0, "south": cz == p.d - 1, "west": cx == 0, "east": cx == p.w - 1}
        require(side_ok[e["side"]], p, f"sortie {e} hors du bord")


def _box_cells(m):
    if "pos" in m:
        yield tuple(m["pos"])
        return
    lo, hi = m["box"]["min"], m["box"]["max"]
    for x in range(lo[0], hi[0] + 1):
        for y in range(lo[1], hi[1] + 1):
            for z in range(lo[2], hi[2] + 1):
                yield x, y, z


def check_walk(p):
    closed = walk(p, p.blocks)
    require(closed, p, f"première porte bloquée {p.doorway(0)}")
    for i, e in enumerate(p.exits):
        require(p.doorway(i) in closed, p, f"porte {e} inaccessible depuis la première")
    for kind, points in p.points.items():
        for point in points:
            require(tuple(point) in closed, p, f"point {kind} {point} inaccessible")
    opened = walk(p, opened_state(p, True))
    for m in p.markers:
        if m["type"] in ("mob_spawn", "boss_spawn", "rest_point") or (m["type"] == "wave_trigger" and "pos" in m):
            require(tuple(m["pos"]) in opened, p, f"marqueur {m['id']} {m['pos']} hors des cases accessibles")
        if m["type"] in ("chest", "fragment"):
            x, y, z = m["pos"]
            near = any((x + dx, y + dy, z + dz) in opened for dx, dz in N4 + ((0, 0),) for dy in (-1, 0, 1))
            require(near, p, f"{m['type']} {m['id']} hors d'atteinte, porte cachée ouverte")
        if m["type"] == "lever":
            x, y, z = m["pos"]
            near = any((x + dx, yy, z + dz) in closed for dx, dz in N4 + ((0, 0),) for yy in (y - 2, y - 1, y))
            require(near, p, f"levier {m['id']} hors d'atteinte depuis l'entrée")
        if m["type"] == "trigger_zone":
            require(any(c in closed for c in _box_cells(m)), p, f"zone {m['id']} hors d'atteinte depuis l'entrée")
    reserved = {tuple(pt) for pts in p.points.values() for pt in pts}
    reserved |= {tuple(m["pos"]) for m in p.markers if m["type"] in ("mob_spawn", "boss_spawn", "rest_point", "chest",
                                                                       "fragment")}
    for m in p.markers:
        if m["type"] == "collapse":
            cells = set(_box_cells(m))
            hit = reserved & cells
            require(not hit, p, f"éboulement {m['id']} sur une case réservée {sorted(hit)[:3]}")
            require(all(no_collision(p.get(*c)) for c in cells), p, f"éboulement {m['id']} : zone non vide")
    return closed, opened


def check_sealed(p, open_doors):
    """L'air accessible ne quitte la pièce que par l'ouverture des portes."""
    blocks = opened_state(p, open_doors)
    openings = set()
    for e in p.exits:
        fy = e["cell"][1] * CELL + FLOOR
        for x, z in p.door_columns(e["side"], e["cell"]):
            for y in range(fy + 1, fy + DOOR_HEIGHT + 1):
                openings.add((x, y, z))
    start = p.doorway(0)
    seen, queue = {start}, deque([start])
    while queue:
        x, y, z = queue.popleft()
        for dx, dy, dz in N6:
            t = (x + dx, y + dy, z + dz)
            if t in seen:
                continue
            if not p.inside(*t):
                require((x, y, z) in openings, p, f"ouverture sur le vide près de {(x, y, z)}")
                continue
            state = blocks.get(t)
            require(state is not None, p, f"bloc absent (vide) atteint en {t}")
            if no_collision(state):
                seen.add(t)
                queue.append(t)


def check_light(p, closed, opened):
    shut, open_ = light_map(p, p.blocks), light_map(p, opened_state(p, True))
    light = {c: shut.get(c, 0) for c in closed}
    light.update({c: open_.get(c, 0) for c in opened - closed})
    dark = sorted((v, c) for c, v in light.items() if v < MIN_LIGHT)
    require(not dark, p, f"{len(dark)} cases sous {MIN_LIGHT} de lumière, dont {dark[:8]}")
    values = list(light.values())
    return min(values), sum(values) / len(values)


ATTACHED_BELOW = ("candle", "campfire", "lava_cauldron", "anvil", "grindstone")


def check_supports(p):
    """Lanternes, chaînes basses, rails, neige, braseros, enclumes et leviers tiennent sur un bloc."""
    for (x, y, z), state in sorted(p.blocks.items()):
        name, pr = base(state), props(state)
        if is_lantern(name):
            if pr.get("hanging") == "true":
                above = p.get(x, y + 1, z)
                require(base(above) == "chain" or is_floor(above) or is_wall_like(base(above)), p,
                        f"lanterne suspendue dans le vide en {(x, y, z)}")
            else:
                below = p.get(x, y - 1, z)
                require(is_wall_like(base(below)) or is_floor(below), p, f"lanterne posée dans le vide en {(x, y, z)}")
        elif name == "snow" or name == "rail" or name.endswith("_carpet"):
            require(is_floor(p.get(x, y - 1, z)), p, f"{name} sans sol en {(x, y, z)}")
        elif any(t in name for t in ATTACHED_BELOW):
            below = p.get(x, y - 1, z)
            require(below is not None and not no_collision(below) and not is_lantern(base(below)), p,
                    f"{name} sans support en {(x, y, z)}")
        elif name == "lever" and pr.get("face") == "wall":
            dx, dz = TOWARD[pr["facing"]]
            require(is_floor(p.get(x - dx, y, z - dz)), p, f"levier sans mur en {(x, y, z)}")


def check_fluids(p):
    """Une source ne coule nulle part : à côté et dessous, du même fluide ou un bloc plein ; la lave n'est jamais
    à l'air libre. Aucun bloc lumineux vanilla nu (froglight, shroomlight, verre teinté) : la lumière ambrée vient
    des filons du mod."""
    for pos, state in sorted(p.blocks.items()):
        require(not any(t in base(state) for t in VANILLA_GLOW), p, f"bloc lumineux vanilla {base(state)} en {pos}")
    for (x, y, z), state in sorted(p.blocks.items()):
        if not is_fluid(state):
            continue
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0)):
            n = p.get(x + dx, y + dy, z + dz)
            require(n is not None and (base(n) == base(state) or not no_collision(n)), p,
                    f"{base(state)} qui s'écoule en {(x, y, z)} vers {(x + dx, y + dy, z + dz)}")
        if base(state) == "lava":  # jamais de lave ouverte : sous grille ou sous pierre (une poussée n'y mène pas)
            above = p.get(x, y + 1, z)
            require(above is not None and (base(above) == "lava" or not no_collision(above)), p,
                    f"lave à l'air libre en {(x, y, z)}")


def check_markers(p):
    """Règles de docs/KITS.md (le chargement du kit refait la validation complète)."""
    ids = [m["id"] for m in p.markers]
    require(len(ids) == len(set(ids)), p, "identifiants de marqueurs en double")
    by_id = {m["id"]: m for m in p.markers}
    linked = {link for m in p.markers for link in m.get("links", [])}
    for m in p.markers:
        t, params = m["type"], m.get("params", {})
        require(t in MARKER_TYPES, p, f"type inconnu {t}")
        require(len(m["id"]) <= 32 and all(c.isdigit() or c == "_" or "a" <= c <= "z" for c in m["id"]), p,
                f"identifiant {m['id']}")
        for pt in ([m["pos"]] if "pos" in m else [m["box"]["min"], m["box"]["max"]]):
            require(p.inside(*pt), p, f"{m['id']} hors de la pièce")
        for link in m.get("links", []):
            require(link in by_id and link != m["id"], p, f"{m['id']} : lien {link} absent")
        if t in ("lever", "trigger_zone"):
            require(m.get("links"), p, f"{t} {m['id']} sans lien")
        if t == "wave_trigger":
            trig = params.get("trigger", "linked")
            require(trig != "linked" or m["id"] in linked, p, f"vague {m['id']} jamais déclenchée")
            total = sum(e["count"] for e in params.get("entries", []))
            require(0 < total <= 40, p, f"vague {m['id']} : {total} mobs")
            for e in params.get("entries", []):
                require(e["entity"].startswith("arcadia_dungeon:peaks_"), p, f"vague {m['id']} : ennemi {e['entity']}")
        if t == "chest":
            require("loot" in params or "loot_table" in params or "items" in params, p, f"coffre {m['id']} sans butin")
            require(base(p.get(*m["pos"])) == "chest", p, f"coffre {m['id']} sans bloc de coffre")
        if t in TRAP_TYPES:
            require(p.kind not in ("start", "boss") and p.role not in ("rest", "boss"), p,
                    f"piège {m['id']} dans une pièce sans piège")
        if t == "trap":
            require(params.get("kind") in TRAP_KINDS, p, f"piège {m['id']} : kind")
            if params.get("trigger") in ("linked", "lever"):
                require(m["id"] in linked, p, f"piège {m['id']} jamais déclenché")
        if t == "boss_spawn":
            require(p.kind == "boss", p, "boss_spawn hors de la salle du boss")
        if t in ("hidden_door", "pit", "collapse"):
            lo, hi = m["box"]["min"], m["box"]["max"]
            volume = (hi[0] - lo[0] + 1) * (hi[1] - lo[1] + 1) * (hi[2] - lo[2] + 1)
            require(volume <= 1024, p, f"{m['id']} trop grand ({volume})")
        if t == "collapse":
            require(p.role not in NO_COLLAPSE_ROLES and p.kind not in ("start", "boss"), p,
                    f"éboulement {m['id']} dans une pièce de repos, de départ ou de boss")
            require(5 <= params.get("clear_seconds", 30) <= 120, p, f"éboulement {m['id']} : clear_seconds")
        if t == "hidden_door":
            require(all(not no_collision(p.get(*c)) for c in _box_cells(m)), p, f"{m['id']} : bloc vide dans la porte")
            require(m["id"] in linked, p, f"porte cachée {m['id']} : ni levier ni zone")
        if t == "fragment":
            require(no_collision(p.get(*m["pos"])), p, f"fragment {m['id']} dans un bloc")
            require(m.get("facing") in SIDES, p, f"fragment {m['id']} : orientation")
        if t == "decor":
            require(params.get("kind") in ("chain", "banner", "embers", "mist", "vein"), p, f"decor {m['id']} : kind")
            if params.get("kind") in ("chain", "banner"):
                require("pos" in m and no_collision(p.get(*m["pos"])), p, f"decor {m['id']} dans un bloc")
                x, y, z = m["pos"]
                for k in range(1, params.get("length", 6)):
                    require(p.inside(x, y - k, z), p, f"decor {m['id']} : pend hors de la pièce")
        if t == "rest_point":
            require(p.role == "rest", p, f"rest_point {m['id']} hors d'une pièce de repos")
    for m in p.markers:
        if m["type"] == "mob_spawn":
            require(m["id"] in linked, p, f"mob_spawn {m['id']} lié à aucune vague")


def check_kit(pieces):
    """Règles d'ensemble : départ, antichambre, boss, side, repos, fragments, culs-de-sac."""
    kinds = [p.kind for p in pieces]
    for k in ("start", "antechamber", "boss"):
        assert k in kinds, f"kit sans pièce {k}"
    ids = [p.id for p in pieces]
    assert len(ids) == len(set(ids)), "identifiants de pièces en double"
    seen_fragments = {}
    for p in pieces:
        types = [m["type"] for m in p.markers]
        if p.kind == "antechamber":
            require(len(p.exits) == 2, p, "une antichambre a deux sorties")
        if p.kind in ("boss", "dead_end"):
            require(len(p.exits) == 1, p, "une sortie seulement")
        if p.kind == "start":
            require(p.points.get("player_spawns"), p, "départ sans player_spawns")
        if p.kind == "boss":
            require("boss_spawn" in types, p, "salle du boss sans boss_spawn")
            require(any(m["type"] == "chest" and m.get("params", {}).get("style") == "boss" for m in p.markers), p,
                    "salle du boss sans coffre de boss")
        if p.role == "rest" and p.kind != "start":
            require("rest_point" in types, p, "pièce de repos sans rest_point")
        if p.slot == "side":
            require(len(p.exits) == 1, p, "une pièce side a une seule sortie")
            require("chest" in types, p, "pièce side sans coffre (un fragment seul ne récompense qu'une fois)")
        for m in p.markers:
            if m["type"] == "fragment":
                n = int(m["params"]["fragment"].rsplit("_", 1)[1])
                require(n not in seen_fragments, p, f"fragment {n} déjà dans {seen_fragments.get(n)}")
                seen_fragments[n] = p.id
                require(FRAGMENTS.get(n) == p.id, p, f"fragment {n} attendu dans {FRAGMENTS.get(n)}")
    assert sorted(seen_fragments) == list(range(1, 9)), f"fragments posés : {sorted(seen_fragments)}"
    fallen = [p for p in pieces if any(m["type"] == "collapse" for m in p.markers)]
    assert len(fallen) >= 8, f"éboulements dans {len(fallen)} pièces seulement"
    for act in ("galleries", "heart"):
        assert any(p.act == act and p.slot == "signature" for p in fallen), f"signature {act} sans éboulement"
    assert sum(1 for p in fallen if p.act == "ascent") >= 2, "moins de 2 pièces de l'Ascension avec éboulement"
    assert any(p.kind == "dead_end" and p.size == (1, 1, 1) and p.max_count == 0 for p in pieces), \
        "il faut un cul-de-sac 1 x 1 x 1 illimité"


def check(p):
    """Tous les contrôles d'une pièce ; rend (lumière min, lumière moyenne)."""
    check_doors(p)
    check_supports(p)
    check_fluids(p)
    check_markers(p)
    check_sealed(p, open_doors=False)
    check_sealed(p, open_doors=True)
    closed, opened = check_walk(p)
    return check_light(p, closed, opened)
