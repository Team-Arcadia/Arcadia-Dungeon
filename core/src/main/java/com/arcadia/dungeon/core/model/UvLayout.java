package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dépliage UV à la main : les faces des cubes vues comme des îles sur la texture (UV boîte déplié en six faces),
 * leurs chevauchements, leur densité de texels (pixels de texture par pixel de modèle), et les gestes sur une face :
 * déplacer, redimensionner, tourner par quarts, retourner, accrocher, aligner, répartir, ranger une sélection autour
 * des îles verrouillées. Fonctions pures ; l'Atelier les applique en une étape d'annulation.
 */
public final class UvLayout {

    private UvLayout() {}

    /** Une face de cube sur la texture : rectangle (u0 ≤ u1, v0 ≤ v1) en pixels et taille de la face sur le modèle. */
    public record Island(String bone, int cube, Face face, double u0, double v0, double u1, double v1,
                         double modelW, double modelH, int rotation) {

        public String key() {
            return bone + "/" + cube;
        }

        public double width() {
            return u1 - u0;
        }

        public double height() {
            return v1 - v0;
        }

        /** Pixels de texture par pixel de modèle (moyenne des deux axes, quart de tour pris en compte). */
        public double density() {
            boolean turned = rotation % 180 != 0;
            double du = width() / Math.max(1e-9, turned ? modelH : modelW);
            double dv = height() / Math.max(1e-9, turned ? modelW : modelH);
            return (du + dv) / 2;
        }

        public boolean intersects(Island o) {
            return Math.min(u1, o.u1) - Math.max(u0, o.u0) > 1e-6 && Math.min(v1, o.v1) - Math.max(v0, o.v0) > 1e-6;
        }
    }

    private static int px(double size) {
        return Math.max(1, (int) Math.ceil(size - 1e-6));
    }

    /**
     * Emprise du dépliage en boîte d'un cube, en pixels entiers à partir de son coin : largeur 2 × (x + z), hauteur
     * z + y, chaque côté arrondi au pixel supérieur (un pixel au moins), comme {@link #faces(Cube)} le déplie.
     */
    public static int[] boxExtent(Cube c) {
        int w = px(c.size().x()), h = px(c.size().y()), d = px(c.size().z());
        return new int[] {2 * (w + d), d + h};
    }

    /** Les six rectangles du dépliage en boîte (ordre et orientation de Minecraft) ; déjà par face : inchangé. */
    public static Map<Face, FaceUv> faces(Cube c) {
        if (!c.boxUv()) {
            return c.faces();
        }
        int w = px(c.size().x()), h = px(c.size().y()), d = px(c.size().z());
        int u = c.boxU(), v = c.boxV();
        Map<Face, FaceUv> faces = new EnumMap<>(Face.class);
        faces.put(Face.EAST, new FaceUv(u, v + d, u + d, v + d + h, 0));
        faces.put(Face.NORTH, new FaceUv(u + d, v + d, u + d + w, v + d + h, 0));
        faces.put(Face.WEST, new FaceUv(u + d + w, v + d, u + d + w + d, v + d + h, 0));
        faces.put(Face.SOUTH, new FaceUv(u + d + w + d, v + d, u + d + w + d + w, v + d + h, 0));
        faces.put(Face.UP, new FaceUv(u + d + w, v + d, u + d, v, 0));
        faces.put(Face.DOWN, new FaceUv(u + d + w + w, v, u + d + w, v + d, 0));
        return faces;
    }

    /** Le cube passé en UV par face (mêmes rectangles que sa boîte). */
    public static Cube toFaces(Cube c) {
        return c.boxUv() ? withFaces(c, faces(c)) : c;
    }

    public static Cube withFaces(Cube c, Map<Face, FaceUv> faces) {
        return new Cube(c.name(), c.from(), c.size(), c.inflate(), c.pivot(), c.rotation(), c.mirror(), -1, -1, faces);
    }

