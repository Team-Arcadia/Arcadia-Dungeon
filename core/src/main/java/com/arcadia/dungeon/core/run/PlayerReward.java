package com.arcadia.dungeon.core.run;

import com.arcadia.dungeon.core.dungeon.ItemReward;

import java.util.List;

/**
 * Ce qu'un joueur gagne.
 *
 * @param classId classe qui reçoit l'expérience
 */
public record PlayerReward(String classId, int xp, List<ItemReward> items) {

    public PlayerReward {
        items = List.copyOf(items);
    }
}
