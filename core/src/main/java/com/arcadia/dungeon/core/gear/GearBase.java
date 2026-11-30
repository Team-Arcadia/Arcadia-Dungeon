package com.arcadia.dungeon.core.gear;

import java.util.List;

/**
 * Modèle d'une pièce ({@code dungeon_gear/<id>.json}) : emplacement, nom, statistiques possibles. La première
 * statistique est la principale, toujours tirée.
 *
 * @param nameKey    clé de traduction ; pour une pièce liée à une classe, suivie de {@code .<classe>}
 * @param classBound vrai pour l'arme de classe : la pièce prend la classe de qui la trouve et ne sert qu'à elle
 */
public record GearBase(String id, GearSlot slot, String nameKey, boolean classBound, List<GearStat> stats) {

    public GearBase {
        stats = List.copyOf(stats);
        if (stats.isEmpty()) {
            throw new IllegalArgumentException("Aucune statistique pour " + id);
        }
    }

    public GearStat primary() {
        return stats.get(0);
    }
}
