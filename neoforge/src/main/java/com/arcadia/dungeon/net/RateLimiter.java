package com.arcadia.dungeon.net;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Un message entrant par joueur et par type au plus tous les {@code interval} ticks. */
public final class RateLimiter {

    private final int interval;
    private final Map<UUID, Long> last = new HashMap<>();

    public RateLimiter(int interval) {
        this.interval = interval;
    }

    /** Vrai si le message est accepté ; un message refusé ne repousse pas la fenêtre. */
    public boolean tryAcquire(UUID player, long now) {
        Long previous = last.get(player);
        if (previous != null && now - previous < interval && now >= previous) {
            return false;
        }
        last.put(player, now);
        return true;
    }

    public void forget(UUID player) {
        last.remove(player);
    }

    public void clear() {
        last.clear();
    }
}
