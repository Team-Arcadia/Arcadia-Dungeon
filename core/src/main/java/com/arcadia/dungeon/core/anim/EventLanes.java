package com.arcadia.dungeon.core.anim;

import java.util.Arrays;

/**
 * Rangement des événements d'un clip sur la ligne de temps de l'éditeur : chaque bloc (début, fin) reçoit une
 * sous-piste où il ne chevauche aucun autre, un déplacement de groupe est borné à la durée du clip et un instant
 * visé est aimanté aux repères proches. Calcul pur, sans dessin.
 */
public final class EventLanes {

    private EventLanes() {}

    /**
     * Sous-piste de chaque intervalle {@code [start, end)} : la première libre, dans l'ordre des débuts (à début égal,
     * l'ordre donné). Un intervalle vide compte pour un tick. Rend le rang par intervalle, dans l'ordre donné.
     */
    public static int[] lanes(int[] start, int[] end) {
        int n = start.length;
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> start[a] != start[b] ? Integer.compare(start[a], start[b]) : Integer.compare(a, b));
        int[] laneEnd = new int[n];
        int[] out = new int[n];
        int lanes = 0;
        for (int i : order) {
            int pick = -1;
            for (int l = 0; l < lanes && pick < 0; l++) {
                if (laneEnd[l] <= start[i]) {
                    pick = l;
                }
            }
            if (pick < 0) {
                pick = lanes++;
            }
            laneEnd[pick] = Math.max(end[i], start[i] + 1);
            out[i] = pick;
        }
        return out;
    }

    /** Nombre de sous-piste utilisées par un rangement de {@link #lanes}. */
    public static int count(int[] lanes) {
        int most = 0;
        for (int lane : lanes) {
            most = Math.max(most, lane + 1);
        }
        return most;
    }

    /**
     * Instant aimanté : le repère le plus proche de {@code tick} à moins de {@code radius} ticks, sinon le tick entier
     * le plus proche ; toujours dans {@code [0, length]}.
     */
    public static int snap(double tick, int[] magnets, double radius, int length) {
        int best = (int) Math.round(tick);
        double gap = radius;
        for (int m : magnets) {
            double d = Math.abs(m - tick);
            if (d <= gap) {
                gap = d;
                best = m;
            }
        }
        return Math.max(0, Math.min(length, best));
    }

    /** Décalage {@code delta} réduit pour que chaque instant de {@code ats} reste dans {@code [0, length]}. */
    public static int clampShift(int[] ats, int delta, int length) {
        if (ats.length == 0) {
            return 0;
        }
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int at : ats) {
            lo = Math.min(lo, at);
            hi = Math.max(hi, at);
        }
        return Math.max(-lo, Math.min(length - hi, delta));
    }
}
