package com.arcadia.dungeon.core.anim;

import java.util.PriorityQueue;

/**
 * Cuisson d'un mouvement en clés linéaires rapprochées, pour les formats qui ne savent pas dire une courbe de Bézier
 * à poignées (export Bedrock) ou une expression (import Molang). Le mouvement est connu tick par tick ; on ne garde
 * que les ticks nécessaires : le segment le plus éloigné de sa corde est coupé à son pire tick, jusqu'à ce que
 * l'écart soit partout sous la tolérance ou que le plafond de clés soit atteint.
 *
 * <p>Les clés tombent sur des ticks entiers (20 par seconde) : entre deux ticks voisins, l'écart qui reste est celui
 * d'une corde d'un tick, que la tolérance ne peut pas réduire.
 */
public final class BezierBake {

    /** Écart toléré par défaut, en degrés (rotation) ou en pixels (position). */
    public static final double DEFAULT_TOLERANCE = 0.05;
    /** Clés ajoutées au plus par canal d'un os (rotation, position ou échelle) et par clip. */
    public static final int MAX_ADDED = 1024;
    /** Une échelle se juge plus finement : tolérance divisée par ce nombre. */
    public static final double SCALE_DIVIDER = 20;

    private BezierBake() {}

    /** Tolérance d'un groupe de canaux (0 rotation, 1 position, 2 échelle) ; jamais sous un plancher numérique. */
    public static double tolerance(int group, double tolerance) {
        double t = Double.isFinite(tolerance) ? Math.max(1.0e-4, tolerance) : DEFAULT_TOLERANCE;
        return group == 2 ? t / SCALE_DIVIDER : t;
    }

    /** Un segment {@code [lo, hi]} et son pire tick. */
    private record Span(int lo, int hi, int worst, double error) {}

    /**
     * Ticks à garder. {@code values[i]} est la valeur (un nombre par axe) au tick {@code i} ; le premier et le
     * dernier sont toujours gardés.
     *
     * @param budget clés ajoutées au plus (hors extrémités)
     * @return pour chaque tick, vrai s'il porte une clé
     */
    public static boolean[] pick(double[][] values, double tolerance, int budget) {
        int n = values.length;
        boolean[] keep = new boolean[n];
        if (n == 0) {
            return keep;
        }
        keep[0] = true;
        keep[n - 1] = true;
        PriorityQueue<Span> queue = new PriorityQueue<>((a, b) -> Double.compare(b.error(), a.error()));
        queue.add(span(values, 0, n - 1));
        while (budget > 0 && !queue.isEmpty()) {
            Span s = queue.poll();
            if (s.error() <= tolerance) {
                break;
            }
            keep[s.worst()] = true;
            budget--;
            queue.add(span(values, s.lo(), s.worst()));
            queue.add(span(values, s.worst(), s.hi()));
        }
        return keep;
    }

    private static Span span(double[][] values, int lo, int hi) {
        int worst = lo;
        double error = 0;
        for (int i = lo + 1; i < hi; i++) {
            double u = (double) (i - lo) / (hi - lo);
            for (int axis = 0; axis < values[i].length; axis++) {
                double chord = values[lo][axis] + (values[hi][axis] - values[lo][axis]) * u;
                double e = Math.abs(values[i][axis] - chord);
                if (e > error) {
                    error = e;
                    worst = i;
                }
            }
        }
        return new Span(lo, hi, worst, error);
    }

    /** Natures d'un segment entre deux clés voisines, à l'export. */
    public static final int STEP = 0, LINEAR = 1, CURVE = 2, BAKE = 3;

    /**
     * Nature de chaque segment d'un groupe de canaux ({@code ticks} : ses clés, celle qui représente chaque tick).
     * Une courbe automatique n'est gardée telle quelle ({@link #CURVE}) que si ses voisines le sont aussi ou sont
     * des paliers : la clé {@code catmullrom} qui la borde courberait un voisin linéaire, et la tangente
     * automatique de sa clé commune avec un segment cuit changerait (son voisin ne serait plus la même clé).
     */
    public static int[] kinds(AnimClip clip, String bone, int group, java.util.TreeMap<Integer, AnimCurve.Key> ticks) {
        int[] kinds = new int[Math.max(0, ticks.size() - 1)];
        int i = 0;
        for (java.util.Map.Entry<Integer, AnimCurve.Key> t : ticks.entrySet()) {
            if (i < kinds.length) {
                kinds[i] = needed(clip, bone, group, t.getKey()) ? BAKE
                        : nature(clip, bone, group, t.getKey(), ticks.higherKey(t.getKey()));
            }
            i++;
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (i = 0; i < kinds.length; i++) {
                boolean left = i > 0 && (kinds[i - 1] == LINEAR || kinds[i - 1] == BAKE);
                boolean right = i < kinds.length - 1 && (kinds[i + 1] == LINEAR || kinds[i + 1] == BAKE);
                if (kinds[i] == CURVE && (left || right)) {
                    kinds[i] = BAKE;
                    changed = true;
                }
            }
        }
        return kinds;
    }

