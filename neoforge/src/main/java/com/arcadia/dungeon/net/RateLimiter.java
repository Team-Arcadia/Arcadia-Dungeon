package com.arcadia.dungeon.net;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Un message entrant par joueur et par type au plus tous les {@code interval} ticks. Coût constant ; aucune allocation
 * après le premier message d'un joueur (le compteur de chaque joueur est réutilisé).
 */
public final class RateLimiter {

    private final int interval;
    private final Map<UUID, long[]> last = new HashMap<>();

    public RateLimiter(int interval) {
        this.interval = interval;
    }

    /** Vrai si le message est accepté ; un message refusé ne repousse pas la fenêtre. */
    public boolean tryAcquire(UUID player, long now) {
        long[] previous = last.get(player);
        if (previous == null) {
            last.put(player, new long[] {now});
            return true;
        }
        if (now - previous[0] < interval && now >= previous[0]) {
            return false;
        }
        previous[0] = now;
        return true;
    }

    public void forget(UUID player) {
        last.remove(player);
    }

    public void clear() {
        last.clear();
    }
}
