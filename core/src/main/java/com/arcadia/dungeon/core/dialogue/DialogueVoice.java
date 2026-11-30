package com.arcadia.dungeon.core.dialogue;

import java.util.regex.Pattern;

/**
 * Voix d'un personnage : syllabes de baragouin jouées pendant l'écriture ({@code voice.<sound>}, plusieurs variantes
 * tirées au hasard), autour d'une hauteur de base.
 *
 * @param sound identifiant simple du son ({@code sage}, {@code merchant}…), vide : muet
 * @param pitch hauteur de base, entre {@link #MIN_PITCH} et {@link #MAX_PITCH}
 */
public record DialogueVoice(String sound, float pitch) {

    public static final float MIN_PITCH = 0.5f;
    public static final float MAX_PITCH = 2f;
    public static final int MAX_SOUND = 32;
    private static final Pattern SOUND = Pattern.compile("[a-z0-9_]{0," + MAX_SOUND + "}");
    /** Aucune voix. */
    public static final DialogueVoice NONE = new DialogueVoice("", 1f);

    public DialogueVoice {
        if (sound == null || !SOUND.matcher(sound).matches()) {
            throw new IllegalArgumentException("son de voix invalide : " + sound);
        }
        if (!(pitch >= MIN_PITCH && pitch <= MAX_PITCH)) {
            throw new IllegalArgumentException("hauteur de voix hors bornes : " + pitch);
        }
    }

    public boolean silent() {
        return sound.isEmpty();
    }
}
