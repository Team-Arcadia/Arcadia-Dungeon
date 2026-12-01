"""Génère la tourelle de l'Ingénieur : texture PNG, source Blockbench (.bbmodel) et géométrie Java.

Une seule description (arbre d'os et de cubes, coordonnées Blockbench : pixels, y vers le haut, pieds en
(0, 0, 0), canon vers le nord -z) produit les trois fichiers, qui restent donc cohérents. Déterministe :
mêmes entrées, mêmes octets (pas d'aléa, UUID dérivés des noms).

  texture   neoforge/src/main/resources/assets/arcadia_dungeon/textures/entity/turret.png  (64x64, box UV)
  géométrie neoforge/src/main/java/com/arcadia/dungeon/client/entity/TurretGeometry.java   (LayerDefinition)
  source    art/blockbench/engineer_turret.bbmodel  (format « Modded Entity », texture embarquée)

Style « Magie et mécanique » : trépied d'acier, moyeu cuivré et couronne dentée, tête pivotante (lacet puis
tangage) avec canon, deux bobines et un cristal. Les os marqués `glow` ne portent que des cubes lumineux :
le rendu les dessine dans une seconde passe émissive (pulsation, éclat de bouche).
Usage : python tools/models/generate_turret_model.py
"""
import base64
import json
import math
import struct
import uuid
import zlib
from pathlib import Path

import entity_paint
from generate_item_models import (BRASS, COPPER, COPPER_DARK, COPPER_LIGHT, GLASS, INK, INK_LIGHT, STEEL,
                                  STEEL_DARK, mix, shade)

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "neoforge/src/main/resources/assets/arcadia_dungeon"
JAVA = ROOT / "neoforge/src/main/java/com/arcadia/dungeon/client/entity/TurretGeometry.java"
ART = ROOT / "art/blockbench/engineer_turret.bbmodel"
NAMESPACE = "arcadia_dungeon"
TEX = 128
UUID_NS = uuid.UUID("2b9c4f61-8d3e-4a7a-b1c5-7e9c0ffee7e7")
ACCENT = (0x5C, 0xF2, 0xB0)

# Points utiles au rendu et aux effets (pixels Blockbench).
PIVOT_Y = 16       # axe de la tête et du canon
MUZZLE_Z = -13     # bouche du canon, sur l'axe
CRYSTAL_Y = 22.5   # centre du cristal
LEG_TILT = 48      # écartement des jambes déployées (degrés)

BASES = {
    "ink": INK, "ink_light": INK_LIGHT, "steel": STEEL, "steel_dark": STEEL_DARK, "copper": COPPER,
    "copper_light": COPPER_LIGHT, "copper_dark": COPPER_DARK, "brass": BRASS, "glass": GLASS,
}


class Box:
    def __init__(self, name, frm, to, material, deco=None, inflate=0.0):
        self.name, self.frm, self.to, self.material = name, frm, to, material
        self.deco, self.inflate = deco, inflate
        self.size = [to[i] - frm[i] for i in range(3)]
        for s in self.size:
            assert s > 0 and float(s).is_integer(), (name, self.size)
        self.size = [int(s) for s in self.size]
        self.uv = None

    def key(self):
        return (*self.size, self.material, self.deco)

    def region(self):
        w, h, d = self.size
        return 2 * (w + d), d + h


class Bone:
    def __init__(self, name, origin, rotation=(0, 0, 0), boxes=(), children=(), glow=False):
        self.name, self.origin, self.rotation = name, list(origin), list(rotation)
        self.boxes, self.children, self.glow = list(boxes), list(children), glow

    def walk(self):
        yield self
        for c in self.children:
            yield from c.walk()


# ---------------------------------------------------------------- géométrie

