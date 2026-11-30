package com.arcadia.dungeon.core.talent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Les choix d'un joueur pour une classe : rangs achetés par nœud et compétences des deux emplacements actifs (id
 * courts ; liste vide : celles de la classe). Immuable : chaque changement rend une nouvelle valeur.
 */
public record TalentBuild(Map<String, Integer> ranks, List<String> slots) {

    public static final TalentBuild EMPTY = new TalentBuild(Map.of(), List.of());

    public TalentBuild {
        ranks = Map.copyOf(ranks);
        slots = List.copyOf(slots);
        if (ranks.values().stream().anyMatch(rank -> rank < 0)) {
            throw new IllegalArgumentException("Rang négatif");
        }
    }

    public int rank(String node) {
        return ranks.getOrDefault(node, 0);
    }

    /** Points dépensés (un par rang). */
    public int spent() {
        int total = 0;
        for (int rank : ranks.values()) {
            total += rank;
        }
        return total;
    }

    TalentBuild withRank(String node, int rank) {
        Map<String, Integer> updated = new HashMap<>(ranks);
        if (rank <= 0) {
            updated.remove(node);
        } else {
            updated.put(node, rank);
        }
        return new TalentBuild(updated, slots);
    }

    TalentBuild withSlots(List<String> value) {
        return new TalentBuild(ranks, value);
    }
}