    private static double[] modelSize(Cube c, Face f) {
        return switch (f) {
            case NORTH, SOUTH -> new double[] {c.size().x(), c.size().y()};
            case EAST, WEST -> new double[] {c.size().z(), c.size().y()};
            default -> new double[] {c.size().x(), c.size().z()};
        };
    }

    public static Island island(String bone, int index, Cube c, Face f, FaceUv uv) {
        double[] m = modelSize(c, f);
        return new Island(bone, index, f, Math.min(uv.u0(), uv.u1()), Math.min(uv.v0(), uv.v1()),
                Math.max(uv.u0(), uv.u1()), Math.max(uv.v0(), uv.v1()), m[0], m[1], uv.rotation());
    }

    /** Toutes les îles du modèle (faces de taille nulle comprises : elles ne chevauchent rien). */
    public static List<Island> islands(ModelDefinition model) {
        List<Island> out = new ArrayList<>();
        for (Bone bone : model.bones()) {
            for (int i = 0; i < bone.cubes().size(); i++) {
                Cube c = bone.cubes().get(i);
                for (Map.Entry<Face, FaceUv> e : faces(c).entrySet()) {
                    out.add(island(bone.name(), i, c, e.getKey(), e.getValue()));
                }
            }
        }
        return out;
    }

    /**
     * Paires de faces distinctes qui se recouvrent (aire non nulle), dans l'ordre des îles. Balayage par bord gauche :
     * une île n'est comparée qu'à celles qui commencent avant son bord droit, pas à toutes les autres.
     */
    public static List<Island[]> overlaps(List<Island> islands) {
        int n = islands.size();
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
        }
        java.util.Arrays.sort(order, java.util.Comparator.comparingDouble(i -> islands.get(i).u0()));
        List<long[]> pairs = new ArrayList<>();
        for (int p = 0; p < n; p++) {
            Island a = islands.get(order[p]);
            for (int q = p + 1; q < n && islands.get(order[q]).u0() < a.u1(); q++) {
                Island b = islands.get(order[q]);
                if (a.intersects(b) && !(a.key().equals(b.key()) && a.face() == b.face())) {
                    pairs.add(new long[] {Math.min(order[p], order[q]), Math.max(order[p], order[q])});
                }
            }
        }
        pairs.sort(java.util.Comparator.<long[]>comparingLong(pair -> pair[0]).thenComparingLong(pair -> pair[1]));
        List<Island[]> out = new ArrayList<>();
        for (long[] pair : pairs) {
            out.add(new Island[] {islands.get((int) pair[0]), islands.get((int) pair[1])});
        }
        return out;
    }

    /** Densité médiane des îles non vides (référence des écarts). */
    public static double medianDensity(List<Island> islands) {
        List<Double> values = new ArrayList<>();
        for (Island i : islands) {
            if (i.modelW() > 0 && i.modelH() > 0 && i.width() > 0 && i.height() > 0) {
                values.add(i.density());
            }
        }
        if (values.isEmpty()) {
            return 0;
        }
        values.sort(Double::compare);
        int n = values.size();
        return n % 2 == 1 ? values.get(n / 2) : (values.get(n / 2 - 1) + values.get(n / 2)) / 2;
    }

    /** Écart relatif de densité d'une île à la référence (0 : égale ; 0,5 : 50 % de plus). */
    public static double deviation(Island island, double reference) {
        return reference <= 0 ? 0 : island.density() / reference - 1;
    }

    // ---------------------------------------------------------------- gestes sur une face

    public static FaceUv move(FaceUv f, double du, double dv) {
        return new FaceUv(f.u0() + du, f.v0() + dv, f.u1() + du, f.v1() + dv, f.rotation());
    }

    /** Redimensionne depuis le coin haut-gauche (sens de retournement gardé). */
    public static FaceUv resize(FaceUv f, double w, double h) {
        double su = f.u1() >= f.u0() ? 1 : -1, sv = f.v1() >= f.v0() ? 1 : -1;
        double u0 = Math.min(f.u0(), f.u1()), v0 = Math.min(f.v0(), f.v1());
        return su > 0 ? sv > 0 ? new FaceUv(u0, v0, u0 + w, v0 + h, f.rotation())
                : new FaceUv(u0, v0 + h, u0 + w, v0, f.rotation())
                : sv > 0 ? new FaceUv(u0 + w, v0, u0, v0 + h, f.rotation())
                : new FaceUv(u0 + w, v0 + h, u0, v0, f.rotation());
    }

    public static FaceUv rotate(FaceUv f, int quarters) {
        return new FaceUv(f.u0(), f.v0(), f.u1(), f.v1(), ((f.rotation() + 90 * quarters) % 360 + 360) % 360);
    }

    public static FaceUv flip(FaceUv f, boolean horizontal) {
        return horizontal ? new FaceUv(f.u1(), f.v0(), f.u0(), f.v1(), f.rotation())
                : new FaceUv(f.u0(), f.v1(), f.u1(), f.v0(), f.rotation());
    }

    /** Coins arrondis au pixel. */
    public static FaceUv snap(FaceUv f) {
        return new FaceUv(Math.round(f.u0()), Math.round(f.v0()), Math.round(f.u1()), Math.round(f.v1()), f.rotation());
    }

    /**
     * Accroche aux autres îles : si un bord est à moins de {@code reach} pixels d'un bord d'une autre île, la face est
     * décalée pour les faire coïncider (sans changer sa taille).
     */
    public static FaceUv snapTo(FaceUv f, Collection<Island> others, double reach) {
        double u0 = Math.min(f.u0(), f.u1()), u1 = Math.max(f.u0(), f.u1());
        double v0 = Math.min(f.v0(), f.v1()), v1 = Math.max(f.v0(), f.v1());
        double bestU = reach + 1, bestV = reach + 1;
        for (Island o : others) {
            for (double mine : new double[] {u0, u1}) {
                for (double theirs : new double[] {o.u0(), o.u1()}) {
                    if (Math.abs(theirs - mine) < Math.abs(bestU) && Math.abs(theirs - mine) <= reach) {
                        bestU = theirs - mine;
                    }
                }
            }
            for (double mine : new double[] {v0, v1}) {
                for (double theirs : new double[] {o.v0(), o.v1()}) {
                    if (Math.abs(theirs - mine) < Math.abs(bestV) && Math.abs(theirs - mine) <= reach) {
                        bestV = theirs - mine;
                    }
                }
            }
        }
        return move(f, Math.abs(bestU) <= reach ? bestU : 0, Math.abs(bestV) <= reach ? bestV : 0);
    }

    /** Taille de la face qui donne la densité {@code target} (pixels de texture par pixel de modèle). */
    public static FaceUv toDensity(FaceUv f, Island island, double target) {
        boolean turned = f.rotation() % 180 != 0;
        double w = Math.max(1, Math.round((turned ? island.modelH() : island.modelW()) * target));
        double h = Math.max(1, Math.round((turned ? island.modelW() : island.modelH()) * target));
        return resize(f, w, h);
    }

    /**
     * Alignement des rectangles {@code rects} ({@code u0, v0, u1, v1}) : {@code left}, {@code right}, {@code top},
     * {@code bottom}, {@code hcenter}, {@code vcenter} ; rend les décalages {@code du, dv} de chacun.
     */
    public static double[][] align(List<double[]> rects, String mode) {
        double minU = Double.MAX_VALUE, minV = Double.MAX_VALUE, maxU = -Double.MAX_VALUE, maxV = -Double.MAX_VALUE;
        for (double[] r : rects) {
            minU = Math.min(minU, r[0]);
            minV = Math.min(minV, r[1]);
            maxU = Math.max(maxU, r[2]);
            maxV = Math.max(maxV, r[3]);
        }
        double[][] out = new double[rects.size()][2];
        for (int i = 0; i < rects.size(); i++) {
            double[] r = rects.get(i);
            switch (mode) {
                case "left" -> out[i][0] = minU - r[0];
                case "right" -> out[i][0] = maxU - r[2];
                case "top" -> out[i][1] = minV - r[1];
                case "bottom" -> out[i][1] = maxV - r[3];
                case "hcenter" -> out[i][0] = Math.round((minU + maxU) / 2 - (r[0] + r[2]) / 2);
                case "vcenter" -> out[i][1] = Math.round((minV + maxV) / 2 - (r[1] + r[3]) / 2);
                default -> throw new IllegalArgumentException("alignement inconnu : " + mode);
            }
        }
        return out;
    }

    /** Répartit les rectangles à intervalles égaux sur l'axe horizontal ({@code true}) ou vertical, dans leur ordre. */
    public static double[][] distribute(List<double[]> rects, boolean horizontal) {
        int n = rects.size();
        double[][] out = new double[n][2];
        if (n < 3) {
            return out;
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            order.add(i);
        }
        int a = horizontal ? 0 : 1;
        order.sort((x, y) -> Double.compare(rects.get(x)[a], rects.get(y)[a]));
        double total = 0;
        for (double[] r : rects) {
            total += r[a + 2] - r[a];
        }
        double start = rects.get(order.get(0))[a], end = rects.get(order.get(n - 1))[a + 2];
        double gap = (end - start - total) / (n - 1), at = start;
        for (int k : order) {
            double[] r = rects.get(k);
            out[k][a] = Math.round(at - r[a]);
            at += r[a + 2] - r[a] + gap;
        }
        return out;
    }

    /**
     * Place en UV boîte les cubes {@code selected} (clés {@code os/indice}) dans la texture, sans recouvrir les îles
     * des autres cubes (dont les verrouillées) ; rend la position {@code u, v} de chacun, ou {@code null} si la place
     * manque. Les plus grands d'abord.
     */
    public static Map<String, int[]> pack(ModelDefinition model, Set<String> selected, int tw, int th) {
        boolean[] used = new boolean[tw * th];
        List<Object[]> todo = new ArrayList<>();
        for (Island i : islands(model)) {
            if (!selected.contains(i.key())) {
                mark(used, tw, th, (int) Math.floor(i.u0()), (int) Math.floor(i.v0()), (int) Math.ceil(i.u1()),
                        (int) Math.ceil(i.v1()));
            }
        }
        for (Bone bone : model.bones()) {
            for (int k = 0; k < bone.cubes().size(); k++) {
                if (selected.contains(bone.name() + "/" + k)) {
                    Cube c = bone.cubes().get(k);
                    int w = px(c.size().x()), h = px(c.size().y()), d = px(c.size().z());
                    todo.add(new Object[] {bone.name() + "/" + k, 2 * (d + w), d + h});
                }
            }
        }
        todo.sort((x, y) -> Integer.compare((int) y[1] * (int) y[2], (int) x[1] * (int) x[2]));
        Map<String, int[]> out = new java.util.LinkedHashMap<>();
        for (Object[] t : todo) {
            int bw = (int) t[1], bh = (int) t[2];
            int[] at = free(used, tw, th, bw, bh);
            if (at == null) {
                return null;
            }
            mark(used, tw, th, at[0], at[1], at[0] + bw, at[1] + bh);
            out.put((String) t[0], at);
        }
        return out;
    }

    private static void mark(boolean[] used, int tw, int th, int x0, int y0, int x1, int y1) {
        for (int y = Math.max(0, y0); y < Math.min(th, y1); y++) {
            for (int x = Math.max(0, x0); x < Math.min(tw, x1); x++) {
                used[y * tw + x] = true;
            }
        }
    }

    private static int[] free(boolean[] used, int tw, int th, int w, int h) {
        for (int y = 0; y + h <= th; y++) {
            for (int x = 0; x + w <= tw; x++) {
                if (fits(used, tw, x, y, w, h)) {
                    return new int[] {x, y};
                }
            }
        }
        return null;
    }

    private static boolean fits(boolean[] used, int tw, int x, int y, int w, int h) {
        for (int j = y; j < y + h; j++) {
            for (int i = x; i < x + w; i++) {
                if (used[j * tw + i]) {
                    return false;
                }
            }
        }
        return true;
    }
}
