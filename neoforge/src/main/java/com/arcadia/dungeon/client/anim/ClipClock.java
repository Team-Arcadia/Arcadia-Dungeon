package com.arcadia.dungeon.client.anim;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Horloge des états forcés (lot FX4) : âge auquel une entité a reçu son état de clip forcé, pour que le clip parte
 * de son début quand l'état change (animation d'une action composée, mannequin de l'Atelier) au lieu de tomber au
 * hasard de l'âge de l'entité. Clés faibles ; un âge qui recule (aperçu de l'Atelier remis à zéro) repart de là.
 * Thread de rendu.
 */
public final class ClipClock {

    private static final Map<Object, Object[]> SEEN = new WeakHashMap<>();

    private ClipClock() {}

    /** Ticks écoulés depuis que {@code owner} porte l'état {@code state}, à l'âge {@code age}. */
    public static float since(Object owner, String state, float age) {
        return since(owner, state, 0, age);
    }

    /**
     * Comme {@link #since(Object, String, float)} ; un numéro de relance différent repart du début même si l'état est
     * le même (le serveur rejoue un état déjà joué).
     */
    public static float since(Object owner, String state, int seq, float age) {
        Object[] seen = SEEN.get(owner);
        if (seen == null || !state.equals(seen[0]) || (Float) seen[1] > age || (Integer) seen[2] != seq) {
            seen = new Object[] {state, age, seq};
            SEEN.put(owner, seen);
        }
        return age - (Float) seen[1];
    }
}
