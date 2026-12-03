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
    /** Écart minimal, en ticks, entre deux {@link GuardNotice} envoyés au même joueur (toutes gardes). */
    public static final int NOTICE_GAP = 40;
    private static final RateLimiter NOTICES = new RateLimiter(NOTICE_GAP);
    private static final java.util.concurrent.atomic.AtomicInteger NOTICES_SENT =
            new java.util.concurrent.atomic.AtomicInteger();
    private static volatile GuardNotice lastNotice;
    private boolean quiet;

    public enum Verdict { PASS, LIMITED, DENIED }

    private final String name;
    private final RateLimiter limiter;
    private final Map<UUID, long[]> denials = new HashMap<>();

    public PacketGuard(String name, int interval) {
        this(name, interval, 1);
    }

    /** Garde à seau de jetons : {@code burst} messages d'avance, un jeton rendu tous les {@code interval} ticks. */
    public PacketGuard(String name, int interval, int burst) {
        this.name = name;
        this.limiter = new RateLimiter(interval, burst);
    }

    /** Limiteur puis permission ({@code null} : aucune permission demandée). */
    public Verdict check(ServerPlayer player, Predicate<ServerPlayer> permission) {
        long now = player.server.getTickCount();
        if (!limiter.tryAcquire(player.getUUID(), now)) {
            notice(player, GuardNotice.TOO_SOON);
            return Verdict.LIMITED;
        }
        if (permission != null && !permission.test(player)) {
            refused(player, now);
            notice(player, GuardNotice.DENIED);
            return Verdict.DENIED;
        }
        return Verdict.PASS;
    }

    /** Refus compté (permission ou message invalide) ; un avertissement par joueur et par minute au plus. */
    public void denied(ServerPlayer player, long now) {
        refused(player, now);
        notice(player, GuardNotice.INVALID);
    }

    /** Garde sans réponse au client (messages envoyés par tous les clients, pas par un écran d'éditeur). */
    public PacketGuard quiet() {
        this.quiet = true;
        return this;
    }

    /**
     * Dit au joueur pourquoi son message a été ignoré : un {@link GuardNotice} borné, au plus un toutes les
     * {@link #NOTICE_GAP} ticks par joueur, toutes gardes confondues ; au-delà, rien n'est envoyé.
     */
    public void notice(ServerPlayer player, byte reason) {
        if (quiet || !NOTICES.tryAcquire(player.getUUID(), player.server.getTickCount())) {
            return;
        }
        GuardNotice notice = new GuardNotice(name, reason);
        lastNotice = notice;
        NOTICES_SENT.incrementAndGet();
        if (player.connection != null) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, notice);
        }
    }

    /** Réponses envoyées depuis le démarrage, toutes gardes confondues (tests). */
    public static int notices() {
        return NOTICES_SENT.get();
    }

    public static GuardNotice lastNotice() {
        return lastNotice;
    }

    public static void forgetNotices(UUID player) {
        NOTICES.forget(player);
    }

    private void refused(ServerPlayer player, long now) {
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
        // Le joueur sait pourquoi rien ne se passe (même cadence : une fois par minute).
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                "arcadia_dungeon.guard.denied"), false);
    }

    /** Déconnexion du joueur : son suivi dans cette garde et sa cadence d'avertissements (commune) sont oubliés. */
    public void forget(UUID player) {
        limiter.forget(player);
        denials.remove(player);
        NOTICES.forget(player);
    }

    /** Arrêt du service : plus rien n'est retenu, cadence commune des avertissements comprise. */
    public void clear() {
        limiter.clear();
        denials.clear();
        NOTICES.clear();
    }
}
