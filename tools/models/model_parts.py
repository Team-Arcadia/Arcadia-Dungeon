"""Briques des modèles d'entités (coordonnées Blockbench : pixels, y vers le haut, face vers -z, droite vers +x).

Box et Bone décrivent l'arbre ; les aides fabriquent les pièces récurrentes de la DA « Magie et mécanique » :
engrenages (disque peint et dents en étoile, croix tournée de 45° dans un os enfant), cristaux en losange (os
lumineux tourné de 45°), rivets en relief (cubes rétrécis), tuyaux cerclés, cadrans. Les tailles des cubes restent
entières (box UV) ; les positions peuvent tomber sur des demi-pixels.
"""
import entity_paint


class Box:
    def __init__(self, name, frm, to, material, deco=None, inflate=0.0):
        self.name, self.frm, self.to, self.material = name, list(frm), list(to), material
        self.deco, self.inflate = deco, inflate
        self.size = [round(to[i] - frm[i], 6) for i in range(3)]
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


def mirror_name(name, suffix="_l"):
    return name.replace("_r", suffix) if "_r" in name else name + suffix


def mirror(boxes, suffix="_l"):
    """Boîtes symétriques par rapport au plan x = 0 (droite +x vers gauche -x)."""
    return [Box(mirror_name(b.name, suffix), [-b.to[0], b.frm[1], b.frm[2]], [-b.frm[0], b.to[1], b.to[2]],
                b.material, b.deco, b.inflate) for b in boxes]


def mirror_bone(bone, suffix="_l"):
    """Os symétrique (nom, origine, cubes, enfants ; rotations y et z inversées)."""
    o = bone.origin
    return Bone(mirror_name(bone.name, suffix), (-o[0], o[1], o[2]),
                (bone.rotation[0], -bone.rotation[1], -bone.rotation[2]), mirror(bone.boxes, suffix),
                [mirror_bone(c, suffix) for c in bone.children], bone.glow)


def glow_bone(name, origin, boxes, rotation=(0, 0, 0)):
    """Os lumineux : (nom, de, à[, matière[, motif]]) par cube."""
    out = []
    for spec in boxes:
        n, a, b = spec[:3]
        out.append(Box(n, a, b, spec[3] if len(spec) > 3 else "glow", spec[4] if len(spec) > 4 else None))
    return Bone(name, origin, rotation, out, glow=True)


def rivets(name, points, material="brass", size=1, shrink=0.22):
    """Rivets en relief : petits cubes rétrécis centrés sur chaque point."""
    h = size / 2
    return [Box(f"{name}_{i}", [x - h, y - h, z - h], [x + h, y + h, z + h], material, None, -shrink)
            for i, (x, y, z) in enumerate(points)]


def gear(name, center, radius, thick=1, plane="xy", material="brass", disc="copper_dark", hub=None,
         hub_glow=None):
    """Engrenage à 8 dents : disque peint (motif « teeth »), croix de dents, croix tournée de 45° (os enfant).

    plane « xy » : disque face à -z (épaisseur selon z) ; « zy » : disque de profil (épaisseur selon x).
    Renvoie l'os (nommé ``name``) ; hub_glow ajoute un moyeu lumineux de cette matière."""
    cx, cy, cz = center
    r, t = radius, thick

    def slab(n, u0, u1, v0, v1, mat, deco=None, d0=0.0, d1=None, inflate=0.0):
        d1 = t if d1 is None else d1
        if plane == "xy":
            return Box(n, [cx + u0, cy + v0, cz + d0], [cx + u1, cy + v1, cz + d1], mat, deco, inflate)
        return Box(n, [cx + d0, cy + v0, cz + u0], [cx + d1, cy + v1, cz + u1], mat, deco, inflate)

    w = 1 if r < 4 else 2
    boxes = [slab(f"{name}_tx", -r, r, -w / 2, w / 2, material),
             slab(f"{name}_ty", -w / 2, w / 2, -r, r, material)]
    q = max(1, round(r * 0.72))
    if disc:
        boxes.insert(0, slab(f"{name}_disc", -q, q, -q, q, disc, "disc"))
    rot = (0, 0, 45) if plane == "xy" else (45, 0, 0)
    diag_boxes = [slab(f"{name}_dx", -r + 0.5, r - 0.5, -w / 2, w / 2, material),
                  slab(f"{name}_dy", -w / 2, w / 2, -r + 0.5, r - 0.5, material)]
    if disc:
        diag_boxes.append(slab(f"{name}_disc2", -q, q, -q, q, disc, "disc", 0.0, t, -0.01))
    diag = Bone(f"{name}_diag", center, rot, diag_boxes)
    children = [diag]
    if hub:
        boxes.append(slab(f"{name}_hub", -1, 1, -1, 1, hub, "rivets", -0.5, t + 0.5))
    if hub_glow:
        children.append(glow_bone(f"{name}_hubglow", center, [
            (f"{name}_hub_light", *([[cx - 1, cy - 1, cz - 0.5], [cx + 1, cy + 1, cz + t + 0.5]] if plane == "xy"
                                     else [[cx - 0.5, cy - 1, cz - 1], [cx + t + 0.5, cy + 1, cz + 1]]), hub_glow)]))
    return Bone(name, center, boxes=boxes, children=children)


def crystal(name, base, height, width=2, material="glow", turn=45):
    """Cristal en losange : fût, tête effilée et pointe, tourné de ``turn`` degrés sur y (os lumineux)."""
    x, y, z = base
    w = width
    h1 = max(1, height - 2)
    boxes = [(f"{name}_shaft", [x - w / 2, y, z - w / 2], [x + w / 2, y + h1, z + w / 2], material, "facets")]
    if w >= 2:
        boxes.append((f"{name}_tip", [x - (w - 1) / 2, y + h1, z - (w - 1) / 2],
                      [x + (w - 1) / 2, y + h1 + 1, z + (w - 1) / 2], material))
        boxes.append((f"{name}_point", [x - 0.5, y + h1 + 1, z - 0.5], [x + 0.5, y + h1 + 2, z + 0.5], material))
    else:
        boxes.append((f"{name}_point", [x - 0.5, y + h1, z - 0.5], [x + 0.5, y + h1 + 1, z + 0.5], material))
    return glow_bone(name, (x, y, z), boxes, (0, turn, 0))


def assert_glow(root):
    for bone in root.walk():
        assert not bone.glow or all(entity_paint.is_glow(b.material) for b in bone.boxes), bone.name