def leg(k):
    yaw = 180 + k * 120
    foot = Bone(f"foot{k}", (0, -3, 0), (-LEG_TILT, 0, 0), [
        Box(f"foot{k}", [-1.5, -3, -1.5], [1.5, -2, 1.5], "copper", "rivets"),
        Box(f"claw{k}", [-1, -3, -2.5], [1, -2, -1.5], "steel_dark"),
    ])
    strut = Bone(f"strut{k}", (0, 6, 0), (LEG_TILT, 0, 0), [
        Box(f"strut{k}", [-1, -3, -1], [1, 6, 1], "steel_dark"),
        Box(f"knee{k}", [-1.5, 1, -1.5], [1.5, 2, 1.5], "brass", "rivets"),
        Box(f"piston{k}", [-0.5, -2, 1], [0.5, 4, 2], "steel", "bands"),
    ], [foot])
    return Bone(f"leg{k}", (0, 6, 0), (0, yaw, 0), [], [strut])


def coil(side):
    x0, x1 = (-7, -4) if side < 0 else (4, 7)
    c0, c1 = (-6.5, -4.5) if side < 0 else (4.5, 6.5)
    name = "coil_l" if side < 0 else "coil_r"
    glow = Bone(f"{name}_glow", (side * 5.5, 16.5, 0), boxes=[
        Box(f"{name}_core", [c0, 13.5, -1], [c1, 19.5, 1], "glow"),
    ], glow=True)
    return Bone(name, (side * 5.5, 16.5, 0), boxes=[
        Box(f"{name}_ring_low", [x0, 14, -1.5], [x1, 15, 1.5], "copper_light"),
        Box(f"{name}_ring_mid", [x0, 16, -1.5], [x1, 17, 1.5], "copper_light"),
        Box(f"{name}_ring_top", [x0, 18, -1.5], [x1, 19, 1.5], "copper_light"),
    ], children=[glow])


