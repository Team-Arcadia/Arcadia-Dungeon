package com.arcadia.dungeon.core.run;

import java.util.UUID;

/**
 * Vue d'un joueur à un instant donné.
 *
 * @param downed       mort, en attente de réapparition
 * @param respawnTicks ticks avant la réapparition, 0 si le joueur est debout
 */
public record RunPlayer(UUID id, String classId, boolean downed, int respawnTicks) {}
