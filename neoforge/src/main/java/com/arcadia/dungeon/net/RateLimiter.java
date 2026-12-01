package com.arcadia.dungeon.net;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Un message entrant par joueur et par type au plus tous les {@code interval} ticks. Oublié à la déconnexion par son
 * service ; au-delà de {@value #PRUNE_AT} joueurs suivis, les fenêtres déjà passées sont retirées d'elles-mêmes (rien
 * ne grossit si un oubli manque).
 */
public final class RateLimiter {

    static final int PRUNE_AT = 256;
    /** Tous les limiteurs vivants, pour le diagnostic (références faibles : rien n'est retenu). */
    private static final Set<RateLimiter> ALL = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private final int interval;
    private final Map<UUID, Long> last = new HashMap<>();

    public RateLimiter(int interval) {
        this.interval = interval;
        ALL.add(this);
    }

    /** Vrai si le message est accepté ; un message refusé ne repousse pas la fenêtre. */
    public boolean tryAcquire(UUID player, long now) {
        Long previous = last.get(player);
        if (previous != null && now - previous < interval && now >= previous) {
            return false;
        }
        if (previous == null && last.size() >= PRUNE_AT) {
            last.values().removeIf(at -> now - at >= interval || now < at);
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

    public int size() {
        return last.size();
    }

    /** Entrées de tous les limiteurs vivants (diagnostic). */
    public static int totalEntries() {
        synchronized (ALL) {
            int total = 0;
            for (RateLimiter limiter : ALL) {
                total += limiter.last.size();
            }
            return total;
        }
    }
}
