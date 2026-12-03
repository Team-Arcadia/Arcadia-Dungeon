package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelLimits;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * UV boîte automatiques : place libre pour un nouveau cube, rangement de tous les dépliages sans chevauchement (les
 * pixels déjà peints suivent leur cube), changement de taille de la texture.
 */
public final class AtelierUv {

    private AtelierUv() {}

    /** Emprise d'un dépliage en boîte : largeur 2 × (x + z), hauteur z + y, en pixels entiers. */
    static int[] boxSize(double sx, double sy, double sz) {
        int x = Math.max(1, (int) Math.ceil(sx));
        int y = Math.max(1, (int) Math.ceil(sy));
        int z = Math.max(1, (int) Math.ceil(sz));
        return new int[] {2 * (x + z), z + y};
    }

    private static boolean[] occupancy(ModelDefinition model) {
        int tw = model.textureWidth();
        int th = model.textureHeight();
        boolean[] used = new boolean[tw * th];
        for (Bone bone : model.bones()) {
            for (Cube cube : bone.cubes()) {
                if (cube.boxUv()) {
                    int[] size = boxSize(cube.size().x(), cube.size().y(), cube.size().z());
                    mark(used, tw, th, cube.boxU(), cube.boxV(), cube.boxU() + size[0], cube.boxV() + size[1]);
                } else {
                    for (FaceUv uv : cube.faces().values()) {
                        mark(used, tw, th, (int) Math.floor(Math.min(uv.u0(), uv.u1())),
                                (int) Math.floor(Math.min(uv.v0(), uv.v1())), (int) Math.ceil(Math.max(uv.u0(), uv.u1())),
                                (int) Math.ceil(Math.max(uv.v0(), uv.v1())));
                    }
                }
            }
        }
        return used;
    }

    private static void mark(boolean[] used, int tw, int th, int x0, int y0, int x1, int y1) {
        for (int y = Math.max(0, y0); y < Math.min(th, y1); y++) {
            for (int x = Math.max(0, x0); x < Math.min(tw, x1); x++) {
                used[y * tw + x] = true;
            }
        }
    }

    /** Coin d'une place libre pour un cube de cette taille ; (0, 0) si la texture est pleine. */
    public static int[] free(ModelDefinition model, double sx, double sy, double sz) {
        int tw = model.textureWidth();
        int th = model.textureHeight();
        int[] size = boxSize(sx, sy, sz);
        boolean[] used = occupancy(model);
        for (int y = 0; y + size[1] <= th; y++) {
            next:
            for (int x = 0; x + size[0] <= tw; x++) {
                for (int j = 0; j < size[1]; j++) {
                    for (int i = 0; i < size[0]; i++) {
                        if (used[(y + j) * tw + x + i]) {
                            continue next;
                        }
                    }
                }
                return new int[] {x, y};
            }
        }
        return new int[] {0, 0};
    }

    /** Vrai si deux dépliages en boîte se recouvrent (contrôle du rangement). */
    public static boolean overlaps(ModelDefinition model) {
        int tw = model.textureWidth();
        boolean[] used = new boolean[tw * model.textureHeight()];
        for (Bone bone : model.bones()) {
            for (Cube cube : bone.cubes()) {
                if (!cube.boxUv()) {
                    continue;
                }
                int[] size = boxSize(cube.size().x(), cube.size().y(), cube.size().z());
                for (int y = cube.boxV(); y < cube.boxV() + size[1]; y++) {
                    for (int x = cube.boxU(); x < cube.boxU() + size[0]; x++) {
                        int at = y * tw + x;
                        if (at < 0 || at >= used.length || x >= tw || used[at]) {
                            return true;
                        }
                        used[at] = true;
                    }
                }
            }
        }
        return false;
    }

    private record Slot(String bone, int index, int w, int h) {}

