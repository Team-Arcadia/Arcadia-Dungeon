package com.arcadia.dungeon.core.gear;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Une source de butin d'un donjon (ennemi, coffre, boss).
 *
 * @param chance         probabilité qu'il y ait du butin, de 0 à 1
 * @param rolls          pièces tirées quand il y en a
 * @param itemLevelBonus ajouté au niveau de classe pour le niveau d'objet
 * @param rarityWeights  poids de chaque rareté (au moins un positif)
 */
public record LootTable(double chance, int rolls, int itemLevelBonus, Map<Rarity, Double> rarityWeights,
                        List<Entry> entries) {

    public static final int MAX_ROLLS = 6;

    /** Un modèle de pièce et son poids. */
    public record Entry(String gear, double weight) {}

    public LootTable {
        rarityWeights = rarityWeights.isEmpty() ? Map.of() : new EnumMap<>(rarityWeights);
        entries = List.copyOf(entries);
    }

    public double rarityWeight(Rarity rarity) {
        return rarityWeights.getOrDefault(rarity, 0.0);
    }
}
