package com.arcadia.dungeon.core.json;

import com.arcadia.dungeon.core.model.Problem;

/** Les fichiers de données comptent en secondes, le jeu en ticks. */
public final class Ticks {

    public static final int PER_SECOND = 20;
    /** Une journée : au-delà, la valeur d'un fichier est une erreur. */
    private static final double MAX_SECONDS = 86_400;

    private Ticks() {}

    public static int fromSeconds(double seconds, String field) {
        if (!(seconds >= 0 && seconds <= MAX_SECONDS)) {
            throw new DataException(field + " : " + Problem.of("ticks_out_of_range", seconds));
        }
        return (int) Math.round(seconds * PER_SECOND);
    }
}
