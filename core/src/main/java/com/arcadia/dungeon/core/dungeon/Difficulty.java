package com.arcadia.dungeon.core.dungeon;

/**
 * Difficulté d'un donjon : multiplicateurs simples, appliqués en plus des parts par joueur et par profondeur.
 *
 * @param health vie des ennemis et du boss
 * @param damage dégâts des ennemis et du boss
 * @param loot   expérience et objets de fin, tirages de butin des ennemis
 */
public record Difficulty(double health, double damage, double loot) {

    public static final Difficulty NORMAL = new Difficulty(1, 1, 1);
    public static final double MIN = 0.1;
    public static final double MAX = 10;

    public boolean isNormal() {
        return equals(NORMAL);
    }
}
