"""Génère le kit « peaks » (Les Cimes, blocs vanilla 1.21.1 et filons ambrés du mod) : structures .nbt et manifeste
JSON (schéma 2, actes).

    pip install nbtlib
    python tools/kit/generate_peaks_kit.py              # contrôle, puis écrit si tout passe
    python tools/kit/generate_peaks_kit.py --only gate   # contrôle une pièce, n'écrit rien

Une montagne-forteresse de chevaliers de pierre taillée dans la roche, en cinq actes (le Seuil, les Galeries, le
Cœur, l'Ascension, le Sommet). Outils dans tools/kit/peaks/ (blocks : palette ; lib : construction ; checks : contrôles ;
common : gabarits et pièces side ; act1 à act5 : une fonction par pièce). Plan imposé : _temp/peaks/CONTRAT-L2.md.
Le script s'arrête sur la première faute de chaque pièce (voir peaks/checks.py) et vérifie que deux constructions
donnent les mêmes octets.
"""
import gzip
import io
import json
import sys
from pathlib import Path

from nbtlib import Compound, File, Int, List

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from generate_test_kit import block_state  # noqa: E402  (même format de palette)
from peaks import act1, act2, act3, act4, act5, common  # noqa: E402
from peaks.checks import Fault, check, check_kit  # noqa: E402
from peaks.lib import KIT, NS  # noqa: E402

ROOT = HERE.parents[1]
RESOURCES = ROOT / "neoforge" / "src" / "main" / "resources" / "data" / "arcadia_dungeon"
KIT_VERSION = 1
DATA_VERSION = 3955  # Minecraft 1.21.1

GENERATION = {"min_pieces": 18, "max_pieces": 40, "min_boss_depth": 8,
              "min_level": -2, "max_level": 14, "max_radius": 24}
ACTS = [
    {"id": "threshold", "sequence": [{"slot": "gate"}, {"slot": "liaison", "count": [1, 2]}, {"slot": "signature"}]},
    {"id": "galleries", "sequence": [{"slot": "liaison", "count": [2, 3]}, {"slot": "climb", "count": [0, 1]},
                                     {"slot": "signature"}, {"slot": "liaison", "count": [1, 2]}]},
    {"id": "heart", "sequence": [{"slot": "liaison", "count": [1, 2]}, {"slot": "signature"},
                                 {"slot": "liaison", "count": [1, 2]}, {"slot": "rest"}, {"slot": "miniboss"},
                                 {"slot": "climb"}]},
    {"id": "ascent", "sequence": [{"slot": "climb", "count": [1, 2]}, {"slot": "liaison", "count": [1, 2]},
                                  {"slot": "signature"}, {"slot": "liaison", "count": [0, 1]}]},
    {"id": "summit", "sequence": [{"slot": "climb"}, {"slot": "rest"}, {"slot": "signature"}]},
]
FORBIDDEN = [["mine", "ledge"], ["mine", "arena"], ["forge", "ledge"]]


def build_pieces():
    """Pièces dans l'ordre du plan (l'ordre fait partie du kit : le changer change les donjons d'une seed)."""
    return act1.pieces() + act2.pieces() + act3.pieces() + act4.pieces() + act5.pieces() + [common.alcove_offering()]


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
    result = {"schema_version": 2, "version": KIT_VERSION, "generation": GENERATION, "acts": ACTS,
              "forbidden_links": FORBIDDEN, "pieces": []}
    for p in pieces:
        entry = {"id": p.id, "structure": f"{NS}:{KIT}/{p.id}", "kind": p.kind, "role": p.role,
                 "weight": p.weight, "max_count": p.max_count, "size": list(p.size), "exits": p.exits,
                 "points": p.points, "act": p.act, "slot": p.slot, "style": p.style}
        if p.group:
            entry["group"] = p.group
        entry["directed"] = p.directed
        if p.markers:
            entry["markers"] = p.markers
        result["pieces"].append(entry)
    return json.dumps(result, indent=2, ensure_ascii=False) + "\n"


def render():
    pieces = build_pieces()
    files = {f"structure/{KIT}/{p.id}.nbt": structure_bytes((p.w, p.h, p.d), p.blocks) for p in pieces}
    files[f"dungeon_kit/{KIT}.json"] = manifest(pieces).encode("utf-8")
    return pieces, files


def report(p):
    low, mean = check(p)
    print(f"{p.id:28s} {p.kind:11s} {p.w}x{p.h}x{p.d}  {len(p.blocks):6d} blocs  "
          f"lumière min {low:2d} moy {mean:4.1f}  marqueurs {len(p.markers)}")


def main():
    if "--only" in sys.argv:
        wanted = sys.argv[sys.argv.index("--only") + 1].split(",")
        for p in build_pieces():
            if p.id in wanted:
                try:
                    report(p)
                except Fault as fault:
                    print(f"ÉCHEC {fault}")
        return
    pieces, files = render()
    failures = []
    for p in pieces:
        try:
            report(p)
        except Fault as fault:
            failures.append(str(fault))
            print(f"ÉCHEC {fault}")
    if failures:
        sys.exit(1)
    check_kit(pieces)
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
