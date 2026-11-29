package com.arcadia.dungeon.core.run;

import com.arcadia.dungeon.core.dungeon.RewardDefinition;

import java.util.List;

/**
 * Calcul des récompenses. Victoire : salles, boss, prime et objets. Défaite : une part de
 * l'expérience acquise, sans objets. Abandon : rien.
 */
public final class Rewards {

    private Rewards() {}

    public static PlayerReward compute(RewardDefinition definition, String classId, Outcome outcome,
                                       int roomsCleared, boolean bossKilled) {
        long earned = (long) definition.xpPerRoom() * roomsCleared + (bossKilled ? definition.xpBoss() : 0);
        return switch (outcome) {
            case VICTORY -> new PlayerReward(classId, clamp(earned + definition.xpVictory()), definition.items());
            case DEFEAT -> new PlayerReward(classId,
                    clamp((long) Math.floor(earned * definition.defeatXpFraction())), List.of());
            case ABANDON -> new PlayerReward(classId, 0, List.of());
        };
    }

    private static int clamp(long xp) {
        return (int) Math.min(xp, Integer.MAX_VALUE);
    }
}
