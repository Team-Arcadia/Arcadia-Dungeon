package com.arcadia.dungeon.net;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Réponses des commandes du mod : le message de chat habituel (traduit par le client) et, pour un joueur, un
 * {@link CommandResult} qui porte la clé et les arguments. L'Atelier et le MCP lisent ce résultat, pas la couleur
 * du chat. Un message qui n'est pas une traduction part avec le code {@link #LITERAL} et son texte en argument.
 */
public final class CommandReplies {
    public static final String LITERAL = "literal";
    /** Dernier résultat envoyé à un joueur (tests). */
    private static volatile CommandResult last;

    private CommandReplies() {}

    public static void fail(CommandSourceStack source, Component message) {
        source.sendFailure(message);
        send(source, false, message);
    }

    public static void ok(CommandSourceStack source, Supplier<Component> message, boolean broadcast) {
        source.sendSuccess(message, broadcast);
        send(source, true, message.get());
    }

    /** Résultat structuré d'un message (clé de traduction et arguments en texte). */
    public static CommandResult of(boolean ok, Component message) {
        if (message.getContents() instanceof TranslatableContents translation) {
            List<String> args = new ArrayList<>();
            for (Object arg : translation.getArgs()) {
                args.add(arg instanceof Component part ? part.getString() : String.valueOf(arg));
            }
            return new CommandResult(ok, translation.getKey(), args);
        }
        return new CommandResult(ok, LITERAL, List.of(message.getString()));
    }

    private static void send(CommandSourceStack source, boolean ok, Component message) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return;
        }
        CommandResult result = of(ok, message);
        last = result;
        if (player.connection != null) {
            PacketDistributor.sendToPlayer(player, result);
        }
    }

    public static CommandResult last() {
        return last;
    }

    public static void forgetLast() {
        last = null;
    }
}
