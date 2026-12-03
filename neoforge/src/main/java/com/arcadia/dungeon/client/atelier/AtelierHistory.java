package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.image.ImageHistory;
import com.arcadia.dungeon.core.model.ModelDefinition;

/**
 * Bornes de la pile d'annulation d'un document de l'Atelier : {@link AtelierDoc#MAX_UNDO} étapes, et
 * {@link #MAX_BYTES} octets d'images en tout pour annuler et rétablir. La pile elle-même est dans le cœur
 * ({@link ImageHistory}) : une étape ne garde que les zones de l'image qui ont changé.
 */
final class AtelierHistory {

    /** Mémoire d'images gardée pour annuler et rétablir, en tout (32 Mio). */
    static final long MAX_BYTES = 32L * 1024 * 1024;

    private AtelierHistory() {}

    static ImageHistory<ModelDefinition> create() {
        return new ImageHistory<>(AtelierDoc.MAX_UNDO, MAX_BYTES);
    }
}
