package com.arcadia.dungeon.command;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.GenerationException;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.Seeds;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.editor.EditorService;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.net.HubStates;
import com.arcadia.dungeon.run.RunAnswer;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.sanctuary.SanctuaryService;
import com.arcadia.dungeon.server.ModPermissions;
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
 * {@code generate [seed] [kit]}, {@code admin stop <joueur>} et {@code editor open <kit> <pièce>},
 * {@code editor save}, {@code editor close} (éditeur de salles, docs/EDITEUR.md), {@code sanctuary place [dungeon]}, {@code sanctuary rebuild}
 * (lieu central, docs/LIEU-CENTRAL.md) ; pour tous {@code sanctuary go}. La boucle se joue sans écran.
 */
public final class DungeonCommand {

    private static final ResourceLocation DEFAULT_KIT = ArcadiaDungeon.id("test");

    private DungeonCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                KitRegistry kits, DungeonBuilder builder, RunManager runs, EditorService editor,
                                SanctuaryService sanctuary) {
        dispatcher.register(Commands.literal(ArcadiaDungeon.MOD_ID)
                .then(Commands.literal("hub")
                        .executes(context -> hub(context.getSource(), runs)))
                .then(Commands.literal("class")
                        .then(Commands.argument("class", ResourceLocationArgument.id())
                                .suggests((context, suggestions) ->
                                        SharedSuggestionProvider.suggestResource(runs.classes().ids(), suggestions))
                                .executes(context -> answer(context.getSource(), player -> runs.selectClass(player,
                                        id(context, "class").toString()), "class_selected"))))
                .then(Commands.literal("lobby")
                        .then(Commands.literal("create")
                                .then(Commands.argument("dungeon", ResourceLocationArgument.id())
                                        .suggests((context, suggestions) ->
                                                SharedSuggestionProvider.suggestResource(runs.dungeons().ids(), suggestions))
                                        .executes(context -> answer(context.getSource(), player -> runs.create(player,
                                                id(context, "dungeon").toString(),
                                                ThreadLocalRandom.current().nextLong()), "lobby_created"))
                                        .then(Commands.argument("seed", StringArgumentType.string())
                                                .executes(context -> answer(context.getSource(), player -> runs.create(player,
                                                        id(context, "dungeon").toString(),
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
                        .requires(ModPermissions.command(ModPermissions.ADMIN))
                        .then(Commands.literal("stop")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(context -> {
                                            if (runs.stop(EntityArgument.getPlayer(context, "player").getUUID())) {
                                                com.arcadia.dungeon.net.CommandReplies.ok(context.getSource(), () -> message("stopped"), true);
                                                return 1;
                                            }
                                            com.arcadia.dungeon.net.CommandReplies.fail(context.getSource(), RunAnswer.NOT_IN_RUN.message());
                                            return 0;
                                        }))))
                .then(Commands.literal("generate")
                        .requires(ModPermissions.command(ModPermissions.GENERATE))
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
                                                id(context, "kit"))))))
                .then(Commands.literal("editor")
                        .requires(ModPermissions.command(ModPermissions.EDITOR))
                        .then(Commands.literal("open")
                                .then(Commands.argument("kit", ResourceLocationArgument.id())
                                        .suggests((context, suggestions) ->
                                                SharedSuggestionProvider.suggestResource(kits.ids(), suggestions))
                                        .then(Commands.argument("piece", StringArgumentType.word())
                                                .suggests((context, suggestions) -> SharedSuggestionProvider.suggest(
                                                        kits.get(id(context, "kit"))
                                                                .map(kit -> kit.pieces().stream().map(p -> p.id()).toList())
                                                                .orElse(java.util.List.of()), suggestions))
                                                .executes(context -> editor(context.getSource(), editor, player ->
                                                        editor.openWorkshop(player, id(context, "kit"),
                                                                StringArgumentType.getString(context, "piece")))))))
                        .then(Commands.literal("save")
                                .executes(context -> editor(context.getSource(), editor, player -> editor.save(player, false))))
                        .then(Commands.literal("close")
                                .executes(context -> editor(context.getSource(), editor, editor::close))))
                .then(Commands.literal("sanctuary")
                        .then(Commands.literal("place")
                                .requires(ModPermissions.command(ModPermissions.SANCTUARY_PLACE))
                                .executes(context -> placeHere(context.getSource(), sanctuary))
                                .then(Commands.literal("dungeon")
                                        .executes(context -> placed(context.getSource(),
                                                sanctuary.placeInDungeonDimension(context.getSource().getServer())))))
                        .then(Commands.literal("rebuild")
                                .requires(ModPermissions.command(ModPermissions.SANCTUARY_PLACE))
                                .executes(context -> placed(context.getSource(),
                                        sanctuary.rebuild(context.getSource().getServer()))))
                        .then(Commands.literal("go")
                                .requires(ModPermissions.command(ModPermissions.SANCTUARY_GO))
                                .executes(context -> goToSanctuary(context.getSource(), runs, sanctuary))))
                // Accessible à tous : sort d'un donjon.
                .then(Commands.literal("leave")
                        .executes(context -> leave(context.getSource(), runs))));
    }

    private static int generate(CommandSourceStack source, KitRegistry kits, DungeonBuilder builder,
                                long seed, ResourceLocation kitId) {
        Kit kit = kits.get(kitId).orElse(null);
        if (kit == null) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, message("unknown_kit", kitId.toString()));
            return 0;
        }
        ServerLevel level = source.getServer().getLevel(DungeonDimension.KEY);
        if (level == null) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, message("no_dimension"));
            return 0;
        }
        PreparedDungeon dungeon;
        try {
            Layout layout = DungeonAssembler.assemble(kit, seed);
            dungeon = PreparedDungeon.prepare(source.getServer().getStructureManager(), layout);
        } catch (GenerationException | IllegalStateException e) {
            ArcadiaDungeon.LOGGER.error("Génération impossible (kit {}, seed {})", kitId, seed, e);
            com.arcadia.dungeon.net.CommandReplies.fail(source, message("failed", com.arcadia.dungeon.model.Problems.list(e.getMessage())));
            return 0;
        }
        BlockPos origin = InstanceSlots.allocate(level);
        // La seed est affichée en texte : un Long ne doit pas être mis en forme par la langue.
        String seedText = Long.toString(seed);
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("generating", seedText, dungeon.size()), false);
        ServerPlayer player = source.getPlayer();
        UUID playerId = player == null ? null : player.getUUID();
        builder.submit(level, dungeon, origin,
                () -> {
                    ServerPlayer current = playerId == null
                            ? null : source.getServer().getPlayerList().getPlayer(playerId);
                    if (current != null) {
                        enter(current, level, dungeon.playerSpawn(origin));
                        com.arcadia.dungeon.marker.DecorSync.sendGenerated(current, origin, dungeon.markers(origin));
                    }
                    com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("ready", seedText,
                            origin.getX(), origin.getY(), origin.getZ()), false);
                },
                error -> com.arcadia.dungeon.net.CommandReplies.fail(source, message("failed", error)));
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
            com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("returned"), false);
            return 1;
        }
        com.arcadia.dungeon.net.CommandReplies.fail(source, message("not_in_dungeon"));
        return 0;
    }

    /** Ouvre l'écran du hub chez le client ; l'état est aussi donné en texte (jouable sans écran). */
    private static int hub(CommandSourceStack source, RunManager runs) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ArcadiaDungeon.net().send(player, HubStates.build(runs, player, true));
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("hub"), false);
        runs.runOf(player.getUUID()).ifPresent(run -> com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("hub_run",
                Component.translatable(run.definition().nameKey()), run.run().playerCount(),
                run.phase().name().toLowerCase(java.util.Locale.ROOT)), false));
        return 1;
    }

    /** Pose le lieu central autour de l'opérateur : il se retrouve à l'arrivée. */
    private static int placeHere(CommandSourceStack source, SanctuaryService sanctuary) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPos origin = sanctuary.originFor(player.blockPosition()).orElse(null);
        if (origin == null) {
            return placed(source, SanctuaryService.Placed.NO_LAYOUT);
        }
        return placed(source, sanctuary.place(player.serverLevel(), origin));
    }

    private static int placed(CommandSourceStack source, SanctuaryService.Placed placed) {
        if (!placed.ok()) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, message("sanctuary_" + placed.name().toLowerCase(java.util.Locale.ROOT)));
            return 0;
        }
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message("sanctuary_placed"), true);
        return 1;
    }

    private static int goToSanctuary(CommandSourceStack source, RunManager runs, SanctuaryService sanctuary)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (runs.isInside(player)) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, message("sanctuary_in_run"));
            return 0;
        }
        if (!sanctuary.sendTo(player)) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, message("sanctuary_none"));
            return 0;
        }
        if (source.hasPermission(2) && SanctuaryService.outdated(source.getServer())) {
            source.sendSystemMessage(message("sanctuary_outdated"));
        }
        return 1;
    }

    private static int editor(CommandSourceStack source, EditorService editor,
                              Function<ServerPlayer, EditorService.Result> action) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        EditorService.Result result = editor.reply(player, action.apply(player));
        if (!result.ok()) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, result.answer().message(result.detail()));
            return 0;
        }
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> result.answer().message(result.detail()), true);
        return 1;
    }

    private static int answer(CommandSourceStack source, Function<ServerPlayer, RunAnswer> action, String success)
            throws CommandSyntaxException {
        RunAnswer answer = action.apply(source.getPlayerOrException());
        if (!answer.ok()) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, answer.message());
            return 0;
        }
        if (success != null) {
            com.arcadia.dungeon.net.CommandReplies.ok(source, () -> message(success), false);
        }
        return 1;
    }

    private static Component message(String key, Object... arguments) {
        return Component.translatable(ArcadiaDungeon.MOD_ID + ".command." + key, arguments);
    }

    /** Un identifiant sans espace de noms (« test ») désigne le contenu du mod, pas minecraft. */
    static net.minecraft.resources.ResourceLocation id(
            com.mojang.brigadier.context.CommandContext<CommandSourceStack> context, String name) {
        net.minecraft.resources.ResourceLocation id = ResourceLocationArgument.getId(context, name);
        String raw = context.getInput();
        boolean explicit = context.getNodes().stream()
                .filter(n -> n.getNode().getName().equals(name))
                .anyMatch(n -> n.getRange().get(raw).contains(":"));
        return explicit ? id : net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ArcadiaDungeon.MOD_ID, id.getPath());
    }
}
