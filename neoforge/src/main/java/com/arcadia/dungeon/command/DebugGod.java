package com.arcadia.dungeon.command;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mode « dieu » des commandes de débogage ({@code debug god on|off}, option {@code safe} de {@code debug tp room}) :
 * les dégâts reçus par le joueur sont annulés (écouteur {@code LivingIncomingDamageEvent} branché dans
 * {@code ArcadiaDungeon}), sauf ceux qui passent outre l'invulnérabilité (le vide). Le joueur n'est PAS rendu
 * invulnérable au sens du jeu : un joueur invulnérable n'est plus vu comme une cible ({@code canBeSeenAsEnemy}), les
 * ennemis et les boss cesseraient de l'attaquer et la salle ne pourrait plus être testée. Le mode tient à l'identité
 * du joueur, donc il survit à une réapparition après une chute. Il est retiré à la main, à l'échéance d'un mode
 * limité, au départ du joueur de la partie, à la fin de la partie et à la déconnexion : le mode ne survit jamais à la
 * partie qui l'a demandé. Thread serveur.
 */
public final class DebugGod {

    /** Durée du mode donné par l'option {@code safe} de la téléportation. */
    public static final int SAFE_TICKS = 200;
    private static final long FOREVER = Long.MAX_VALUE;

    /** Joueur → tick serveur d'échéance. */
    private static final Map<UUID, Long> ACTIVE = new ConcurrentHashMap<>();

    private DebugGod() {}

    /** Allume le mode ; {@code ticks} ≤ 0 : jusqu'à ce qu'on l'éteigne ou que la partie finisse. */
    public static void on(ServerPlayer player, int ticks) {
        ACTIVE.put(player.getUUID(), ticks <= 0 ? FOREVER : player.server.getTickCount() + (long) ticks);
    }

    /** Éteint le mode ; faux s'il n'était pas allumé. */
    public static boolean off(ServerPlayer player) {
        return ACTIVE.remove(player.getUUID()) != null;
    }

    public static boolean active(UUID player) {
        return ACTIVE.containsKey(player);
    }

    /** Vrai si ces dégâts doivent être annulés : joueur en mode dieu et dégâts qui ne passent pas outre (vide). */
    public static boolean absorbs(ServerPlayer player, DamageSource source) {
        return !ACTIVE.isEmpty() && ACTIVE.containsKey(player.getUUID())
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    /** Le joueur quitte la partie, la partie finit ou il se déconnecte : le mode tombe. */
    public static void release(ServerPlayer player) {
        off(player);
    }

    /** Déconnexion : le mode tombe (rien n'est gardé dans la sauvegarde du joueur). */
    public static void forget(ServerPlayer player) {
        off(player);
    }

    /** Arrêt du serveur : tous les modes tombent. */
    public static void stop(MinecraftServer server) {
        ACTIVE.clear();
    }

    /** Une fois par seconde : modes limités échus, joueurs partis. */
    public static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty() || server.getTickCount() % 20 != 0) {
            return;
        }
        long now = server.getTickCount();
        Iterator<Map.Entry<UUID, Long>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> entry = it.next();
            if (server.getPlayerList().getPlayer(entry.getKey()) == null || entry.getValue() <= now) {
                it.remove();
            }
        }
    }
}
