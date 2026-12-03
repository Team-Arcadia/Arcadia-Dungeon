package com.arcadia.dungeon.client.atelier;

/**
 * Partie de la texture d'un document à renvoyer à l'écran : le rectangle touché par les coups de pinceau depuis le
 * dernier envoi, et un compteur des changements de l'image entière (annulation, import, nouvelle taille). Un coup de
 * pinceau ne fait ainsi repartir que son rectangle vers la carte graphique, pas toute l'image.
 */
public final class AtelierTouched {

    /** {@code x0, y0, x1, y1}, bornes hautes exclues ; vide si {@code x1 <= x0}. */
    private final int[] rect = new int[4];
    /** Augmente quand toute l'image a changé. */
    int whole;

    /** Ce rectangle de l'image du document vient de changer. */
    public void add(AtelierDoc doc, int x0, int y0, int x1, int y1) {
        boolean empty = rect[2] <= rect[0];
        rect[0] = empty ? x0 : Math.min(rect[0], x0);
        rect[1] = empty ? y0 : Math.min(rect[1], y0);
        rect[2] = empty ? x1 : Math.max(rect[2], x1);
        rect[3] = empty ? y1 : Math.max(rect[3], y1);
        doc.textureVersion++;
        doc.dirty = true;
    }

    /** Rend le rectangle touché depuis le dernier appel, borné à l'image, et le vide ; {@code null} : rien. */
    int[] take(int width, int height) {
        int[] out = {Math.max(0, rect[0]), Math.max(0, rect[1]), Math.min(width, rect[2]), Math.min(height, rect[3])};
        rect[0] = rect[1] = rect[2] = rect[3] = 0;
        return out[2] > out[0] && out[3] > out[1] ? out : null;
    }
}
