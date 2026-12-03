package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.image.Layers;

/**
 * Lien entre les calques de l'éditeur d'image et l'image du document : où peindre, verrou d'alpha, recomposition de
 * la zone retouchée (seul ce rectangle repart vers la carte graphique).
 */
public final class AtelierLayers {

    private AtelierLayers() {}

    /** Les calques du document, créés (un calque de fond : l'image actuelle) s'il n'en avait pas. */
    public static Layers ensure(AtelierDoc doc) {
        if (doc.layers == null || doc.layers.width != doc.width() || doc.layers.height != doc.height()) {
            doc.layers = new Layers(doc.width(), doc.height(), doc.pixels());
        }
        return doc.layers;
    }

    public static boolean alphaLock(AtelierDoc doc) {
        return doc.layers != null && doc.layers.current().alphaLock;
    }

    /** Ce rectangle du calque actif a changé (bornes hautes exclues) : recomposé et renvoyé à l'écran. */
    public static void touch(AtelierDoc doc, int x0, int y0, int x1, int y1) {
        if (doc.layers != null) {
            doc.layers.composite(doc.pixels(), x0, y0, x1, y1);
        }
        doc.touched.add(doc, x0, y0, x1, y1);
    }

    /** Tout le calque actif (ou la pile) a changé. */
    public static void whole(AtelierDoc doc) {
        if (doc.layers != null) {
            doc.layers.composite(doc.pixels(), 0, 0, doc.width(), doc.height());
        }
        doc.touchTexture();
    }
}
