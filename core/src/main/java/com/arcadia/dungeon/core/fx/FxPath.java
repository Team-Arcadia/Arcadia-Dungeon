package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Trajectoire d'un calque : courbe de points (blocs, repère de l'effet : x à droite, y en haut, z devant) parcourue
 * pendant chaque exemplaire du calque, {@code loops} fois. Linéaire ou lisse (Catmull-Rom passant par les points),
 * ouverte ou fermée. {@code orient} : le calque tourne avec la tangente. {@code target} : quand le jeu fournit une
 * cible, l'axe z vise la cible et s'étire pour que le dernier point la touche ; sinon la courbe part devant. Immuable,
 * lecture sans allocation.
 */
public final class FxPath {

    public static final int MIN_POINTS = 2;
    public static final int MAX_POINTS = 16;
    /** Borne de chaque coordonnée, en blocs. */
    public static final float REACH = 32;
    public static final float MIN_LOOPS = 0.25f;
    public static final float MAX_LOOPS = 8;
    /** Préréglages : droite, arc, orbite, spirale, hélice. */
    public static final List<String> PRESETS = List.of("line", "arc", "orbit", "spiral", "helix");
    /** Réglages oui/non, dans l'ordre de l'éditeur. */
    public static final List<String> FLAGS = List.of("smooth", "closed", "orient", "target");

    public final boolean smooth;
    public final boolean closed;
    public final boolean orient;
    public final boolean target;
    public final float loops;
    private final float[] p;

    public FxPath(float[] points, boolean smooth, boolean closed, boolean orient, boolean target, float loops) {
        int n = Math.max(MIN_POINTS, Math.min(MAX_POINTS, points == null ? 0 : points.length / 3));
        this.p = new float[n * 3];
        for (int i = 0; i < p.length; i++) {
            float v = points != null && i < points.length ? points[i] : i == p.length - 1 ? 1 : 0;
            // Au millième de bloc : la courbe relue d'un fichier est la même que celle écrite.
            p[i] = Float.isFinite(v) ? round(Math.max(-REACH, Math.min(REACH, v))) : 0;
        }
        this.smooth = smooth;
        this.closed = closed && n > 2;
        this.orient = orient;
        this.target = target;
        this.loops = Float.isFinite(loops) ? Math.max(MIN_LOOPS, Math.min(MAX_LOOPS, loops)) : 1;
    }

    public int count() {
        return p.length / 3;
    }

    public float x(int i) {
        return p[i * 3];
    }

    public float y(int i) {
        return p[i * 3 + 1];
    }

    public float z(int i) {
        return p[i * 3 + 2];
    }

    /** Copie des coordonnées (x, y, z à la suite). */
    public float[] points() {
        return p.clone();
    }

    /** Avancée sur la courbe (0 à 1) à {@code local} ticks d'un exemplaire long de {@code span} ticks. */
    public float progress(float local, int span) {
        float u = local / Math.max(1, span) * loops;
        float f = u - (float) Math.floor(u);
        // Au bout de l'exemplaire (l'arrivée d'un effet lancé) : le bout de la courbe, pas son départ.
        return f == 0 && local >= Math.max(1, span) ? 1 : f;
    }

    /** Point de la courbe à l'avancée {@code u} (0 à 1) dans {@code out} (au moins trois cases). */
    public void sample(float u, float[] out) {
        int n = count();
        int segs = closed ? n : n - 1;
        float s = Math.max(0, Math.min(1, u)) * segs;
        int i = Math.min(segs - 1, (int) s);
        float f = s - i;
        for (int c = 0; c < 3; c++) {
            float p1 = at(i, c);
            float p2 = at(i + 1, c);
            if (!smooth) {
                out[c] = p1 + (p2 - p1) * f;
                continue;
            }
            float p0 = at(i - 1, c);
            float p3 = at(i + 2, c);
            float f2 = f * f;
            float f3 = f2 * f;
            out[c] = 0.5f * (2 * p1 + (p2 - p0) * f + (2 * p0 - 5 * p1 + 4 * p2 - p3) * f2
                    + (3 * p1 - p0 - 3 * p2 + p3) * f3);
        }
    }

