package com.arcadia.dungeon.core.kit;

import java.util.List;

/**
 * Un acte : une suite d'étapes parcourue dans l'ordre le long du chemin principal.
 *
 * @param id       identifiant, repris par le champ {@code act} des pièces
 * @param sequence étapes, dans l'ordre du chemin
 */
public record ActDefinition(String id, List<Step> sequence) {

    public ActDefinition {
        sequence = List.copyOf(sequence);
    }

    /**
     * Une étape : entre {@code min} et {@code max} pièces tirées parmi celles de l'acte qui tiennent un des
     * emplacements {@code slots}.
     */
    public record Step(List<String> slots, int min, int max) {

        public Step {
            slots = List.copyOf(slots);
        }
    }
}
