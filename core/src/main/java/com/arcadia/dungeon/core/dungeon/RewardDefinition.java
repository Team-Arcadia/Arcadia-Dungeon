package com.arcadia.dungeon.core.dungeon;

import java.util.List;

/**
 * Récompenses d'un donjon.
 *
 * @param xpPerRoom        expérience par salle vidée
 * @param xpBoss           expérience pour le boss
 * @param xpVictory        expérience ajoutée à la victoire
 * @param defeatXpFraction part de l'expérience acquise gardée à la défaite
 * @param items            objets donnés à chaque joueur à la victoire
 */
public record RewardDefinition(int xpPerRoom, int xpBoss, int xpVictory, double defeatXpFraction,
                               List<ItemReward> items) {

    public RewardDefinition {
        items = List.copyOf(items);
    }
}
