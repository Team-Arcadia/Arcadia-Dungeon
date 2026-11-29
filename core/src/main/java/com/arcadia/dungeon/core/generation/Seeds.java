package com.arcadia.dungeon.core.generation;

/** Conversion d'une seed saisie par un joueur. */
public final class Seeds {

    private Seeds() {}

    /** Un nombre est pris tel quel ; un autre texte est haché. */
    public static long parse(String text) {
        String value = text.trim();
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return hash(value);
        }
    }

    /** FNV-1a 64 bits. */
    static long hash(String text) {
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < text.length(); i++) {
            hash ^= text.charAt(i);
            hash *= 0x100000001b3L;
        }
        return hash;
    }
}
