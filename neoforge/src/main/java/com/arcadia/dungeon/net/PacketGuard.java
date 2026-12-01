package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Garde d'un message client → serveur, dans cet ordre : limiteur de fréquence (coût constant, sans allocation),
 * puis permission. Un refus ne répond rien et n'écrit pas de log par message : au plus un avertissement agrégé par
 * joueur et par minute ({@link #WINDOW} ticks), avec le nombre de refus de la minute précédente.
 */
public final class PacketGuard {

    public static final int WINDOW = 1200;

    public enum Verdict { PASS, LIMITED, DENIED }

    private final String name;
    private final RateLimiter limiter;
    private final Map<UUID, long[]> denials = new HashMap<>();

    public PacketGuard(String name, int interval) {
        this.name = name;
        this.limiter = new RateLimiter(interval);
    }

    /** Limiteur puis permission ({@code null} : aucune permission demandée). */
    public Verdict check(ServerPlayer player, Predicate<ServerPlayer> permission) {
        long now = player.server.getTickCount();
        if (!limiter.tryAcquire(player.getUUID(), now)) {
            return Verdict.LIMITED;
        }
        if (permission != null && !permission.test(player)) {
            denied(player, now);
            return Verdict.DENIED;
        }
        return Verdict.PASS;
    }

    /** Refus compté (permission ou message invalide) ; un avertissement par joueur et par minute au plus. */
    public void denied(ServerPlayer player, long now) {
        long[] window = denials.get(player.getUUID());
        if (window == null) {
            window = new long[] {now, 0};
            denials.put(player.getUUID(), window);
            warn(player, 0);
        } else if (now - window[0] >= WINDOW || now < window[0]) {
            warn(player, window[1]);
            window[0] = now;
            window[1] = 0;
        }
        window[1]++;
    }

    private static final java.util.concurrent.atomic.AtomicInteger WARNINGS = new java.util.concurrent.atomic.AtomicInteger();

    /** Avertissements écrits depuis le démarrage, toutes gardes confondues (tests). */
    public static int warnings() {
        return WARNINGS.get();
    }

    private void warn(ServerPlayer player, long before) {
        WARNINGS.incrementAndGet();
        ArcadiaDungeon.LOGGER.warn("{} event=denied player={} refused_previous_minute={} (un avertissement par minute"
                + " au plus)", name, player.getGameProfile().getName(), before);
    }

    public void forget(UUID player) {
        limiter.forget(player);
        denials.remove(player);
    }

    public void clear() {
        limiter.clear();
        denials.clear();
    }
}
