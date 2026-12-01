package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;

/**
 * {@code /arcadia_dungeon traptest <piège>} (opérateurs) : pose devant soi un essai du piège, sans dégâts, retiré
 * seul à la fin du coup ; {@code traptest clear} l'arrête.
 */
public final class TrapTestCommand {

    static final int PERMISSION = 2;

    private TrapTestCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(ArcadiaDungeon.MOD_ID)
                .then(Commands.literal("traptest")
                        .requires(com.arcadia.dungeon.server.ModPermissions.command(
                                com.arcadia.dungeon.server.ModPermissions.TRAPTEST))
                        .then(Commands.literal("clear").executes(context -> {
                            TrapPreviews.stop(context.getSource().getPlayerOrException().getUUID());
                            return 1;
                        }))
                        .then(Commands.argument("trap", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        Arrays.asList(TrapKind.ids()), builder))
                                .executes(context -> run(context.getSource(),
                                        StringArgumentType.getString(context, "trap"))))));
    }

    private static int run(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        TrapKind kind = TrapKind.parse(id);
        if (kind == null || !TrapPreviews.spawn(player, kind)) {
            source.sendFailure(Component.translatable("arcadia_dungeon.traptest.unknown", id));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("arcadia_dungeon.traptest.started",
                Component.translatable("arcadia_dungeon.trap." + kind.id())), false);
        return 1;
    }
}