    /** Direction de la courbe à l'avancée {@code u}, non normée, dans {@code out} (différence courte). */
    public void tangent(float u, float[] out, float[] scratch) {
        float a = Math.max(0, u - 0.01f);
        float b = Math.min(1, u + 0.01f);
        if (closed) {
            a = u - 0.01f < 0 ? u - 0.01f + 1 : u - 0.01f;
            b = u + 0.01f > 1 ? u + 0.01f - 1 : u + 0.01f;
        }
        sample(a, scratch);
        sample(b, out);
        for (int c = 0; c < 3; c++) {
            out[c] -= scratch[c];
        }
    }

    /** Portée devant (z du dernier point), sur laquelle la courbe s'étire vers une cible ; 0 si fermée. */
    public float reach() {
        return closed ? 0 : z(count() - 1);
    }

    private float at(int i, int c) {
        int n = count();
        int k = closed ? Math.floorMod(i, n) : Math.max(0, Math.min(n - 1, i));
        return p[k * 3 + c];
    }

    // ---------------------------------------------------------------- édition

    /** Point {@code i} déplacé. */
    public FxPath move(int i, float x, float y, float z) {
        float[] q = points();
        if (i >= 0 && i < count()) {
            q[i * 3] = x;
            q[i * 3 + 1] = y;
            q[i * 3 + 2] = z;
        }
        return new FxPath(q, smooth, closed, orient, target, loops);
    }

    /** Point ajouté au milieu du segment qui suit {@code i} (ou prolongé après le dernier). */
    public FxPath insert(int i) {
        int n = count();
        if (n >= MAX_POINTS || i < 0 || i >= n) {
            return this;
        }
        float[] q = new float[(n + 1) * 3];
        System.arraycopy(p, 0, q, 0, (i + 1) * 3);
        System.arraycopy(p, (i + 1) * 3, q, (i + 2) * 3, (n - i - 1) * 3);
        for (int c = 0; c < 3; c++) {
            float a = at(i, c);
            float b = i + 1 < n || closed ? at(i + 1, c) : 2 * a - at(i - 1, c);
            q[(i + 1) * 3 + c] = (a + b) / 2;
        }
        return new FxPath(q, smooth, closed, orient, target, loops);
    }

    /** Point {@code i} retiré (deux points au moins restent). */
    public FxPath remove(int i) {
        int n = count();
        if (n <= MIN_POINTS || i < 0 || i >= n) {
            return this;
        }
        float[] q = new float[(n - 1) * 3];
        System.arraycopy(p, 0, q, 0, i * 3);
        System.arraycopy(p, (i + 1) * 3, q, i * 3, (n - i - 1) * 3);
        return new FxPath(q, smooth, closed, orient, target, loops);
    }

