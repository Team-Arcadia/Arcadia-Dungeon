package com.arcadia.dungeon.server;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;

/**
 * Renvoie l'arbre de commandes à un joueur quand ce qu'il a le droit de voir change : l'option
 * {@code debug.debugCommands} ou l'un de ses nœuds de permission du mod. Sans cela, une branche apparue ou retirée
 * ne se voit qu'à la reconnexion. Une fois par seconde : un masque de bits par joueur, comparé au précédent ;
 * aucun envoi tant que rien ne change, aucune allocation après la première seconde d'un joueur.
 */
public final class CommandTreeSync {
    private static final int EVERY = 20;
    private static final Map<UUID, int[]> SEEN = new HashMap<>();
    private static final AtomicInteger SENT = new AtomicInteger();

    private CommandTreeSync() {}

    public static void install(IEventBus bus) {
        bus.addListener((ServerTickEvent.Post event) -> {
            if (event.getServer().getTickCount() % EVERY == 0) {
                check(event.getServer());
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> SEEN.remove(event.getEntity().getUUID()));
        bus.addListener((ServerStoppedEvent event) -> SEEN.clear());
    }

    /** Compare les droits de chaque joueur connecté à ceux déjà vus ; renvoie l'arbre à ceux qui ont changé. */
    public static void check(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            check(server, player);
        }
    }

    /** Vrai si l'arbre a été renvoyé à ce joueur. */
    public static boolean check(MinecraftServer server, ServerPlayer player) {
        int now = mask(player);
        int[] seen = SEEN.get(player.getUUID());
        if (seen == null) {
            // Première vue : l'arbre vient d'être envoyé par la connexion.
            SEEN.put(player.getUUID(), new int[] {now});
            return false;
        }
        if (seen[0] == now) {
            return false;
        }
        seen[0] = now;
        SENT.incrementAndGet();
        server.getCommands().sendCommands(player);
        return true;
    }

    private static int mask(ServerPlayer player) {
        int mask = ServerSettings.debugCommands() ? 1 : 0;
        int bit = 2;
        for (PermissionNode<Boolean> node : ModPermissions.ALL) {
            if (ModPermissions.has(player, node)) {
                mask |= bit;
            }
            bit <<= 1;
        }
        return mask;
    }

    /** Arbres renvoyés depuis le démarrage (tests). */
    public static int sent() {
        return SENT.get();
    }
}
