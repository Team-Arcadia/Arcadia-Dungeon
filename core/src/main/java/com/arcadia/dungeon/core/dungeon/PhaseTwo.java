package com.arcadia.dungeon.core.dungeon;

import java.util.List;

/**
 * Seconde phase du boss.
 *
 * @param healthThreshold part de vie restante, entre 0 et 1, à partir de laquelle la phase commence
 * @param effects         effets reçus par le boss
 * @param reinforcements  mobs appelés en renfort
 */
public record PhaseTwo(double healthThreshold, List<EffectSpec> effects, List<Reinforcement> reinforcements) {

    public PhaseTwo {
        effects = List.copyOf(effects);
        reinforcements = List.copyOf(reinforcements);
    }

    public boolean isReached(double health, double maxHealth) {
        return health <= maxHealth * healthThreshold;
    }
}
