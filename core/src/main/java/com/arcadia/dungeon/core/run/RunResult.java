package com.arcadia.dungeon.core.run;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Bilan d'une partie finie.
 *
 * @param durationTicks durée de la phase active
 * @param rewards       récompenses des joueurs encore présents à la fin, dans l'ordre d'arrivée
 */
public record RunResult(String dungeonId, long seed, Outcome outcome, EndReason reason, long durationTicks,
                        int roomsCleared, int roomsTotal, Map<UUID, PlayerReward> rewards) {

    public RunResult {
        rewards = Collections.unmodifiableMap(new LinkedHashMap<>(rewards));
    }
}