    /** Réglage changé : {@link #FLAGS} ({@code true}/{@code false}), {@code loops}, ou {@code points} au format MCP. */
    public FxPath with(String name, String value) {
        String v = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        boolean on = v.equals("true") || v.equals("1") || v.equals("on") || v.equals("yes");
        return switch (name) {
            case "smooth" -> new FxPath(p, on, closed, orient, target, loops);
            case "closed" -> new FxPath(p, smooth, on, orient, target, loops);
            case "orient" -> new FxPath(p, smooth, closed, on, target, loops);
            case "target" -> new FxPath(p, smooth, closed, orient, on, loops);
            case "loops" -> new FxPath(p, smooth, closed, orient, target, Float.parseFloat(v));
            case "points" -> new FxPath(parsePoints(v), smooth, closed, orient, target, loops);
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** {@code "x,y,z; x,y,z; ..."} ; refuse moins de deux ou plus de {@value #MAX_POINTS} points. */
    public static float[] parsePoints(String text) {
        String[] parts = text.split(";");
        if (parts.length < MIN_POINTS || parts.length > MAX_POINTS) {
            throw new IllegalArgumentException("points: " + MIN_POINTS + ".." + MAX_POINTS);
        }
        float[] out = new float[parts.length * 3];
        for (int i = 0; i < parts.length; i++) {
            String[] xyz = parts[i].strip().split(",");
            if (xyz.length != 3) {
                throw new IllegalArgumentException("point " + i + ": x,y,z");
            }
            for (int c = 0; c < 3; c++) {
                out[i * 3 + c] = Float.parseFloat(xyz[c].strip());
            }
        }
        return out;
    }

    /** Préréglage ({@link #PRESETS}) ; nom inconnu : arc. */
    public static FxPath preset(String name) {
        return switch (name == null ? "" : name) {
            case "line" -> new FxPath(new float[] {0, 1, 0, 0, 1, 6}, false, false, true, true, 1);
            case "orbit" -> ring(10, 1.6f, 1, 0, 1, false, true);
            case "spiral" -> {
                float[] q = new float[14 * 3];
                for (int i = 0; i < 14; i++) {
                    double a = i * Math.PI / 3.5;
                    float r = 0.2f + i * 0.17f;
                    q[i * 3] = (float) (Math.sin(a) * r);
                    q[i * 3 + 1] = 0.3f;
                    q[i * 3 + 2] = (float) (Math.cos(a) * r);
                }
                yield new FxPath(q, true, false, true, false, 1);
            }
            case "helix" -> ring(16, 1, 0.2f, 0.2f, 3, true, false);
            default -> new FxPath(new float[] {0, 1, 0, 0, 2.6f, 2.5f, 0, 1, 5}, true, false, true, true, 1);
        };
    }

    /** Cercle de {@code n} points (fermé), ou hélice qui monte de {@code rise} par point sur {@code turns} tours. */
    private static FxPath ring(int n, float radius, float y, float rise, int turns, boolean helix, boolean closed) {
        float[] q = new float[n * 3];
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i * turns / (helix ? n - 1 : n);
            q[i * 3] = (float) (Math.sin(a) * radius);
            q[i * 3 + 1] = y + rise * i;
            q[i * 3 + 2] = (float) (Math.cos(a) * radius);
        }
        return new FxPath(q, true, closed, true, false, 1);
    }

    // ---------------------------------------------------------------- JSON

    /** Lecture stricte de l'objet {@code path}. */
    static FxPath read(JsonFields f) {
        List<float[]> pts = f.objects("points", pf -> new float[] {
                FxEffectJson.real(pf, "x", 0, -REACH, REACH), FxEffectJson.real(pf, "y", 0, -REACH, REACH),
                FxEffectJson.real(pf, "z", 0, -REACH, REACH)});
        if (pts.size() < MIN_POINTS || pts.size() > MAX_POINTS) {
            throw f.error("points", Problem.of("fx_path_points", MIN_POINTS, MAX_POINTS));
        }
        float[] q = new float[pts.size() * 3];
        for (int i = 0; i < pts.size(); i++) {
            System.arraycopy(pts.get(i), 0, q, i * 3, 3);
        }
        boolean smooth = f.has("smooth") && f.bool("smooth");
        boolean closed = f.has("closed") && f.bool("closed");
        boolean orient = f.has("orient") && f.bool("orient");
        boolean target = f.has("target") && f.bool("target");
        float loops = FxEffectJson.real(f, "loops", 1, MIN_LOOPS, MAX_LOOPS);
        return new FxPath(q, smooth, closed, orient, target, loops);
    }

    /** Écriture : les réglages par défaut (faux, un tour) sont omis. */
    JsonObject json() {
        JsonObject out = new JsonObject();
        JsonArray pts = new JsonArray();
        for (int i = 0; i < count(); i++) {
            JsonObject pt = new JsonObject();
            pt.addProperty("x", round(x(i)));
            pt.addProperty("y", round(y(i)));
            pt.addProperty("z", round(z(i)));
            pts.add(pt);
        }
        out.add("points", pts);
        if (smooth) {
            out.addProperty("smooth", true);
        }
        if (closed) {
            out.addProperty("closed", true);
        }
        if (orient) {
            out.addProperty("orient", true);
        }
        if (target) {
            out.addProperty("target", true);
        }
        if (loops != 1) {
            out.addProperty("loops", loops);
        }
        return out;
    }

    private static float round(float v) {
        return Math.round(v * 1000) / 1000f;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof FxPath other && smooth == other.smooth && closed == other.closed && orient == other.orient
                && target == other.target && loops == other.loops && Arrays.equals(p, other.p);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(p) * 31 + (smooth ? 1 : 0) + (closed ? 2 : 0) + (orient ? 4 : 0) + (target ? 8 : 0);
    }
}
