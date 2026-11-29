package com.arcadia.dungeon.core.clazz;

/**
 * Points de vie et énergie d'une classe.
 *
 * @param health         points de vie au niveau 1 (2 par cœur)
 * @param energy         énergie au niveau 1
 * @param energyRegen    énergie rendue par seconde, avant passif
 * @param healthPerLevel points de vie gagnés à chaque niveau
 * @param energyPerLevel énergie gagnée à chaque niveau
 */
public record ClassStats(double health, double energy, double energyRegen,
                         double healthPerLevel, double energyPerLevel) {

    public double healthAt(int level) {
        return health + healthPerLevel * (level - 1);
    }

    public double energyAt(int level) {
        return energy + energyPerLevel * (level - 1);
    }
}
