package com.arcadia.dungeon.model;

import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.net.CommandReplies;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.server.ModPermissions;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.arcadia.dungeon.net.SkillFx;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.TreeSet;

/**
 * Commande des effets en données (permission {@code arcadia_dungeon.models.edit}, celle de l'Atelier) :
 * {@code /arcadia_dungeon fx play <id>} joue l'effet autour du joueur (teinté par sa classe),
 * {@code fx list} liste les effets livrés et publiés, {@code fx reset <id>} retire un effet publié,
 * {@code fx reload} relit le dossier du monde.
 */
public final class FxCommand {

    private FxCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, ModelService service) {
        dispatcher.register(Commands.literal("arcadia_dungeon")
                .then(Commands.literal("fx").requires(ModPermissions.command(ModPermissions.MODELS_EDIT))
                        .then(Commands.literal("play").then(Commands.argument("id", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(ids(), builder))
                                .executes(context -> play(context, service))
                                .then(Commands.argument("radius", FloatArgumentType.floatArg(0, SkillFx.MAX_REACH))
                                        .executes(context -> play(context, service))
                                        .then(Commands.argument("range", FloatArgumentType.floatArg(0,
                                                        SkillFx.MAX_REACH))
                                                .executes(context -> play(context, service))
                                                .then(Commands.argument("duration", IntegerArgumentType.integer(0,
                                                                SkillFx.MAX_DURATION))
                                                        .executes(context -> play(context, service)))))))
                        .then(Commands.literal("action").then(Commands.argument("name", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(FxStore.all().stream()
                                        .map(FxStore.Entry::id).filter(FxEffectLimits::isAction)
                                        .map(id -> id.substring(FxEffectLimits.ACTION_PREFIX.length())), builder))
                                .executes(FxCommand::action)))
                        .then(Commands.literal("list").executes(FxCommand::list))
                        .then(Commands.literal("reset").then(Commands.argument("id", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        FxStore.all().stream().map(FxStore.Entry::id), builder))
                                .executes(context -> reset(context, service))))
                        .then(Commands.literal("reload").executes(context -> reload(context, service)))));
    }

    /** Effets connus du serveur : livrés et publiés. */
    static TreeSet<String> ids() {
        TreeSet<String> all = new TreeSet<>(FxEffectLimits.BUILTIN);
        for (FxStore.Entry entry : FxStore.all()) {
            all.add(entry.id());
        }
        return all;
    }

    private static int play(CommandContext<CommandSourceStack> context, ModelService service) {
        CommandSourceStack source = context.getSource();
        String id = StringArgumentType.getString(context, "id");
        ServerPlayer player = source.getPlayer();
        if (player == null || !FxEffectLimits.validId(id) || !FxStore.known(id)) {
            CommandReplies.fail(source, Component.translatable("arcadia_dungeon.fx.unknown", id));
            return 0;
        }
        String classId = ProfileStore.get(source.getServer()).get(player.getUUID()).selected().orElse(null);
        int seen = service.fx().play(player, id, classId, optional(context, "radius"), optional(context, "range"),
                (int) optional(context, "duration"));
        CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.fx.played", id, seen), false);
        return seen;
    }

    /**
     * Essai d'une action composée publiée (lot FX3) : jouée par le serveur comme en combat, depuis le mannequin de
     * l'Atelier regardé (lot FX4, il joue son animation), sinon depuis le joueur.
     */
    private static int action(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String name = StringArgumentType.getString(context, "name");
        ServerPlayer player = source.getPlayer();
        if (player == null || !FxEffectLimits.validId(name)) {
            CommandReplies.fail(source, Component.translatable("arcadia_dungeon.fx.unknown", name));
            return 0;
        }
        net.minecraft.world.entity.LivingEntity caster = com.arcadia.dungeon.skill.ActionTrials.caster(player);
        String problem = com.arcadia.dungeon.skill.Actions.play(caster, caster == player
                ? com.arcadia.dungeon.ArcadiaDungeon.runs().runOf(player.getUUID()).orElse(null) : null, name);
        if (!problem.isEmpty()) {
            CommandReplies.fail(source, Problems.component(problem));
            return 0;
        }
        CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.fx.action.played", name), false);
        return 1;
    }

    /** Argument facultatif de contexte (rayon, portée, durée), 0 quand il manque. */
    private static float optional(CommandContext<CommandSourceStack> context, String name) {
        try {
            return name.equals("duration") ? IntegerArgumentType.getInteger(context, name)
                    : FloatArgumentType.getFloat(context, name);
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        for (String id : ids()) {
            FxStore.Entry entry = FxStore.get(id);
            CommandReplies.ok(source, () -> entry == null
                    ? Component.translatable("arcadia_dungeon.fx.list.builtin", id)
                    : Component.translatable("arcadia_dungeon.fx.list.published", id, entry.json().length,
                    entry.by().isEmpty() ? "?" : entry.by()), false);
        }
        return ids().size();
    }

    private static int reset(CommandContext<CommandSourceStack> context, ModelService service) {
        CommandSourceStack source = context.getSource();
        String id = StringArgumentType.getString(context, "id");
        if (!FxEffectLimits.validEntry(id) || !service.fx().reset(source.getServer(), source.getTextName(), id)) {
            CommandReplies.fail(source, Component.translatable("arcadia_dungeon.fx.reset.none", id));
            return 0;
        }
        CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.fx.reset.done", id), true);
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> context, ModelService service) {
        CommandSourceStack source = context.getSource();
        service.fx().reload(source.getServer(), count -> {
            if (count < 0) {
                CommandReplies.fail(source, Component.translatable("arcadia_dungeon.fx.reload.failed"));
            } else {
                CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.fx.reload.done", count),
                        true);
            }
        });
        return 1;
    }
}
