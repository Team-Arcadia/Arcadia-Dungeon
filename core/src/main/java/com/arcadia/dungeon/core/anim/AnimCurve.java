package com.arcadia.dungeon.core.anim;

import java.util.ArrayList;
import java.util.List;

/**
 * Courbe d'un canal : des clés sur des ticks entiers (une par tick), triées. Chaque clé porte l'interpolation du
 * segment qui la suit (palier, linéaire, courbe de Bézier) et deux poignées en décalage (temps, valeur). Par défaut
 * les poignées sont calculées « auto bornée » : plates sur un sommet ou un creux, pente limitée pour ne jamais
 * dépasser la valeur voisine. Avant la première clé et après la dernière, la valeur est tenue.
 *
 * <p>Objet d'édition : l'exécution ne lit jamais une courbe, seulement les échantillons de {@link CompiledClip}.
 */
public final class AnimCurve {

    public static final int STEP = 0;
    public static final int LINEAR = 1;
    public static final int BEZIER = 2;
    public static final String[] INTERP = {"step", "linear", "bezier"};

    public static final int AUTO_CLAMPED = 0;
    public static final int AUTO = 1;
    public static final int VECTOR = 2;
    public static final int FREE = 3;
    public static final int ALIGNED = 4;
    public static final String[] HANDLES = {"auto_clamped", "auto", "vector", "free", "aligned"};

    /** Une clé ; {@code lt ≤ 0 ≤ rt} sont les décalages en ticks des poignées gauche et droite. */
    public static final class Key {
        public int tick;
        public double value;
        public int interp = BEZIER;
        public int handle = AUTO_CLAMPED;
        public double lt, lv, rt, rv;

        public Key(int tick, double value) {
            this.tick = tick;
            this.value = value;
        }

        Key copy() {
            Key k = new Key(tick, value);
            k.interp = interp;
            k.handle = handle;
            k.lt = lt;
            k.lv = lv;
            k.rt = rt;
            k.rv = rv;
            return k;
        }
    }

    private final List<Key> keys = new ArrayList<>();

    public List<Key> keys() {
        return keys;
    }

    public boolean isEmpty() {
        return keys.isEmpty();
    }

    public AnimCurve copy() {
        AnimCurve c = new AnimCurve();
        for (Key k : keys) {
            c.keys.add(k.copy());
        }
        return c;
    }

