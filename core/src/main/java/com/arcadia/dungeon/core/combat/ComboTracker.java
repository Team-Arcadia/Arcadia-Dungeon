package com.arcadia.dungeon.core.combat;

/**
 * Compteur d'enchaînement d'un joueur, sans Minecraft : le serveur s'en sert pour valider le dernier coup (bonus),
 * le client pour prédire la pose du coup suivant. Un coup qui n'est pas plein, ou trop tardif, recommence la série.
 */
public final class ComboTracker {

    private int step = -1;
    private long lastTick = Long.MIN_VALUE;

    /**
     * Enregistre un coup à l'heure {@code now} et rend son rang dans la série (0 pour le premier).
     *
     * @param hits   nombre de coups de la série (au moins 1)
     * @param window ticks au plus entre deux coups pour continuer la série
     * @param full   faux si le coup est donné avant la fin de la recharge vanilla
     */
    public int hit(long now, int hits, int window, boolean full) {
        boolean chained = full && step >= 0 && now >= lastTick && now - lastTick <= window && step + 1 < hits;
        step = chained ? step + 1 : 0;
        lastTick = now;
        return step;
    }

    /** Vrai si le rang donné est le dernier coup d'une série de {@code hits}. */
    public static boolean isFinisher(int step, int hits) {
        return hits > 1 && step == hits - 1;
    }

    /** Rang du dernier coup, -1 si aucun. */
    public int step() {
        return step;
    }

    public void reset() {
        step = -1;
        lastTick = Long.MIN_VALUE;
    }
}
