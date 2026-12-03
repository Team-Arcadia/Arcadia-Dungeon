package com.arcadia.dungeon.net;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Un message entrant par joueur et par type au plus tous les {@code interval} ticks ; avec une avance
 * ({@code burst} &gt; 1), seau de jetons : {@code burst} messages d'un coup, puis un jeton rendu tous les
 * {@code interval} ticks (des morceaux groupés par le réseau ou un tick long ne font pas perdre un envoi). Coût constant ; aucune allocation
 * après le premier message d'un joueur (le compteur de chaque joueur est réutilisé). Oublié à la déconnexion par son
 * service ; au-delà de {@value #PRUNE_AT} joueurs suivis, les fenêtres déjà passées sont retirées d'elles-mêmes (rien
 * ne grossit si un oubli manque).
 */
public final class RateLimiter {

    static final int PRUNE_AT = 256;
    /** Tous les limiteurs vivants, pour le diagnostic (références faibles : rien n'est retenu). */
    private static final Set<RateLimiter> ALL = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private final int interval;
    private final int burst;
    /** Par joueur : tick de référence, jetons restants (seau seulement). */
    private final Map<UUID, long[]> last = new HashMap<>();

    public RateLimiter(int interval) {
        this(interval, 1);
    }

    public RateLimiter(int interval, int burst) {
        this.interval = Math.max(1, interval);
        this.burst = Math.max(1, burst);
        ALL.add(this);
    }

    /** Vrai si le message est accepté ; un message refusé ne repousse pas la fenêtre. */
    public boolean tryAcquire(UUID player, long now) {
        long[] previous = last.get(player);
        if (previous == null) {
            if (last.size() >= PRUNE_AT) {
                last.values().removeIf(at -> now - at[0] >= interval || now < at[0]);
            }
            last.put(player, new long[] {now, burst - 1});
            return true;
        }
        if (burst > 1) {
            if (now < previous[0]) {
                previous[0] = now;
                previous[1] = burst;
            } else {
                long back = (now - previous[0]) / interval;
                if (back > 0) {
                    previous[1] = Math.min(burst, previous[1] + back);
                    previous[0] = previous[1] == burst ? now : previous[0] + back * interval;
                }
            }
            if (previous[1] <= 0) {
                return false;
            }
            previous[1]--;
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
