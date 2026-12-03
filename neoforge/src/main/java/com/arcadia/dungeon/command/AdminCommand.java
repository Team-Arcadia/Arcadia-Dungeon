package com.arcadia.dungeon.command;

import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.core.economy.Economy;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.progression.Levels;
import com.arcadia.dungeon.net.CheatAction;
import com.arcadia.dungeon.talent.TalentStore;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /arcadia_dungeon admin} (opérateurs) : ouvre le menu d'administration du hub ; {@code admin quests reload}
 * relit la configuration du monde, {@code admin quests renew} force le renouvellement des quêtes du jour,
 * {@code admin quests reset <joueur>} oublie le journal d'un joueur. Se greffe sur le nœud {@code admin} de
 * {@link DungeonCommand}. {@code /arcadia_dungeon cheat <joueur> ...} : les triches de l'onglet Triche (level, xp,
 * coins, talents, gear, quests, heal, class).
 */
public final class AdminCommand {

    private AdminCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, AdminService admin) {
        dispatcher.register(Commands.literal("arcadia_dungeon")
                .then(Commands.literal("admin")
                        .requires(com.arcadia.dungeon.server.ModPermissions.command(
                                com.arcadia.dungeon.server.ModPermissions.ADMIN))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            if (!admin.open(player)) {
                                com.arcadia.dungeon.net.CommandReplies.fail(context.getSource(), 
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
                                                        "arcadia_dungeon.command.admin.reset"))))))
                .then(Commands.literal("cheat")
                        .requires(com.arcadia.dungeon.server.ModPermissions.command(
                                com.arcadia.dungeon.server.ModPermissions.ADMIN))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.literal("level").then(amount(admin, CheatAction.LEVEL_SET, 1,
                                        Levels.MAX_LEVEL, true)))
                                .then(Commands.literal("xp").then(amount(admin, CheatAction.XP_ADD, 1, Levels.MAX_XP,
                                        true)))
                                .then(Commands.literal("coins")
                                        .then(Commands.literal("add").then(amount(admin, CheatAction.COINS_ADD, 1,
                                                Economy.MAX_BALANCE, false)))
                                        .then(Commands.literal("take").then(amount(admin, CheatAction.COINS_TAKE, 1,
                                                Economy.MAX_BALANCE, false)))
                                        .then(Commands.literal("set").then(amount(admin, CheatAction.COINS_SET, 0,
                                                Economy.MAX_BALANCE, false))))
                                .then(Commands.literal("talents")
                                        .then(Commands.literal("add").then(amount(admin, CheatAction.TALENT_POINTS, 1,
                                                TalentStore.MAX_BONUS, true)))
                                        .then(Commands.literal("reset").executes(context -> cheat(context, admin,
                                                CheatAction.TALENT_RESET, "", "", 0))))
                                .then(Commands.literal("gear")
                                        .then(Commands.argument("piece", ResourceLocationArgument.id())
                                                .then(Commands.argument("rarity", IntegerArgumentType.integer(0,
                                                                Rarity.values().length - 1))
                                                        .executes(context -> cheat(context, admin, CheatAction.GEAR,
                                                                "", ResourceLocationArgument.getId(context, "piece")
                                                                        .toString(),
                                                                IntegerArgumentType.getInteger(context, "rarity"))))))
                                .then(Commands.literal("quests")
                                        .then(Commands.literal("complete").executes(context -> cheat(context, admin,
                                                CheatAction.QUESTS_COMPLETE, "", "", 0)))
                                        .then(Commands.literal("reset").executes(context -> cheat(context, admin,
                                                CheatAction.QUESTS_RESET, "", "", 0))))
                                .then(Commands.literal("heal").executes(context -> cheat(context, admin,
                                        CheatAction.HEAL, "", "", 0)))
                                .then(Commands.literal("class")
                                        .then(Commands.argument("class", ResourceLocationArgument.id())
                                                .executes(context -> cheat(context, admin, CheatAction.CLASS,
                                                        ResourceLocationArgument.getId(context, "class").toString(),
                                                        "", 0)))))));
    }

    /** {@code <valeur> [classe]} : valeur bornée, classe facultative (sinon la classe active). */
    private static com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, ?> amount(AdminService admin,
            int kind, int min, int max, boolean withClass) {
        var node = Commands.argument("amount", IntegerArgumentType.integer(min, max))
                .executes(context -> cheat(context, admin, kind, "", "",
                        IntegerArgumentType.getInteger(context, "amount")));
        if (withClass) {
            node.then(Commands.argument("class", ResourceLocationArgument.id())
                    .executes(context -> cheat(context, admin, kind,
                            ResourceLocationArgument.getId(context, "class").toString(), "",
                            IntegerArgumentType.getInteger(context, "amount"))));
        }
        return node;
    }

    private static int cheat(CommandContext<CommandSourceStack> context, AdminService admin, int kind, String classId,
                             String arg, int amount) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        AdminService.Result result = admin.cheat(source.getServer(), source.getTextName(), target,
                new CheatAction(kind, "", classId, arg, amount));
        if (!result.ok()) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, Component.translatable("arcadia_dungeon.command.admin.refused", com.arcadia.dungeon.model.Problems.list(result.message())));
            return 0;
        }
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.command.admin.cheated", com.arcadia.dungeon.model.Problems.list(result.message())),
                true);
        return 1;
    }

    private static int answer(CommandSourceStack source, AdminService.Result result, String key) {
        if (!result.ok()) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, Component.translatable("arcadia_dungeon.command.admin.refused", com.arcadia.dungeon.model.Problems.list(result.message())));
            return 0;
        }
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable(key), true);
        if (!result.message().isEmpty()) {
            source.sendSystemMessage(Component.translatable("arcadia_dungeon.command.admin.problems",
                    result.message()));
        }
        return 1;
    }
}
