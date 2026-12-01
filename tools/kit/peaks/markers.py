"""Aides pour les marqueurs typés du kit (docs/KITS.md, docs/EDITEUR.md, docs/PIEGES.md). Réexporté par `lib`."""
from .lib import *  # noqa: F401,F403
from .lib import _mix  # noqa: F401


def spawn(p, mid, x, y, z, group=None, weight=1):
    """Point d'apparition `mob_spawn` (pieds en (x, y, z))."""
    params = {}
    if group:
        params["group"] = group
    if weight > 1:
        params["weight"] = weight
    p.marker(mid, "mob_spawn", pos=(x, y, z), params=params or None)


def wave(p, mid, pos=None, box=None, entries=(), links=None, trigger="linked", **params):
    """Vague `wave_trigger` : `entries` [(ennemi court ou id, nombre, niveau)] ; `trigger` linked/room/lever/cleared."""
    full = {"entries": [{"entity": e if ":" in e else ENEMIES[e], "count": c, "level": lv} for e, c, lv in entries]}
    if trigger != "linked":
        full["trigger"] = trigger
    full.update(params)
    p.marker(mid, "wave_trigger", pos=pos, box=box, params=full, links=links)


def zone(p, mid, lo, hi, links, once=True):
    """Zone de déclenchement `trigger_zone` (pieds dans la boîte)."""
    p.marker(mid, "trigger_zone", box=(lo, hi), params=None if once else {"once": False}, links=links)


def chest(p, mid, x, y, z, facing, style=None, loot=LOOT):
    """Coffre du donjon : bloc de coffre posé et marqueur `chest` (butin `arcadia_dungeon:peaks`)."""
    p.set(x, y, z, mc("chest", facing=facing, type="single", waterlogged="false"))
    params = {"loot": loot}
    if style:
        params["style"] = style
    p.marker(mid, "chest", pos=(x, y, z), facing=facing, params=params)


def trap(p, mid, kind, pos=None, box=None, facing="north", trigger="proximity", links=None, **params):
    """Piège `trap` (pendulum, saw_rail, piston_wall, gear_grinder, rockfall...)."""
    full = {"kind": kind, "trigger": trigger}
    full.update(params)
    p.marker(mid, "trap", pos=pos, box=box, facing=facing, params=full, links=links)


def collapse(p, mid, lo, hi, trigger="proximity", **params):
    """Éboulement `collapse` sur la zone (laissée en air dans la structure : les gravats viennent en jeu)."""
    full = dict(params)
    if trigger != "proximity":
        full["trigger"] = trigger
    p.marker(mid, "collapse", box=(lo, hi), params=full or None)


def fragment(p, mid, n, x, y, z, facing, style="stele"):
    """Fragment n (1 à 8) : case d'air (x, y, z) sur une estrade, `facing` vers le lecteur ; le jeu dessine la stèle."""
    params = {"fragment": f"{NS}:peaks_fragment_{n}"}
    if style != "stele":
        params["style"] = style
    p.marker(mid, "fragment", pos=(x, y, z), facing=facing, params=params)
    p.protected.add((x, y, z))


def rest_point(p, mid, x, y, z, radius=5, heal=2):
    p.marker(mid, "rest_point", pos=(x, y, z), params={"radius": radius, "heal": heal})


def hidden_door(p, mid, lo, hi, state=None, **params):
    """Porte cachée : pose les blocs de la boîte (mur fissuré par défaut) et le marqueur `hidden_door`."""
    for x in range(lo[0], hi[0] + 1):
        for y in range(lo[1], hi[1] + 1):
            for z in range(lo[2], hi[2] + 1):
                p.set(x, y, z, state or (DEEP_TILES_CRACKED if _mix(p.seed, x, y, z) < 0.5 else COBBLED))
                p.protected.add((x, y, z))
    p.marker(mid, "hidden_door", box=(lo, hi), params=params or None)


def lever_marker(p, mid, x, y, z, facing, links):
    """Levier réel posé sur un mur (le mur est du côté opposé à `facing`) et son marqueur."""
    p.set(x, y, z, lever(facing))
    p.marker(mid, "lever", pos=(x, y, z), facing=facing, links=links)
