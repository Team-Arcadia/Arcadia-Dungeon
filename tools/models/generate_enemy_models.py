"""Génère les ennemis du sanctuaire et leur boss : textures PNG, sources Blockbench (.bbmodel), géométries Java.

Une seule description par modèle (arbre d'os et de cubes, coordonnées Blockbench : pixels, y vers le haut, pieds en
(0, 0, 0), face vers le nord -z, droite de la créature vers +x) produit les trois fichiers. Déterministe : mêmes
entrées, mêmes octets.

  textures  neoforge/src/main/resources/assets/arcadia_dungeon/textures/entity/<id>.png  (box UV)
  géométrie neoforge/src/main/java/com/arcadia/dungeon/client/entity/enemy/<Nom>Geometry.java
  sources   art/blockbench/<id>.bbmodel  (format « Modded Entity », texture embarquée)

Os communs lus par l'animation (client.entity.enemy.EnemyModel) : root, body, head, arm_r, arm_l, leg_r, leg_l, et
selon le modèle weapon, shield, halo, gear, plate_r, plate_l, robe. Les os marqués `glow` ne portent que des cubes
lumineux, dessinés dans une passe émissive (yeux, cœurs, lames, cristaux).

DA « Magie et mécanique » : encre bleutée, cuivre, laiton, acier, lueur d'accent (ambre pour la garde d'airain,
violet pour l'arcaniste, or chaud pour le régent).
Usage : python tools/models/generate_enemy_models.py
"""
import base64
import json
import math
import struct
import uuid
import zlib
from pathlib import Path

import entity_paint

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon"
JAVA_DIR = ROOT / "neoforge/src/main/java/com/arcadia/dungeon/client/entity/enemy"
ART = ROOT / "art/blockbench"
NAMESPACE = "arcadia_dungeon"
UUID_NS = uuid.UUID("9d4e2c71-5a3b-4f8e-8c21-3e5d7a9b0c41")

BASES = entity_paint.BASES
AMBER = (0xFF, 0xB0, 0x4A)
VIOLET = (0xB4, 0x7C, 0xFF)
GOLD = (0xFF, 0xCC, 0x5A)


from model_parts import Bone, Box, mirror  # noqa: E402  (réexportés pour les autres générateurs)


# ---------------------------------------------------------------- modèles (formes dans enemy_shapes.py)

from enemy_shapes import arcanist, colossus, marksman, regent, soldier  # noqa: E402

MODELS = [
    # id, classe Java, modèle, taille de texture, couleur de lueur, boîte (largeur, hauteur)
    ("sanctum_soldier", "SoldierGeometry", soldier, 128, AMBER, (0.7, 2.0)),
    ("sanctum_marksman", "MarksmanGeometry", marksman, 128, AMBER, (0.6, 1.9)),
    ("sanctum_arcanist", "ArcanistGeometry", arcanist, 128, VIOLET, (0.6, 1.95)),
    ("sanctum_colossus", "ColossusGeometry", colossus, 128, AMBER, (1.4, 2.6)),
    ("sanctum_regent", "RegentGeometry", regent, 256, GOLD, (1.5, 3.6)),
]


# ---------------------------------------------------------------- texture (box UV)

def pack(root, tex):
    unique = {}
    for bone in root.walk():
        for box in bone.boxes:
            unique.setdefault(box.key(), box)
    order = sorted(unique.values(), key=lambda b: (-b.region()[1], -b.region()[0], b.name))
    x = y = shelf = 0
    placed = {}
    for box in order:
        rw, rh = box.region()
        if x + rw > tex:
            x, y, shelf = 0, y + shelf, 0
        assert x + rw <= tex and y + rh <= tex, f"texture pleine : {box.name}"
        placed[box.key()] = (x, y)
        x += rw
        shelf = max(shelf, rh)
    for bone in root.walk():
        for box in bone.boxes:
            box.uv = placed[box.key()]
    return [(placed[k], b) for k, b in unique.items()]


def faces(box):
    u, v = box.uv
    w, h, d = box.size
    return [("up", u + d, v, w, d), ("down", u + d + w, v, w, d),
            ("east", u, v + d, d, h), ("north", u + d, v + d, w, h),
            ("west", u + d + w, v + d, d, h), ("south", u + 2 * d + w, v + d, w, h)]