def turret():
    gear_diag = Bone("gear_diag", (0, 1, 0), (0, 45, 0), [
        Box("tooth_diag_x", [-5, 1, -1], [5, 2, 1], "brass"),
        Box("tooth_diag_z", [-1, 1, -5], [1, 2, 5], "brass"),
    ])
    gear = Bone("gear", (0, 1, 0), boxes=[
        Box("gear_disc", [-4, 1, -4], [4, 2, 4], "copper_dark", "teeth"),
        Box("tooth_x", [-5, 1, -1], [5, 2, 1], "brass"),
        Box("tooth_z", [-1, 1, -5], [1, 2, 5], "brass"),
    ], children=[gear_diag])
    band = Bone("hub_glow", (0, 4.5, 0), boxes=[
        Box("hub_band", [-3, 4, -3], [3, 5, 3], "glow", inflate=0.15),
    ], glow=True)
    muzzle_glow = Bone("muzzle_glow", (0, 16, -13), boxes=[
        Box("muzzle_core", [-1, 15, -13.25], [1, 17, -12.25], "glow"),
    ], glow=True)
    flash = Bone("flash", (0, 16, -13.5), boxes=[
        Box("flash_disc", [-2, 14, -14], [2, 18, -13], "glow"),
        Box("flash_wide", [-3, 15.5, -14.5], [3, 16.5, -13.5], "glow"),
        Box("flash_tall", [-0.5, 13, -14.5], [0.5, 19, -13.5], "glow"),
    ], glow=True)
    barrel = Bone("barrel", (0, 16, -5), boxes=[
        Box("barrel", [-1.5, 14.5, -12], [1.5, 17.5, -5], "steel_dark"),
        Box("barrel_ring", [-2, 14, -9], [2, 18, -8], "brass", "rivets"),
        Box("barrel_fin", [-2, 14, -7], [2, 18, -6], "copper_dark"),
        Box("barrel_rail", [-0.5, 17.5, -11], [0.5, 18.5, -5], "copper_light"),
        Box("muzzle", [-2, 14, -13], [2, 18, -11], "copper_light", "bore"),
    ], children=[muzzle_glow, flash])
    crystal = Bone("crystal", (0, CRYSTAL_Y, 0), (0, 45, 0), [
        Box("crystal", [-1, 20.5, -1], [1, 24.5, 1], "glow"),
        Box("crystal_tip", [-0.5, 24.5, -0.5], [0.5, 25.5, 0.5], "glow"),
    ], glow=True)
    seat = Bone("crystal_seat", (0, 20, 0), boxes=[
        Box("cradle", [-2, 20, -2], [2, 21, 2], "brass"),
        Box("prong_w", [-2, 21, -0.5], [-1, 23, 0.5], "copper_light"),
        Box("prong_e", [1, 21, -0.5], [2, 23, 0.5], "copper_light"),
        Box("prong_n", [-0.5, 21, -2], [0.5, 23, -1], "copper_light"),
        Box("prong_s", [-0.5, 21, 1], [0.5, 23, 2], "copper_light"),
    ], children=[crystal])
    pitch = Bone("pitch", (0, PIVOT_Y, 0), boxes=[
        Box("housing", [-4, 14, -4], [4, 19, 4], "copper", "rivets"),
        Box("top_plate", [-3, 19, -3], [3, 20, 3], "ink_light", "hex"),
        Box("face_plate", [-3, 14.5, -5], [3, 18.5, -4], "ink", "hex"),
        Box("capacitor", [-3, 14.5, 4], [3, 18.5, 7], "ink_light", "vents"),
        Box("drum", [-2, 12.5, 4], [2, 14.5, 7], "brass", "bands"),
        Box("visor", [-3.5, 18.5, -5.5], [3.5, 19.5, -3.5], "brass", "rivets"),
        Box("housing_trim", [-4.5, 13.5, -4.5], [4.5, 14.5, 4.5], "copper_dark", "rivets"),
        Box("gauge", [3.5, 18, 1], [4.5, 20, 3], "brass", "gauge"),
    ], children=[barrel, coil(-1), coil(1), seat])
    head = Bone("head", (0, PIVOT_Y, 0), boxes=[
        Box("turntable", [-3, 13, -3], [3, 14, 3], "copper_light"),
    ], children=[pitch])
    return Bone("base", (0, 0, 0), boxes=[
        Box("hub", [-3, 2, -3], [3, 7, 3], "copper_dark", "plates"),
        Box("hub_gauge", [-1, 3, -4], [1, 5, -3], "brass", "gauge"),
        Box("pipe", [2, 7, -0.5], [3, 13, 0.5], "copper_light", "bands"),
        Box("column", [-2, 7, -2], [2, 12, 2], "steel", "vents"),
        Box("collar", [-3, 12, -3], [3, 13, 3], "brass"),
    ], children=[gear, band, leg(0), leg(1), leg(2), head])


# ---------------------------------------------------------------- texture (box UV)

def pack(root):
    """Range les régions de texture (une par forme de cube distincte) en étagères dans 64 x 64."""
    unique = {}
    for bone in root.walk():
        for box in bone.boxes:
            unique.setdefault(box.key(), box)
    order = sorted(unique.values(), key=lambda b: (-b.region()[1], -b.region()[0], b.name))
    x = y = shelf = 0
    placed = {}
    for box in order:
        rw, rh = box.region()
        if x + rw > TEX:
            x, y, shelf = 0, y + shelf, 0
        assert x + rw <= TEX and y + rh <= TEX, f"texture pleine : {box.name}"
        placed[box.key()] = (x, y)
        x += rw
        shelf = max(shelf, rh)
    for bone in root.walk():
        for box in bone.boxes:
            box.uv = placed[box.key()]
    return [(placed[k], b) for k, b in unique.items()]


def faces(box):
    """Rectangles (nom, x, y, largeur, hauteur) des six faces, disposition box UV de Minecraft."""
    u, v = box.uv
    w, h, d = box.size
    return [("up", u + d, v, w, d), ("down", u + d + w, v, w, d),
            ("east", u, v + d, d, h), ("north", u + d, v + d, w, h),
            ("west", u + d + w, v + d, d, h), ("south", u + 2 * d + w, v + d, w, h)]


