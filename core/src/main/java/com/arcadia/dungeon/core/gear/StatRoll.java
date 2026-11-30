package com.arcadia.dungeon.core.gear;

/** Une statistique tirée sur une pièce. */
public record StatRoll(GearStat stat, int value) {

    public StatRoll {
        if (stat == null || value < 0) {
            throw new IllegalArgumentException("Statistique invalide : " + stat + " " + value);
        }
    }
}
