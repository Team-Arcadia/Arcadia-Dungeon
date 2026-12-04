package com.arcadia.dungeon.model;

import com.arcadia.dungeon.archive.DeferredFiles;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Échec d'écriture d'un fichier de modèle, de clip ou d'effet ({@link DeferredFiles}) : le staff connecté est
 * prévenu sur le thread serveur, une fois toutes les {@value #EVERY} ticks au plus.
 */
final class WriteAlerts {

    /** Ticks entre deux alertes. */
    private static final int EVERY = 1200;
    private static long last = Long.MIN_VALUE / 2;

    private WriteAlerts() {}

    /** Surveille les écritures sous {@code root} ({@code <monde>/arcadia_dungeon}). */
    static void install(MinecraftServer server, Path root, Supplier<Predicate<ServerPlayer>> mayEdit) {
        DeferredFiles.onFailure(file -> {
            if (file.startsWith(root)) {
                server.execute(() -> alert(server, root.relativize(file).toString(), mayEdit.get()));
            }
        });
    }

    private static void alert(MinecraftServer server, String file, Predicate<ServerPlayer> mayEdit) {
        long now = server.getTickCount();
        if (now - last < EVERY) {
            return;
        }
        last = now;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (mayEdit.test(player)) {
                player.sendSystemMessage(Component.translatable("arcadia_dungeon.model.write_failed", file)
                        .withStyle(ChatFormatting.RED));
            }
        }
    }
}