def face_pixel(material, deco, face, x, y, w, h, seed):
    """Peinture commune des entités (entity_paint), plus l'hexagone de la plaque et la bouche du canon."""
    if deco == "hex" and w >= 4 and h >= 4:
        cx, cy = (w - 1) / 2, (h - 1) / 2
        dist = max(abs(x - cx) * 1.15 + abs(y - cy) * 0.5, abs(y - cy))
        if 0.9 <= dist <= 1.6:
            return mix(ACCENT, (255, 255, 255), 0.25)
    if deco == "bore" and face == "north" and 1 <= x <= w - 2 and 1 <= y <= h - 2:
        return shade(INK, -0.3 - 0.1 * ((x + y) % 2))
    return entity_paint.paint(material, None if deco in ("hex", "bore") else deco, face, x, y, w, h, seed, ACCENT)


def texture(root):
    pixels = [[(0, 0, 0, 0)] * TEX for _ in range(TEX)]
    for index, ((u, v), box) in enumerate(pack(root)):
        for face, fx, fy, fw, fh in faces(box):
            for y in range(fh):
                for x in range(fw):
                    r, g, b = face_pixel(box.material, box.deco, face, x, y, fw, fh, index * 7 + len(face))
                    pixels[fy + y][fx + x] = (r, g, b, 255)
    return png(pixels)


def png(pixels):
    raw = b"".join(b"\x00" + bytes(v for p in row for v in p) for row in pixels)

    def chunk(tag, data):
        body = tag + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", TEX, TEX, 8, 6, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


# ---------------------------------------------------------------- Java (LayerDefinition)

def f(v):
    v = round(v, 4)
    if v == 0:
        v = 0.0
    return f"{v}F"


def java(root):
    """Conversion Blockbench → Minecraft : x et y inversés, racine décalée de 24 pixels (comme l'export
    « Modded Entity » de Blockbench) ; rotations x et y de signe inversé."""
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
        var = bone.name
        lines.append(f"        PartDefinition {var} = {parent_var}.addOrReplaceChild(\"{bone.name}\", {cubes},\n"
                     f"                PartPose.offsetAndRotation({', '.join(f(v) for v in off)}, "
                     f"{', '.join(f(v) for v in rot)}));")
        names.append(bone.name)
        glow.append(bone.glow)
        for c in bone.children:
            emit(c, var, o)

    emit(root, "root", (0, 24, 0))
    paths = []

    def path(bone, prefix):
        here = prefix + [bone.name]
        paths.append(here)
        for c in bone.children:
            path(c, here)

    path(root, [])
    constants = "\n".join(f"    public static final int {n.upper()} = {i};" for i, n in enumerate(names))
    lookups = "\n".join("        parts[{}] = root{};".format(
        i, "".join(f".getChild(\"{n}\")" for n in p)) for i, p in enumerate(paths))
    glow_list = ", ".join("true" if g else "false" for g in glow)
    body = "\n".join(lines)
    return f"""package com.arcadia.dungeon.client.entity;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Géométrie de la tourelle de l'Ingénieur. FICHIER GÉNÉRÉ par tools/models/generate_turret_model.py (source
 * Blockbench : art/blockbench/engineer_turret.bbmodel) : ne pas modifier à la main.
 */
public final class TurretGeometry {{

    public static final int TEXTURE_SIZE = {TEX};
    /** Hauteur de l'axe de la tête et du canon au-dessus des pieds, en blocs. */
    public static final float PIVOT_HEIGHT = {f(PIVOT_Y / 16)};
    /** Distance de l'axe à la bouche du canon, en blocs. */
    public static final float MUZZLE_LENGTH = {f(-MUZZLE_Z / 16)};
    /** Hauteur du centre du cristal, en blocs. */
    public static final float CRYSTAL_HEIGHT = {f(CRYSTAL_Y / 16)};

{constants}
    public static final int COUNT = {len(names)};
    /** Os lumineux (dessinés dans la passe émissive), par indice. */
    public static final boolean[] GLOW = {{{glow_list}}};

    private TurretGeometry() {{}}

    public static LayerDefinition createBodyLayer() {{
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
{body}
        return LayerDefinition.create(mesh, TEXTURE_SIZE, TEXTURE_SIZE);
    }}

    /** Os du modèle cuit, rangés par indice. */
    public static ModelPart[] parts(ModelPart root) {{
        ModelPart[] parts = new ModelPart[COUNT];
{lookups}
        return parts;
    }}
}}
"""


