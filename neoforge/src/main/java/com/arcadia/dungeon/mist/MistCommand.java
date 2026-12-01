package com.arcadia.dungeon.mist;

import com.arcadia.dungeon.item.ModItems;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * {@code /arcadia_dungeon mist give [joueurs]} (le sceptre), {@code mist tint <green|red|blue|black>} (teinte de la
 * boule), {@code mist leave} (retour immédiat depuis la salle). Opérateurs seulement.
 */
public final class MistCommand {

    private MistCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        List<String> tints = Arrays.stream(OrbTint.values()).map(OrbTint::id).toList();
        dispatcher.register(Commands.literal("arcadia_dungeon").then(Commands.literal("mist")
                .requires(com.arcadia.dungeon.server.ModPermissions.command(com.arcadia.dungeon.server.ModPermissions.MIST))
                .then(Commands.literal("give")
                        .executes(ctx -> give(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> give(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets")))))
                .then(Commands.literal("tint").then(Commands.argument("tint", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(tints, builder))
                        .executes(ctx -> {
                            OrbTint tint = OrbTint.byId(StringArgumentType.getString(ctx, "tint"));
                            if (tint == null) {
                                ctx.getSource().sendFailure(Component.translatable("arcadia_dungeon.mist.bad_tint"));
                                return 0;
                            }
                            MistTravel.INSTANCE.setTint(ctx.getSource().getServer(), tint);
                            ctx.getSource().sendSuccess(() -> Component.translatable("arcadia_dungeon.mist.tint_set",
                                    Component.translatable("arcadia_dungeon.mist.tint." + tint.id())), true);
                            return 1;
                        })))
                .then(Commands.literal("leave").executes(ctx ->
                        MistTravel.INSTANCE.leave(ctx.getSource().getPlayerOrException()) ? 1 : 0))));
    }

    private static int give(CommandSourceStack source, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            ItemStack stack = new ItemStack(ModItems.MIST_SCEPTER.get());
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
        source.sendSuccess(() -> Component.translatable("arcadia_dungeon.mist.given", players.size()), true);
        return players.size();
    }
}
