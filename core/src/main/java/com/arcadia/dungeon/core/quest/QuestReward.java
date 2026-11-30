package com.arcadia.dungeon.core.quest;

import com.arcadia.dungeon.core.dungeon.ItemReward;

import java.util.List;

/**
 * Récompense d'une quête, donnée à la réclamation.
 *
 * @param coins rouages
 * @param xp    expérience de la classe choisie
 * @param title clé de traduction du titre gagné, vide sans titre
 */
public record QuestReward(int coins, int xp, List<ItemReward> items, String title) {

    public static final int MAX_COINS = 100_000;
    public static final int MAX_XP = 100_000;
    public static final int MAX_ITEMS = 4;

    public QuestReward {
        items = List.copyOf(items);
    }

    public boolean hasTitle() {
        return !title.isEmpty();
    }
}
