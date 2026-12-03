package com.arcadia.dungeon.client.anim;

import java.util.HashMap;
import java.util.Map;

/**
 * Versions du registre des clips, une par modèle plus une commune. Une liaison ({@link ClipLibrary.Binding}) ne
 * recompile ses clips que si la version de son modèle ou la commune a bougé : poser un brouillon sur un modèle ne
 * touche pas les rendus des autres. Thread client seulement.
 */
final class ClipVersions {

    private static final Map<String, int[]> CELLS = new HashMap<>();
    private static int all;

    private ClipVersions() {}

    /** Case de version d'un modèle, à garder par la liaison (lecture sans recherche à chaque image). */
    static int[] cell(String model) {
        return CELLS.computeIfAbsent(model, m -> new int[1]);
    }

    /** Version commune : rechargement des clips par défaut, déconnexion, retrait de tous les brouillons. */
    static int all() {
        return all;
    }

    /** Un clip de ce modèle a changé. Les deux compteurs ne font que monter : leur somme change à chaque fois. */
    static void bump(String model) {
        cell(model)[0]++;
    }

    static void bumpAll() {
        all++;
    }
}