    /**
     * Range tous les dépliages en boîte par étagères, du plus haut au plus bas ; la texture double tant que tout ne
     * tient pas (jusqu'à la borne du format). Les pixels de chaque cube sont recopiés à sa nouvelle place. Les cubes
     * à UV par face ne bougent pas, et aucun dépliage en boîte n'est rangé sur leurs rectangles. Une étape
     * d'annulation.
     */
    public static boolean repack(AtelierDoc doc) {
        ModelDefinition model = doc.model();
        List<Slot> slots = new ArrayList<>();
        for (Bone bone : model.bones()) {
            for (int i = 0; i < bone.cubes().size(); i++) {
                Cube cube = bone.cubes().get(i);
                if (cube.boxUv()) {
                    int[] size = boxSize(cube.size().x(), cube.size().y(), cube.size().z());
                    slots.add(new Slot(bone.name(), i, size[0], size[1]));
                }
            }
        }
        slots.sort(Comparator.comparingInt((Slot s) -> -s.h).thenComparingInt(s -> -s.w));
        // Rectangles tenus par les cubes à UV par face (pixels entiers) : les boîtes les contournent.
        List<int[]> held = new ArrayList<>();
        for (Bone bone : model.bones()) {
            for (Cube cube : bone.cubes()) {
                for (FaceUv uv : cube.faces().values()) {
                    int[] r = {(int) Math.floor(Math.min(uv.u0(), uv.u1())), (int) Math.floor(Math.min(uv.v0(), uv.v1())),
                            (int) Math.ceil(Math.max(uv.u0(), uv.u1())), (int) Math.ceil(Math.max(uv.v0(), uv.v1()))};
                    if (r[2] > r[0] && r[3] > r[1]) {
                        held.add(r);
                    }
                }
            }
        }
        int tw = model.textureWidth();
        int th = model.textureHeight();
        while (true) {
            java.util.Map<String, int[]> placed = new java.util.HashMap<>();
            int x = 0, y = 0, shelf = 0;
            // Bas du rectangle tenu le plus haut rencontré sur l'étagère : où reprendre si elle reste vide.
            int below = Integer.MAX_VALUE;
            boolean fits = true;
            for (Slot slot : slots) {
                while (fits) {
                    if (x + slot.w > tw) {
                        x = 0;
                        y = shelf > 0 ? y + shelf : below == Integer.MAX_VALUE ? y + 1 : Math.max(y + 1, below);
                        shelf = 0;
                        below = Integer.MAX_VALUE;
                    }
                    if (slot.w > tw || y + slot.h > th) {
                        fits = false;
                        break;
                    }
                    int[] hit = null;
                    for (int[] r : held) {
                        if (r[0] < x + slot.w && r[2] > x && r[1] < y + slot.h && r[3] > y) {
                            hit = r;
                            break;
                        }
                    }
                    if (hit == null) {
                        break;
                    }
                    // Place prise par une face : la boîte passe à droite de son rectangle.
                    x = hit[2];
                    below = Math.min(below, hit[3]);
                }
                if (!fits) {
                    break;
                }
                placed.put(slot.bone + "#" + slot.index, new int[] {x, y});
                x += slot.w;
                shelf = Math.max(shelf, slot.h);
            }
            if (fits) {
                apply(doc, placed, tw, th);
                return true;
            }
            if (tw >= ModelLimits.MAX_TEXTURE && th >= ModelLimits.MAX_TEXTURE) {
                return false;
            }
            if (tw <= th) {
                tw = Math.min(ModelLimits.MAX_TEXTURE, tw * 2);
            } else {
                th = Math.min(ModelLimits.MAX_TEXTURE, th * 2);
            }
        }
    }

    private static void apply(AtelierDoc doc, java.util.Map<String, int[]> placed, int tw, int th) {
        ModelDefinition model = doc.model();
        int ow = model.textureWidth();
        int oh = model.textureHeight();
        int[] old = doc.pixels();
        int[] pixels = new int[tw * th];
        List<Bone> bones = new ArrayList<>();
        for (Bone bone : model.bones()) {
            List<Cube> cubes = new ArrayList<>();
            for (int i = 0; i < bone.cubes().size(); i++) {
                Cube c = bone.cubes().get(i);
                int[] at = placed.get(bone.name() + "#" + i);
                if (at == null) {
                    cubes.add(c);
                    continue;
                }
                int[] size = boxSize(c.size().x(), c.size().y(), c.size().z());
                for (int y = 0; y < size[1]; y++) {
                    for (int x = 0; x < size[0]; x++) {
                        int sx = c.boxU() + x;
                        int sy = c.boxV() + y;
                        if (sx >= 0 && sy >= 0 && sx < ow && sy < oh) {
                            pixels[(at[1] + y) * tw + at[0] + x] = old[sy * ow + sx];
                        }
                    }
                }
                cubes.add(new Cube(c.name(), c.from(), c.size(), c.inflate(), c.pivot(), c.rotation(), c.mirror(),
                        at[0], at[1], c.faces()));
            }
            bones.add(new Bone(bone.name(), bone.parent(), bone.pivot(), bone.rotation(), bone.glow(), bone.visible(),
                    cubes));
        }
        // Les cubes à UV par face gardent leurs coordonnées : leurs pixels restent où ils étaient.
        for (Bone bone : model.bones()) {
            for (Cube c : bone.cubes()) {
                for (FaceUv uv : c.faces().values()) {
                    for (int y = (int) Math.min(uv.v0(), uv.v1()); y < Math.max(uv.v0(), uv.v1()); y++) {
                        for (int x = (int) Math.min(uv.u0(), uv.u1()); x < Math.max(uv.u0(), uv.u1()); x++) {
                            if (x >= 0 && y >= 0 && x < ow && y < oh && x < tw && y < th) {
                                pixels[y * tw + x] = old[y * ow + x];
                            }
                        }
                    }
                }
            }
        }
        doc.replace(new ModelDefinition(tw, th, bones), pixels);
    }

    /** Agrandit (ou réduit) la texture : l'image reste calée en haut à gauche. Refusé si un UV en sortirait. */
    public static boolean resize(AtelierDoc doc, int tw, int th) {
        ModelDefinition model = doc.model();
        if (tw < 16 || th < 16 || tw > ModelLimits.MAX_TEXTURE || th > ModelLimits.MAX_TEXTURE) {
            return false;
        }
        ModelDefinition next = new ModelDefinition(tw, th, model.bones());
        if (!com.arcadia.dungeon.core.model.ModelValidator.valid(next)) {
            return false;
        }
        int[] pixels = new int[tw * th];
        for (int y = 0; y < Math.min(th, model.textureHeight()); y++) {
            System.arraycopy(doc.pixels(), y * model.textureWidth(), pixels, y * tw, Math.min(tw, model.textureWidth()));
        }
        doc.replace(next, pixels);
        return true;
    }
}