def face_pixel(material, deco, face, x, y, w, h, seed, accent):
    """Point d'entrée de la peinture (remplaçable par les générateurs qui ajoutent des motifs)."""
    return entity_paint.paint(material, deco, face, x, y, w, h, seed, accent)


def texture(root, tex, accent):
    pixels = [[(0, 0, 0, 0)] * tex for _ in range(tex)]
    for index, ((u, v), box) in enumerate(pack(root, tex)):
        for face, fx, fy, fw, fh in faces(box):
            for y in range(fh):
                for x in range(fw):
                    r, g, b = face_pixel(box.material, box.deco, face, x, y, fw, fh, index * 7 + len(face), accent)
                    pixels[fy + y][fx + x] = (r, g, b, 255)
    return png(pixels, tex)


def png(pixels, tex):
    raw = b"".join(b"\x00" + bytes(v for p in row for v in p) for row in pixels)

    def chunk(tag, data):
        body = tag + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", tex, tex, 8, 6, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


# ---------------------------------------------------------------- Java (LayerDefinition)

def f(v):
    v = round(v, 4)
    if v == 0:
        v = 0.0
    return f"{v}F"


def java(model_id, cls, root, tex):
    """Conversion Blockbench → Minecraft : x et y inversés, racine décalée de 24 pixels ; rotations x, y inversées."""
    lines, names, glow = [], [], []

    def emit(bone, parent_var, parent_origin):
        o, p = bone.origin, parent_origin
        off = (-(o[0] - p[0]), -(o[1] - p[1]), o[2] - p[2])
        rot = (-math.radians(bone.rotation[0]), -math.radians(bone.rotation[1]), math.radians(bone.rotation[2]))
        cubes = "CubeListBuilder.create()"
        for b in bone.boxes:
            x, y, z = o[0] - b.to[0], o[1] - b.to[1], b.frm[2] - o[2]
            deform = f", new CubeDeformation({f(b.inflate)})" if b.inflate else ""
            cubes += (f"\n                .texOffs({b.uv[0]}, {b.uv[1]}).addBox({f(x)}, {f(y)}, {f(z)}, "
                      f"{f(b.size[0])}, {f(b.size[1])}, {f(b.size[2])}{deform})")
        var = "p_" + bone.name
        lines.append(f"        PartDefinition {var} = {parent_var}.addOrReplaceChild(\"{bone.name}\", {cubes},\n"
                     f"                PartPose.offsetAndRotation({', '.join(f(v) for v in off)}, "
                     f"{', '.join(f(v) for v in rot)}));")
        names.append(bone.name)
        glow.append(bone.glow)
        for c in bone.children:
            emit(c, var, o)

    emit(root, "mesh.getRoot()", (0, 24, 0))
    paths = []

    def path(bone, prefix):
        here = prefix + [bone.name]
        paths.append(here)
        for c in bone.children:
            path(c, here)

    path(root, [])
    lookups = "\n".join("        parts[{}] = root{};".format(
        i, "".join(f".getChild(\"{n}\")" for n in p)) for i, p in enumerate(paths))
    name_list = ", ".join(f"\"{n}\"" for n in names)
    glow_list = ", ".join("true" if g else "false" for g in glow)
    body = "\n".join(lines)
    return f"""package com.arcadia.dungeon.client.entity.enemy;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de {model_id}. FICHIER GÉNÉRÉ par tools/models/generate_enemy_models.py (source Blockbench :
 * art/blockbench/{model_id}.bbmodel) : ne pas modifier à la main.
 */
@SuppressWarnings("unused")
public final class {cls} {{

    public static final int TEXTURE_SIZE = {tex};
    /** Os par indice (racine en 0). */
    public static final String[] NAMES = {{{name_list}}};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {{{glow_list}}};

    private {cls}() {{}}

    public static LayerDefinition createBodyLayer() {{
        MeshDefinition mesh = new MeshDefinition();
{body}
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }}

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {{
        ModelPart[] parts = new ModelPart[NAMES.length];
{lookups}
        return parts;
    }}
}}
"""


