package com.arcadia.dungeon.fxlab;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;

/**
 * {@code /arcadia_dungeon spelltest <sort>} (opérateurs) : lance un sort d'essai sur la créature visée ;
 * {@code spelltest list} affiche les sorts, cliquables ; {@code spelltest dummy} pose un mannequin,
 * {@code spelltest clear} les retire. Se greffe sur le nœud racine de la commande du mod.
 */
public final class SpellLabCommand {

    public static final int PERMISSION = 2;

    private SpellLabCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(ArcadiaDungeon.MOD_ID)
                .then(Commands.literal("spelltest")
                        .requires(com.arcadia.dungeon.server.ModPermissions.command(
                                com.arcadia.dungeon.server.ModPermissions.SPELLTEST))
                        .executes(context -> list(context.getSource()))
                        .then(Commands.literal("list").executes(context -> list(context.getSource())))
                        .then(Commands.literal("dummy").executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            if (SpellLab.spawnDummy(player) == null) {
                                return 0;
                            }
                            context.getSource().sendSuccess(() ->
                                    Component.translatable("arcadia_dungeon.spelltest.dummy"), false);
                            return 1;
                        }))
                        .then(Commands.literal("clear").executes(context -> {
                            int n = SpellLab.clearDummies(context.getSource().getLevel());
                            context.getSource().sendSuccess(() ->
                                    Component.translatable("arcadia_dungeon.spelltest.cleared", n), false);
                            return n;
                        }))
                        .then(Commands.argument("spell", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(LabSpell.values()).map(LabSpell::id), builder))
                                .executes(context -> cast(context.getSource(),
                                        StringArgumentType.getString(context, "spell"))))));
    }

    private static int cast(CommandSourceStack source, String id) throws
            com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        LabSpell spell = LabSpell.byId(id).orElse(null);
        if (spell == null) {
            source.sendFailure(Component.translatable("arcadia_dungeon.spelltest.unknown", id));
            return 0;
        }
        if (!SpellLab.castAimed(player, spell)) {
            source.sendFailure(Component.translatable("arcadia_dungeon.spelltest.no_target",
                    Component.translatable(spell.nameKey())));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("arcadia_dungeon.spelltest.cast",
                Component.translatable(spell.nameKey())), false);
        return 1;
    }

    private static int list(CommandSourceStack source) {
        MutableComponent line = Component.translatable("arcadia_dungeon.spelltest.list");
        for (LabSpell spell : LabSpell.values()) {
            String command = "/" + ArcadiaDungeon.MOD_ID + " spelltest " + spell.id();
            line.append(Component.literal("\n "));
            line.append(Component.literal("[").append(Component.translatable(spell.nameKey())).append("]")
                    .withStyle(Style.EMPTY.withColor(ChatFormatting.GOLD)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                    Component.translatable(spell.descKey())))));
            line.append(Component.literal(" " + spell.id()).withStyle(ChatFormatting.DARK_GRAY));
        }
        source.sendSuccess(() -> line, false);
        return LabSpell.values().length;
    }
}
