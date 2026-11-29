package com.arcadia.dungeon.core.generation;

/**
 * Générateur SplitMix64, écrit ici pour qu'une seed donne les mêmes donjons quels que soient la
 * version de Java ou de Minecraft. Toute modification change tous les donjons existants.
 */
public final class SeededRandom {

    private static final long GAMMA = 0x9E3779B97F4A7C15L;

    private long state;

    public SeededRandom(long seed) {
        this.state = seed;
    }

    /**
     * Flux indépendant pour un usage donné : changer le tirage d'un usage ne décale pas les autres.
     *
     * @param usage   nom stable, par exemple {@code "layout"}
     * @param attempt numéro d'essai
     */
    public static SeededRandom stream(long seed, String usage, int attempt) {
        return new SeededRandom(mix(mix(seed ^ Seeds.hash(usage)) + attempt * GAMMA));
    }

    public long nextLong() {
        state += GAMMA;
        return mix(state);
    }

    /** Entier uniforme dans [0, bound). */
    public int nextInt(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("bound doit être positif");
        }
        long bits;
        long value;
        do {
            bits = nextLong() >>> 1;
            value = bits % bound;
        } while (bits - value + (bound - 1) < 0);
        return (int) value;
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
