package com.arcadia.dungeon.core.dungeon;

/**
 * Renforts appelés par le boss.
 *
 * @param count quantité pour un joueur, à passer à {@link DungeonDefinition#mobCount}
 */
public record Reinforcement(String entity, int count) {}