    /** Rang de la dernière clé de tick ≤ {@code tick}, -1 s'il n'y en a pas (recherche dichotomique). */
    public int floor(double tick) {
        int lo = 0, hi = keys.size() - 1, found = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (keys.get(mid).tick <= tick) {
                found = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return found;
    }

    public Key at(int tick) {
        int i = floor(tick);
        return i >= 0 && keys.get(i).tick == tick ? keys.get(i) : null;
    }

    /** Pose ou remplace la clé du tick (jamais avant 0) ; une nouvelle clé hérite de l'interpolation de la précédente. */
    public Key set(int tick, double value) {
        tick = Math.max(0, tick);
        int i = floor(tick);
        Key k;
        if (i >= 0 && keys.get(i).tick == tick) {
            k = keys.get(i);
            k.value = value;
        } else {
            k = new Key(tick, value);
            if (i >= 0) {
                k.interp = keys.get(i).interp;
            }
            keys.add(i + 1, k);
        }
        recalc();
        return k;
    }

    public boolean remove(int tick) {
        Key k = at(tick);
        if (k == null) {
            return false;
        }
        keys.remove(k);
        recalc();
        return true;
    }

    /** Déplace une clé dans le temps ; une clé déjà présente à l'arrivée est remplacée. */
    public boolean move(int from, int to) {
        Key k = at(from);
        to = Math.max(0, to);
        if (k == null || from == to) {
            return k != null;
        }
        keys.remove(k);
        Key there = at(to);
        if (there != null) {
            keys.remove(there);
        }
        k.tick = to;
        keys.add(floor(to) + 1, k);
        recalc();
        return true;
    }

    /** Recalcule les poignées automatiques (un tiers de l'intervalle) ; à appeler après toute modification directe. */
    public void recalc() {
        int n = keys.size();
        for (int i = 0; i < n; i++) {
            Key k = keys.get(i);
            Key p = i > 0 ? keys.get(i - 1) : null;
            Key q = i < n - 1 ? keys.get(i + 1) : null;
            double dp = p == null ? 0 : k.tick - p.tick;
            double dq = q == null ? 0 : q.tick - k.tick;
            if (k.handle == FREE || k.handle == ALIGNED) {
                k.lt = Math.min(0, k.lt);
                k.rt = Math.max(0, k.rt);
                continue;
            }
            if (k.handle == VECTOR) {
                k.lt = -dp / 3;
                k.lv = p == null ? 0 : (p.value - k.value) / 3;
                k.rt = dq / 3;
                k.rv = q == null ? 0 : (q.value - k.value) / 3;
                continue;
            }
            double slope = 0;
            if (p != null && q != null) {
                double a = k.value - p.value, b = q.value - k.value;
                slope = (q.value - p.value) / (q.tick - p.tick);
                if (k.handle == AUTO_CLAMPED) {
                    if (a * b <= 0) {
                        slope = 0;
                    } else {
                        // La poignée (un tiers de l'intervalle) ne dépasse pas la valeur de la voisine.
                        double limit = Math.min(Math.abs(3 * a / dp), Math.abs(3 * b / dq));
                        slope = Math.signum(slope) * Math.min(Math.abs(slope), limit);
                    }
                }
            } else if (k.handle == AUTO && (p != null || q != null)) {
                slope = p != null ? (k.value - p.value) / dp : (q.value - k.value) / dq;
            }
            k.lt = -dp / 3;
            k.lv = -slope * dp / 3;
            k.rt = dq / 3;
            k.rv = slope * dq / 3;
        }
    }

    /** Valeur à un temps fractionnaire ; NaN si la courbe n'a aucune clé. */
    public double eval(double time) {
        int n = keys.size();
        if (n == 0) {
            return Double.NaN;
        }
        int i = floor(time);
        if (i < 0) {
            return keys.get(0).value;
        }
        Key a = keys.get(i);
        if (i == n - 1 || a.interp == STEP || time == a.tick) {
            return a.value;
        }
        Key b = keys.get(i + 1);
        double span = b.tick - a.tick;
        double u = (time - a.tick) / span;
        if (a.interp == LINEAR) {
            return a.value + (b.value - a.value) * u;
        }
        // Bézier cubique ; des poignées plus longues que le segment sont réduites : la courbe reste une fonction du temps.
        double rt = Math.max(0, a.rt), lt = Math.max(0, -b.lt);
        double rv = a.rv, lv = b.lv;
        if (rt + lt > span) {
            double f = span / (rt + lt);
            rt *= f;
            rv *= f;
            lt *= f;
            lv *= f;
        }
        double x1 = rt / span, x2 = 1 - lt / span;
        double s = u;
        for (int it = 0; it < 12; it++) {
            double x = bez(x1, x2, s) - u;
            if (Math.abs(x) < 1.0e-7) {
                break;
            }
            double d = 3 * (1 - s) * (1 - s) * x1 + 6 * (1 - s) * s * (x2 - x1) + 3 * s * s * (1 - x2);
            if (Math.abs(d) < 1.0e-9) {
                break;
            }
            s = Math.max(0, Math.min(1, s - x / d));
        }
        if (Math.abs(bez(x1, x2, s) - u) > 1.0e-6) {
            // Repli en bissection.
            double lo = 0, hi = 1;
            for (int it = 0; it < 40; it++) {
                s = (lo + hi) / 2;
                if (bez(x1, x2, s) < u) {
                    lo = s;
                } else {
                    hi = s;
                }
            }
        }
        double m = 1 - s;
        return m * m * m * a.value + 3 * m * m * s * (a.value + rv) + 3 * m * s * s * (b.value + lv) + s * s * s * b.value;
    }

    /** Abscisse d'une Bézier de points 0, x1, x2, 1. */
    private static double bez(double x1, double x2, double s) {
        double m = 1 - s;
        return 3 * m * m * s * x1 + 3 * m * s * s * x2 + s * s * s;
    }

    /** Lissage : chaque clé intérieure devient la moyenne 1/4, 1/2, 1/4 avec ses voisines. */
    public void smooth() {
        int n = keys.size();
        double[] v = new double[n];
        for (int i = 0; i < n; i++) {
            v[i] = i == 0 || i == n - 1 ? keys.get(i).value
                    : keys.get(i - 1).value / 4 + keys.get(i).value / 2 + keys.get(i + 1).value / 4;
        }
        for (int i = 0; i < n; i++) {
            keys.get(i).value = v[i];
        }
        recalc();
    }
}
