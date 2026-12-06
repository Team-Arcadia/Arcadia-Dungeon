package com.arcadia.dungeon.core.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Os que les animations codées d'un type visent par leur nom et qu'un modèle n'a pas. Plutôt que de figer tout le
 * modèle, le rendu les remplace par des os vides (sans cube) : les poses codées jouent sur les os présents, un os
 * absent ne fait bouger qu'un point vide.
 */
public final class RequiredBones {

    private RequiredBones() {}

    /** Os requis absents du modèle, dans l'ordre de {@code required}, sans doublon. */
    public static List<String> placeholders(Collection<String> required, Collection<String> present) {
        Set<String> have = new HashSet<>(present);
        Set<String> seen = new HashSet<>();
        List<String> out = new ArrayList<>();
        for (String bone : required) {
            if (bone != null && !have.contains(bone) && seen.add(bone)) {
                out.add(bone);
            }
        }
        return out;
    }

    /**
     * Os vides à créer et leur parent : on remonte la chaîne de parents du gabarit ({@code templateParent}, os vers
     * parent, {@code ""} pour la racine) jusqu'au premier os présent dans le modèle ou déjà créé vide ; sinon la
     * racine ({@code ""}). L'ordre garantit qu'un parent vide est créé avant ses enfants.
     */
    public static Map<String, String> placeholders(Collection<String> required, Collection<String> present,
                                                   Map<String, String> templateParent) {
        List<String> missing = placeholders(required, present);
        Set<String> have = new HashSet<>(present);
        Set<String> wanted = new HashSet<>(missing);
        Map<String, String> out = new LinkedHashMap<>();
        for (String bone : missing) {
            place(bone, have, wanted, templateParent, out, 0);
        }
        return out;
    }

    private static void place(String bone, Set<String> have, Set<String> wanted, Map<String, String> templateParent,
                              Map<String, String> out, int depth) {
        if (out.containsKey(bone)) {
            return;
        }
        String parent = templateParent.getOrDefault(bone, "");
        int guard = 0;
        while (parent != null && !parent.isEmpty() && !have.contains(parent) && guard++ < 256) {
            if (wanted.contains(parent) && depth < 256) {
                place(parent, have, wanted, templateParent, out, depth + 1);
                break;
            }
            parent = templateParent.getOrDefault(parent, "");
        }
        out.put(bone, parent == null || guard >= 256 ? "" : parent);
    }
}
