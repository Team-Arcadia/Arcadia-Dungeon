package com.arcadia.dungeon.run;

import com.arcadia.dungeon.core.dungeon.ItemReward;

import java.util.List;
import java.util.OptionalLong;

/**
 * Ce qu'un joueur a reçu à la fin d'une partie.
 *
 * @param previousBest record avant la partie, en ticks
 * @param newRecord    vrai si la partie bat le record (victoires seulement)
 */
public record RewardSummary(String classId, int xp, int levelBefore, int levelAfter, List<ItemReward> items,
                            OptionalLong previousBest, boolean newRecord) {

    public RewardSummary {
        items = List.copyOf(items);
    }
}
