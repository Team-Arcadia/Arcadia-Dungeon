package com.arcadia.dungeon.command;

import com.arcadia.dungeon.admin.AdminService;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /arcadia_dungeon admin} (opérateurs) : ouvre le menu d'administration du hub ; {@code admin quests reload}
 * relit la configuration du monde, {@code admin quests renew} force le renouvellement des quêtes du jour,
 * {@code admin quests reset <joueur>} oublie le journal d'un joueur. Se greffe sur le nœud {@code admin} de
 * {@link DungeonCommand}.
 */
public final class AdminCommand {

    private AdminCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, AdminService admin) {
        dispatcher.register(Commands.literal("arcadia_dungeon")
                .then(Commands.literal("admin")
                        .requires(source -> source.hasPermission(AdminService.PERMISSION))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            if (!admin.open(player)) {
                                context.getSource().sendFailure(
                                        Component.translatable("arcadia_dungeon.command.admin.denied"));
                                return 0;
                            }
                            return 1;
                        })
                        .then(Commands.literal("quests")
                                .then(Commands.literal("reload")
                                        .executes(context -> answer(context.getSource(), admin.reload(
                                                context.getSource().getServer(), context.getSource().getTextName()),
                                                "arcadia_dungeon.command.admin.reloaded")))
                                .then(Commands.literal("renew")
                                        .executes(context -> answer(context.getSource(), admin.renew(
                                                context.getSource().getServer(), context.getSource().getTextName()),
                                                "arcadia_dungeon.command.admin.renewed")))
                                .then(Commands.literal("reset")
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(context -> answer(context.getSource(), admin.resetPlayer(
                                                        context.getSource().getServer(),
                                                        EntityArgument.getPlayer(context, "player").getStringUUID(),
                                                        context.getSource().getTextName()),
                                                        "arcadia_dungeon.command.admin.reset")))))));
    }

    private static int answer(CommandSourceStack source, AdminService.Result result, String key) {
        if (!result.ok()) {
            source.sendFailure(Component.translatable("arcadia_dungeon.command.admin.refused", result.message()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(key), true);
        if (!result.message().isEmpty()) {
            source.sendSystemMessage(Component.translatable("arcadia_dungeon.command.admin.problems",
                    result.message()));
        }
        return 1;
    }
}
