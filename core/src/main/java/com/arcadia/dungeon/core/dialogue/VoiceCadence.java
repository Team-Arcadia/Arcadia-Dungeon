package com.arcadia.dungeon.core.dialogue;

/**
 * Rythme des voix de baragouin : une syllabe toutes les 2 à 3 lettres (jamais sur une espace ni une ponctuation),
 * hauteur jouée autour de la base du personnage, plus aiguë dans une phrase qui finit par « ! » (un peu pour « ? »),
 * plus grave et plus lente dans une phrase qui traîne (« ... » ou « … »).
 */
public final class VoiceCadence {

    public static final byte PLAIN = 0;
    public static final byte EXCLAIM = 1;
    public static final byte QUESTION = 2;
    public static final byte TRAIL = 3;
    /** Écart de hauteur aléatoire autour de la base (± 6 %). */
    public static final float JITTER = 0.06f;
    /** Écriture ralentie d'une phrase qui traîne. */
    public static final float TRAIL_SPEED = 0.7f;

    private VoiceCadence() {}

    /**
     * Ton de chaque lettre de {@code text} : celui de la ponctuation qui termine sa phrase. {@code reuse} est rendu
     * s'il est assez grand.
     */
    public static byte[] tones(CharSequence text, byte[] reuse) {
        int n = text.length();
        byte[] tones = reuse != null && reuse.length >= n ? reuse : new byte[Math.max(16, n)];
        byte tone = PLAIN;
        for (int i = n - 1; i >= 0; i--) {
            char c = text.charAt(i);
            if (c == '!') {
                tone = EXCLAIM;
            } else if (c == '?') {
                tone = QUESTION;
            } else if (c == '…' || c == '.' && (i > 0 && text.charAt(i - 1) == '.'
                    || i + 1 < n && text.charAt(i + 1) == '.')) {
                tone = TRAIL;
            } else if (c == '.') {
                tone = PLAIN;
            }
            tones[i] = tone;
        }
        return tones;
    }

    /** Une lettre ou un chiffre : peut porter une syllabe. */
    public static boolean voiced(char c) {
        return Character.isLetterOrDigit(c);
    }

    /** Lettres jusqu'à la syllabe suivante : 2 ou 3 selon {@code roll} (0 ou 1), toujours 3 quand ça traîne. */
    public static int gap(byte tone, int roll) {
        return tone == TRAIL ? 3 : 2 + (roll & 1);
    }

    /** Hauteur d'une syllabe ; {@code jitter} entre -1 et 1. Bornée à ce que le jeu accepte (0,5 à 2). */
    public static float pitch(float base, byte tone, float jitter) {
        float factor = switch (tone) {
            case EXCLAIM -> 1.15f;
            case QUESTION -> 1.07f;
            case TRAIL -> 0.85f;
            default -> 1f;
        };
        float pitch = base * factor * (1 + Math.max(-1, Math.min(1, jitter)) * JITTER);
        return Math.max(0.5f, Math.min(2f, pitch));
    }

    /** Facteur de vitesse d'écriture. */
    public static float speed(byte tone) {
        return tone == TRAIL ? TRAIL_SPEED : 1f;
    }
}