    /** Un axe qui ne bouge pas sur le segment : il s'accorde d'un palier comme d'une droite. */
    private static final int STILL = -1;

    /**
     * Nature du segment {@code [from, to]} d'un groupe dont une seule couche porte les clés, jugée sur ses trois
     * axes (Bedrock n'a qu'une clé pour les trois) : palier, droite ou courbe automatique si tous les axes qui
     * bougent s'accordent, {@link #BAKE} sinon (un axe en palier à côté d'un axe linéaire, une droite à côté d'une
     * courbe, une clé qu'un seul axe porte au milieu d'une courbe).
     */
    private static int nature(AnimClip clip, String bone, int group, int from, int to) {
        int found = STILL;
        boolean still = false;
        for (AnimClip.Layer l : clip.layers) {
            for (int axis = 0; axis < 3; axis++) {
                AnimCurve c = l.curve(bone, group * 3 + axis, false);
                if (c == null || c.isEmpty()) {
                    continue;
                }
                int own = axis(c, from, to);
                if (own == BAKE) {
                    return BAKE;
                }
                if (own == STILL) {
                    still = true;
                } else if (found != STILL && found != own) {
                    return BAKE;
                } else {
                    found = own;
                }
            }
        }
        if (found == CURVE && still) {
            // La clé « catmullrom » courberait aussi l'axe immobile.
            return BAKE;
        }
        return found == STILL ? LINEAR : found;
    }

    /** Nature d'un axe sur le segment {@code [from, to]} du groupe (ses propres clés peuvent être plus espacées). */
    private static int axis(AnimCurve c, int from, int to) {
        int i = c.floor(from);
        if (i < 0 || i >= c.keys().size() - 1) {
            // Avant la première clé ou après la dernière : la valeur est tenue.
            return STILL;
        }
        AnimCurve.Key a = c.keys().get(i);
        AnimCurve.Key b = c.keys().get(i + 1);
        if (a.interp == AnimCurve.STEP) {
            // Le saut tombe au bout du segment, ou plus loin : l'axe ne bouge alors pas ici.
            return b.tick == to ? STEP : STILL;
        }
        if (a.interp == AnimCurve.LINEAR) {
            // Un morceau de droite reste une droite, même entre deux clés d'un autre axe.
            return a.value == b.value ? STILL : LINEAR;
        }
        // Courbe : dite par Bedrock seulement si ses deux clés sont celles du segment.
        return a.tick == from && b.tick == to ? CURVE : BAKE;
    }

    /**
     * Le segment qui part du tick {@code from} d'un groupe de canaux d'un os doit-il être cuit ?
     * Oui si plusieurs couches s'y mélangent, ou si une courbe de Bézier y a une poignée que Bedrock ne sait pas
     * dire (tout sauf « auto », qui s'écrit {@code catmullrom}). Linéaire, palier et courbe auto restent tels quels.
     */
    public static boolean needed(AnimClip clip, String bone, int group, int from) {
        AnimClip.Layer only = null;
        for (AnimClip.Layer l : clip.layers) {
            AnimCurve[] curves = l.bones.get(bone);
            if (curves == null || curves[group * 3] == null && curves[group * 3 + 1] == null
                    && curves[group * 3 + 2] == null) {
                continue;
            }
            if (only != null) {
                return true;
            }
            only = l;
        }
        if (only == null) {
            return false;
        }
        if (only.additive || only.weight < 1 || !clip.active(only) || !only.mask.isEmpty()) {
            // Une couche seule mais pondérée, additive, muette ou masquée : la valeur jouée n'est pas celle des clés.
            return true;
        }
        for (int axis = 0; axis < 3; axis++) {
            AnimCurve c = only.curve(bone, group * 3 + axis, false);
            if (c == null) {
                continue;
            }
            int i = c.floor(from);
            if (i < 0 || i >= c.keys().size() - 1) {
                continue;
            }
            AnimCurve.Key a = c.keys().get(i);
            AnimCurve.Key b = c.keys().get(i + 1);
            if (a.interp == AnimCurve.BEZIER && (a.handle != AnimCurve.AUTO || b.handle != AnimCurve.AUTO)) {
                return true;
            }
        }
        return false;
    }
}
