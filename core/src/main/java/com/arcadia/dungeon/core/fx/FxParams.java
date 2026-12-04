package com.arcadia.dungeon.core.fx;

/**
 * Paramètres fixes d'un calque (non animés). Chaque sorte n'en lit que quelques-uns ; les autres gardent leur valeur
 * par défaut ({@link #DEFAULT}).
 *
 * @param segments segments d'un anneau, d'un arc ou d'un éclair
 * @param sides    côtés d'un polygone
 * @param step     pas de l'étoile : un sommet relié au {@code step}-ième suivant (1 : polygone simple)
 * @param count    nombre de runes autour de l'anneau
 * @param text     texte d'un anneau de glyphes ({@code [A-Za-z0-9 .-]})
 * @param motif    rang du motif peint de l'effet
 * @param mode     variante (sphère, colonne), vide sans variante
 * @param kind     sorte de particule
 * @param sound    son de la liste blanche ({@code arcadia_dungeon:...})
 * @param volume   volume du son
 * @param pitch    hauteur du son
 * @param rate     particules lancées par tick
 * @param life     durée de vie d'une particule, en ticks
 * @param speed    vitesse des particules, en blocs par tick
 * @param gravity  gravité des particules (négative : elles montent)
 * @param dash     part vide de chaque segment d'anneau (0 : trait plein)
 * @param sweep    angle couvert par un arc, en degrés
 * @param ticks    durée d'un éclair d'écran
 */
public record FxParams(int segments, int sides, int step, int count, String text, int motif, String mode, String kind,
                       String sound, float volume, float pitch, int rate, int life, float speed, float gravity,
                       float dash, float sweep, int ticks) {

    public static final FxParams DEFAULT = new FxParams(48, 5, 1, 12, "", 0, "", "spark", "", 1, 1, 2, 20, 0.1f, 0,
            0, 360, 6);

    public FxParams {
        text = text == null ? "" : text;
        mode = mode == null ? "" : mode;
        kind = kind == null ? "spark" : kind;
        sound = sound == null ? "" : sound;
    }
}
