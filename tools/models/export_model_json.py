"""Modèles par défaut en données : art/blockbench/<id>.bbmodel -> assets/arcadia_dungeon/arcadia_models/<id>.json.

Les générateurs (generate_*_models.py) écrivent, depuis les mêmes formes Python, la classe Java de géométrie, la
texture et le fichier .bbmodel ; ce script relit le .bbmodel et écrit le modèle au format du mod (docs/ATELIER.md),
celui que lit `core/model/ModelJson`. À relancer après tout générateur de modèle. Le test `ModelParityTest` vérifie
que donnée, .bbmodel et classe Java décrivent la même géométrie.

    python tools/models/export_model_json.py
"""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ART = ROOT / "art/blockbench"
OUT = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon/arcadia_models"
LIMITS = ROOT / "core/src/main/java/com/arcadia/dungeon/core/model/ModelLimits.java"
GLOW_COLOR = 4
FACES = ("north", "east", "south", "west", "up", "down")


def ids():
    """Identifiants des modèles remplaçables, lus dans ModelLimits.IDS (une seule liste pour Java et Python)."""
    source = LIMITS.read_text(encoding="utf-8")
    block = source[source.index("IDS = List.of("):]
    return re.findall(r'"([a-z0-9_]+)"', block[:block.index(");")])


def num(v):
    v = round(float(v), 6)
    if v == int(v):
        return str(int(v))
    return repr(v)


def vec(v):
    return "[" + ", ".join(num(x) for x in v) + "]"


def clean(name):
    return re.sub(r"[^a-z0-9_]", "_", name.lower())[:48] or "os"


def cube_json(e, box_default):
    frm, to = e["from"], e["to"]
    parts = [f'"name": "{clean(e["name"])}"', f'"from": {vec(frm)}',
             f'"size": {vec([to[i] - frm[i] for i in range(3)])}']
    if e.get("inflate"):
        parts.append(f'"inflate": {num(e["inflate"])}')
    rotation = e.get("rotation", [0, 0, 0])
    if any(rotation):
        parts.append(f'"pivot": {vec(e.get("origin", [0, 0, 0]))}')
        parts.append(f'"rotation": {vec(rotation)}')
    box = e.get("box_uv", box_default)
    if box and e.get("mirror_uv"):
        parts.append('"mirror": true')
    if box:
        u, v = e.get("uv_offset", [0, 0])
        parts.append(f'"uv": [{int(u)}, {int(v)}]')
    else:
        faces = []
        for face in FACES:
            f = e.get("faces", {}).get(face)
            if not f or f.get("texture") is None or len(f.get("uv", [])) != 4:
                continue
            extra = f', "rotation": {int(f["rotation"])}' if f.get("rotation") else ""
            faces.append(f'"{face}": {{"uv": {vec(f["uv"])}{extra}}}')
        parts.append('"faces": {' + ", ".join(faces) + "}")
    return "      {" + ", ".join(parts) + "}"


def convert(model_id):
    data = json.loads((ART / f"{model_id}.bbmodel").read_text(encoding="utf-8"))
    box_default = bool(data.get("meta", {}).get("box_uv"))
    elements = {e["uuid"]: e for e in data["elements"] if e.get("type", "cube") == "cube"}
    bones, names = [], set()

    def group(g, parent):
        name = clean(g["name"])
        assert name not in names, f"{model_id} : os en double {name}"
        names.add(name)
        cubes = [cube_json(elements[c], box_default) for c in g.get("children", []) if isinstance(c, str)]
        head = (f'    {{"name": "{name}", "parent": "{parent}", "pivot": {vec(g.get("origin", [0, 0, 0]))}, '
                f'"rotation": {vec(g.get("rotation", [0, 0, 0]))}, '
                f'"glow": {"true" if g.get("color") == GLOW_COLOR else "false"}, '
                f'"visible": {"true" if g.get("visibility", True) else "false"}, "cubes": [')
        bones.append(head + ("\n" + ",\n".join(cubes) + "\n    ]}" if cubes else "]}"))
        for c in g.get("children", []):
            if isinstance(c, dict):
                group(c, name)

    for node in data["outliner"]:
        assert isinstance(node, dict), f"{model_id} : cube hors de tout os"
        group(node, "")
    res = data["resolution"]
    text = ('{\n  "schema_version": 1,\n  "texture": {"width": %d, "height": %d},\n  "bones": [\n%s\n  ]\n}\n'
            % (res["width"], res["height"], ",\n".join(bones)))
    return text, len(bones), len(elements)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for model_id in ids():
        text, bones, cubes = convert(model_id)
        (OUT / f"{model_id}.json").write_text(text, encoding="utf-8", newline="\n")
        print(f"{model_id}: {bones} os, {cubes} cubes")


if __name__ == "__main__":
    main()
