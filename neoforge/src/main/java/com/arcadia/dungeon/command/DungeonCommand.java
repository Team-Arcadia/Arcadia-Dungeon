package com.arcadia.dungeon.command;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.GenerationException;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.Seeds;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.net.HubStates;
import com.arcadia.dungeon.run.RunAnswer;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.world.DungeonBuilder;
import com.arcadia.dungeon.world.DungeonDimension;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import com.arcadia.dungeon.world.ReturnPoint;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;
import java.util.function.Function;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Commandes : {@code hub}, {@code class <id>}, {@code lobby create <donjon> [seed]},
 * {@code lobby join <joueur>}, {@code lobby start}, {@code leave} ; pour les opérateurs
 * {@code generate [seed] [kit]} et {@code admin stop <joueur>}. La boucle se joue sans écran.
 */
public final class DungeonCommand {

    private static final ResourceLocation DEFAULT_KIT = ArcadiaDungeon.id("test");

    private DungeonCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                KitRegistry kits, DungeonBuilder builder, RunManager runs) {
        dispatcher.register(Commands.literal(ArcadiaDungeon.MOD_ID)
                .then(Commands.literal("hub")
                        .executes(context -> hub(context.getSource(), runs)))
                .then(Commands.literal("class")
                        .then(Commands.argument("class", ResourceLocationArgument.id())
                                .suggests((context, suggestions) ->
                                        SharedSuggestionProvider.suggestResource(runs.classes().ids(), suggestions))
                                .executes(context -> answer(context.getSource(), player -> runs.selectClass(player,
                                        ResourceLocationArgument.getId(context, "class").toString()), "class_selected"))))
                .then(Commands.literal("lobby")
                        .then(Commands.literal("create")
                                .then(Commands.argument("dungeon", ResourceLocationArgument.id())
                                        .suggests((context, suggestions) ->
                                                SharedSuggestionProvider.suggestResource(runs.dungeons().ids(), suggestions))
                                        .executes(context -> answer(context.getSource(), player -> runs.create(player,
                                                ResourceLocationArgument.getId(context, "dungeon").toString(),
                                                ThreadLocalRandom.current().nextLong()), "lobby_created"))
                                        .then(Commands.argument("seed", StringArgumentType.string())
                                                .executes(context -> answer(context.getSource(), player -> runs.create(player,
                                                        ResourceLocationArgument.getId(context, "dungeon").toString(),
                                                        Seeds.parse(StringArgumentType.getString(context, "seed"))),
                                                        "lobby_created")))))
                        .then(Commands.literal("join")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> {
                                            UUID target = EntityArgument.getPlayer(context, "player").getUUID();
                                            return answer(context.getSource(), player -> runs.join(player, target),
                                                    "lobby_joined");
                                        })))
                        .then(Commands.literal("start")
                                .executes(context -> answer(context.getSource(), runs::start, null))))
                .then(Commands.literal("admin")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("stop")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> {
                                            if (runs.stop(EntityArgument.getPlayer(context, "player").getUUID())) {
                                                context.getSource().sendSuccess(() -> message("stopped"), true);
                                                return 1;
                                            }
                                            context.getSource().sendFailure(RunAnswer.NOT_IN_RUN.message());
                                            return 0;
                                        }))))
                .then(Commands.literal("generate")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> generate(context.getSource(), kits, builder,
                                ThreadLocalRandom.current().nextLong(), DEFAULT_KIT))
                        .then(Commands.argument("seed", StringArgumentType.string())
                                .executes(context -> generate(context.getSource(), kits, builder,
                                        Seeds.parse(StringArgumentType.getString(context, "seed")), DEFAULT_KIT))
                                .then(Commands.argument("kit", ResourceLocationArgument.id())
                                        .suggests((context, suggestions) ->
                                                SharedSuggestionProvider.suggestResource(kits.ids(), suggestions))
                                        .executes(context -> generate(context.getSource(), kits, builder,
                                                Seeds.parse(StringArgumentType.getString(context, "seed")),
                                                ResourceLocationArgument.getId(context, "kit"))))))
                // Accessible à tous : sort d'un donjon.
                .then(Commands.literal("leave")
                        .executes(context -> leave(context.getSource(), runs))));
    }

    private static int generate(CommandSourceStack source, KitRegistry kits, DungeonBuilder builder,
                                long seed, ResourceLocation kitId) {
        Kit kit = kits.get(kitId).orElse(null);
        if (kit == null) {
            source.sendFailure(message("unknown_kit", kitId.toString()));
            return 0;
        }
        ServerLevel level = source.getServer().getLevel(DungeonDimension.KEY);
        if (level == null) {
            source.sendFailure(message("no_dimension"));
            return 0;
        }
        PreparedDungeon dungeon;
        try {
            Layout layout = DungeonAssembler.assemble(kit, seed);
            dungeon = PreparedDungeon.prepare(source.getServer().getStructureManager(), layout);
        } catch (GenerationException | IllegalStateException e) {
            ArcadiaDungeon.LOGGER.error("Génération impossible (kit {}, seed {})", kitId, seed, e);
            source.sendFailure(message("failed", e.getMessage()));
            return 0;
        }
        BlockPos origin = InstanceSlots.allocate(level);
        // La seed est affichée en texte : un Long ne doit pas être mis en forme par la langue.
        String seedText = Long.toString(seed);
        source.sendSuccess(() -> message("generating", seedText, dungeon.size()), false);
        ServerPlayer player = source.getPlayer();
        UUID playerId = player == null ? null : player.getUUID();
        builder.submit(level, dungeon, origin,
                () -> {
                    ServerPlayer current = playerId == null
                            ? null : source.getServer().getPlayerList().getPlayer(playerId);
                    if (current != null) {
                        enter(current, level, dungeon.playerSpawn(origin));
                    }
                    source.sendSuccess(() -> message("ready", seedText,
                            origin.getX(), origin.getY(), origin.getZ()), false);
                },
                error -> source.sendFailure(message("failed", error)));
        return 1;
    }

    private static void enter(ServerPlayer player, ServerLevel level, BlockPos spawn) {
        ReturnPoint.remember(player);
        player.teleportTo(level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
    }

    /** Quitte la partie, ou à défaut le donjon posé par {@code generate}. */
    private static int leave(CommandSourceStack source, RunManager runs) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (runs.leave(player, LeaveReason.QUIT).ok()) {
            return 1;
        }
        if (ReturnPoint.sendBack(player)) {
            source.sendSuccess(() -> message("returned"), false);
            return 1;
        }
        source.sendFailure(message("not_in_dungeon"));
        return 0;
    }

    /** Ouvre l'écran du hub chez le client ; l'état est aussi donné en texte (jouable sans écran). */
    private static int hub(CommandSourceStack source, RunManager runs) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ArcadiaDungeon.net().send(player, HubStates.build(runs, player, true));
        source.sendSuccess(() -> message("hub"), false);
        runs.runOf(player.getUUID()).ifPresent(run -> source.sendSuccess(() -> message("hub_run",
                Component.translatable(run.definition().nameKey()), run.run().playerCount(),
                run.phase().name().toLowerCase(java.util.Locale.ROOT)), false));
        return 1;
    }

    private static int answer(CommandSourceStack source, Function<ServerPlayer, RunAnswer> action, String success)
            throws CommandSyntaxException {
        RunAnswer answer = action.apply(source.getPlayerOrException());
        if (!answer.ok()) {
            source.sendFailure(answer.message());
            return 0;
        }
        if (success != null) {
            source.sendSuccess(() -> message(success), false);
        }
        return 1;
    }

    private static Component message(String key, Object... arguments) {
        return Component.translatable(ArcadiaDungeon.MOD_ID + ".command." + key, arguments);
    }
}
