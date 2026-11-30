package com.arcadia.dungeon.core.trap;

import java.util.Locale;

/** Ce qui déclenche un piège {@code trap}. Tous acceptent aussi un lien (zone, levier, autre piège). */
public enum TrapTrigger {
    /** Un joueur a les pieds sur la zone dangereuse (plaque, dalle). */
    PLATE,
    /** Un joueur coupe le rayon arcanique tendu devant le noyau. */
    BEAM,
    /** Un joueur s'approche du noyau à moins de {@code radius}. */
    PROXIMITY,
    /** Tous les {@code cooldown_seconds}, décalé de {@code offset_seconds}. */
    CYCLIC,
    /** Un levier lié bascule. */
    LEVER,
    /** Les ennemis vus autour du noyau ({@code radius}) sont tous morts. */
    CLEARED,
    /** Un joueur entre dans la salle du piège. */
    ROOM,
    /** Seulement par un lien. */
    LINKED;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static String[] ids() {
        TrapTrigger[] values = values();
        String[] ids = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            ids[i] = values[i].id();
        }
        return ids;
    }

    /** @return {@link #LINKED} si inconnu */
    public static TrapTrigger parse(String id) {
        for (TrapTrigger trigger : values()) {
            if (trigger.id().equals(id)) {
                return trigger;
            }
        }
        return LINKED;
    }

    public static TrapTrigger byIndex(int index) {
        TrapTrigger[] values = values();
        return index >= 0 && index < values.length ? values[index] : LINKED;
    }
}
