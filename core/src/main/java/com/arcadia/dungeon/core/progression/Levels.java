package com.arcadia.dungeon.core.progression;

/** Courbe d'expérience d'une classe, du niveau 1 au niveau 20. Chaque niveau donne un point de talent. */
public final class Levels {

    public static final int MAX_LEVEL = 20;

    /** Expérience totale à atteindre pour chaque niveau, à partir du niveau 1. */
    private static final int[] THRESHOLDS = {0, 100, 250, 450, 700, 1000, 1400, 1900, 2500, 3200,
            4000, 4900, 5900, 7000, 8200, 9500, 10900, 12400, 14000, 15700};

    /** Au-delà, l'expérience n'a plus d'effet et n'est plus comptée. */
    public static final int MAX_XP = THRESHOLDS[MAX_LEVEL - 1];

    private Levels() {}

    public static int levelFor(int xp) {
        int level = 1;
        while (level < MAX_LEVEL && xp >= THRESHOLDS[level]) {
            level++;
        }
        return level;
    }

    /** Expérience totale nécessaire pour atteindre un niveau. */
    public static int threshold(int level) {
        if (level < 1 || level > MAX_LEVEL) {
            throw new IllegalArgumentException("Niveau hors limites : " + level);
        }
        return THRESHOLDS[level - 1];
    }

    /** Expérience acquise depuis le début du niveau courant. */
    public static int xpIntoLevel(int xp) {
        return Math.min(xp, MAX_XP) - threshold(levelFor(xp));
    }

    /** Taille du niveau courant, 0 au niveau maximal. */
    public static int xpForNextLevel(int xp) {
        int level = levelFor(xp);
        return level == MAX_LEVEL ? 0 : threshold(level + 1) - threshold(level);
    }
}