# ---------------------------------------------------------------- Blockbench (Modded Entity)

def bbmodel(model_id, cls, root, png_bytes, tex, box):
    def uid(*parts):
        return str(uuid.uuid5(UUID_NS, "/".join((model_id,) + parts)))

    elements = []

    def group(bone):
        children = []
        for b in bone.boxes:
            u, v = b.uv
            element = {
                "name": b.name, "box_uv": True, "rescale": False, "locked": False, "render_order": "default",
                "allow_mirror_modeling": True, "from": b.frm, "to": b.to, "autouv": 0,
                "color": 4 if entity_paint.is_glow(b.material) else 1, "inflate": b.inflate, "origin": bone.origin,
                "rotation": [0, 0, 0], "uv_offset": [u, v],
                "faces": {name: {"uv": [x, y, x + w, y + h], "texture": 0} for name, x, y, w, h in faces(b)},
                "type": "cube", "uuid": uid("cube", bone.name, b.name),
            }
            elements.append(element)
            children.append(element["uuid"])
        children += [group(c) for c in bone.children]
        return {"name": bone.name, "origin": bone.origin, "color": 4 if bone.glow else 0,
                "rotation": bone.rotation, "uuid": uid("bone", bone.name), "export": True, "mirror_uv": False,
                "isOpen": True, "locked": False, "visibility": True, "autouv": 0, "children": children}

    outliner = [group(root)]
    return {
        "meta": {"format_version": "4.10", "model_format": "modded_entity", "box_uv": True},
        "name": model_id, "model_identifier": model_id, "modded_entity_entity_class": cls.replace("Geometry", "Entity"),
        "modded_entity_version": "Official 1.17+", "modded_entity_flip_y": True, "visible_box": [box[0], box[1], 0],
        "variable_placeholders": "", "variable_placeholder_buttons": [], "unhandled_root_fields": {},
        "resolution": {"width": tex, "height": tex},
        "elements": elements, "outliner": outliner,
        "textures": [{
            "path": "", "name": f"{model_id}.png", "folder": "entity", "namespace": NAMESPACE, "id": "0",
            "width": tex, "height": tex, "uv_width": tex, "uv_height": tex, "particle": False,
            "render_mode": "default", "render_sides": "auto", "frame_time": 1, "frame_order_type": "loop",
            "frame_order": "", "frame_interpolate": False, "visible": True, "internal": True, "saved": True,
            "uuid": uid("texture"),
            "relative_path": f"../../neoforge/src/main/resources/assets/{NAMESPACE}/textures/entity/{model_id}.png",
            "source": "data:image/png;base64," + base64.b64encode(png_bytes).decode("ascii"),
        }],
        "animations": [],
    }


def main():
    JAVA_DIR.mkdir(parents=True, exist_ok=True)
    ART.mkdir(parents=True, exist_ok=True)
    (ASSETS / "textures/entity").mkdir(parents=True, exist_ok=True)
    for model_id, cls, build, tex, accent, box in MODELS:
        root = build()
        names = [b.name for b in root.walk()]
        assert len(names) == len(set(names)), f"{model_id} : noms d'os en double"
        for required in ("root", "body", "head", "arm_r", "arm_l"):
            assert required in names, f"{model_id} : os {required} absent"
        for bone in root.walk():
            assert not bone.glow or all(entity_paint.is_glow(b.material) for b in bone.boxes), bone.name
        png_bytes = texture(root, tex, accent)
        (ASSETS / f"textures/entity/{model_id}.png").write_bytes(png_bytes)
        (JAVA_DIR / f"{cls}.java").write_text(java(model_id, cls, root, tex), encoding="utf-8", newline="\n")
        (ART / f"{model_id}.bbmodel").write_text(
            json.dumps(bbmodel(model_id, cls, root, png_bytes, tex, box), indent=2, ensure_ascii=False) + "\n",
            encoding="utf-8", newline="\n")
        boxes = sum(len(b.boxes) for b in root.walk())
        print(f"{model_id}: {len(names)} os, {boxes} cubes, texture {tex}x{tex}")


if __name__ == "__main__":
    main()