# ---------------------------------------------------------------- Blockbench (Modded Entity)

def bbmodel(root, png_bytes):
    def uid(*parts):
        return str(uuid.uuid5(UUID_NS, "/".join(("engineer_turret",) + parts)))

    elements = []

    def group(bone):
        children = []
        for b in bone.boxes:
            u, v = b.uv
            element = {
                "name": b.name, "box_uv": True, "rescale": False, "locked": False, "render_order": "default",
                "allow_mirror_modeling": True, "from": b.frm, "to": b.to, "autouv": 0,
                "color": 4 if b.material == "glow" else 1, "inflate": b.inflate, "origin": bone.origin,
                "rotation": [0, 0, 0], "uv_offset": [u, v],
                "faces": {name: {"uv": [x, y, x + w, y + h], "texture": 0} for name, x, y, w, h in faces(b)},
                "type": "cube", "uuid": uid("cube", b.name),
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
        "name": "engineer_turret", "model_identifier": "turret", "modded_entity_entity_class": "TurretEntity",
        "modded_entity_version": "Official 1.17+", "modded_entity_flip_y": True, "visible_box": [1, 1.5, 0],
        "variable_placeholders": "", "variable_placeholder_buttons": [], "unhandled_root_fields": {},
        "resolution": {"width": TEX, "height": TEX},
        "elements": elements, "outliner": outliner,
        "textures": [{
            "path": "", "name": "turret.png", "folder": "entity", "namespace": NAMESPACE, "id": "0",
            "width": TEX, "height": TEX, "uv_width": TEX, "uv_height": TEX, "particle": False,
            "render_mode": "default", "render_sides": "auto", "frame_time": 1, "frame_order_type": "loop",
            "frame_order": "", "frame_interpolate": False, "visible": True, "internal": True, "saved": True,
            "uuid": uid("texture"),
            "relative_path": f"../../neoforge/src/main/resources/assets/{NAMESPACE}/textures/entity/turret.png",
            "source": "data:image/png;base64," + base64.b64encode(png_bytes).decode("ascii"),
        }],
        "animations": [],
    }


def main():
    root = turret()
    names = [b.name for b in root.walk()]
    assert len(names) == len(set(names)), "noms d'os en double"
    for bone in root.walk():
        assert not bone.glow or all(b.material == "glow" for b in bone.boxes), bone.name
    png_bytes = texture(root)
    tex_path = ASSETS / "textures/entity/turret.png"
    tex_path.parent.mkdir(parents=True, exist_ok=True)
    tex_path.write_bytes(png_bytes)
    JAVA.parent.mkdir(parents=True, exist_ok=True)
    JAVA.write_text(java(root), encoding="utf-8", newline="\n")
    ART.parent.mkdir(parents=True, exist_ok=True)
    ART.write_text(json.dumps(bbmodel(root, png_bytes), indent=2, ensure_ascii=False) + "\n", encoding="utf-8",
                   newline="\n")
    boxes = sum(len(b.boxes) for b in root.walk())
    print(f"turret: {len(names)} os, {boxes} cubes, texture {TEX}x{TEX}")


if __name__ == "__main__":
    main()
