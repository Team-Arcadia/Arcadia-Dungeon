package com.arcadia.dungeon.client.atelier;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * Documents ouverts dans l'Atelier, un onglet chacun : gardés en mémoire (annulation comprise) tant qu'on reste dans
 * l'Atelier, oubliés quand on le ferme. Fil de rendu seulement.
 */
final class AtelierTabs {

    private static final List<AtelierDoc> OPEN = new ArrayList<>();

    private AtelierTabs() {}

    static List<AtelierDoc> open() {
        return OPEN;
    }

    static void add(AtelierDoc doc) {
        if (!OPEN.contains(doc)) {
            OPEN.removeIf(other -> other.id.equals(doc.id));
            OPEN.add(doc);
        }
    }

    /** Document déjà ouvert pour ce modèle ; hors de l'Atelier (séance finie), la liste est d'abord vidée. */
    static AtelierDoc find(String id) {
        if (!(Minecraft.getInstance().screen instanceof AtelierScreen)
                && !(Minecraft.getInstance().screen instanceof AtelierListScreen)) {
            OPEN.clear();
        }
        for (AtelierDoc doc : OPEN) {
            if (doc.id.equals(id)) {
                return doc;
            }
        }
        return null;
    }

    static void remove(AtelierDoc doc) {
        OPEN.remove(doc);
    }

    static void clear() {
        OPEN.clear();
    }
}
