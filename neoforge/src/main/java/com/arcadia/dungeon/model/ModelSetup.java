package com.arcadia.dungeon.model;

import com.arcadia.dungeon.core.model.BodyShape;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.net.ClientSink;
import com.arcadia.dungeon.net.ModelChunk;
import com.arcadia.dungeon.net.ModelResult;
import com.arcadia.dungeon.net.ModelUpload;
import com.arcadia.dungeon.net.Network;
import com.arcadia.dungeon.server.ModPermissions;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Branchement des modèles de l'atelier : payloads (version de protocole du mod), cycle de vie, synchronisation à la
 * connexion, envoi étalé à chaque tick, commande de secours
 * {@code /arcadia_dungeon model list|reset <id> [etat]|reload}, clips d'animation compris
 * (permission {@code arcadia_dungeon.models.edit}). Une ligne dans le point d'entrée.
 */
public final class ModelSetup {

    private static final ModelService SERVICE = new ModelService();

    private ModelSetup() {}

    public static ModelService service() {
        return SERVICE;
    }

    public static void install(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar(Network.VERSION);
            registrar.playToServer(ModelUpload.TYPE, ModelUpload.CODEC,
                    (ModelUpload message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            SERVICE.onUpload(player, message);
                        }
                    });
            registrar.playToServer(com.arcadia.dungeon.net.AnimUpload.TYPE, com.arcadia.dungeon.net.AnimUpload.CODEC,
                    (message, context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            SERVICE.anims().onUpload(player, message);
                        }
                    });
            registrar.playToClient(com.arcadia.dungeon.net.AnimSync.TYPE, com.arcadia.dungeon.net.AnimSync.CODEC,
                    (message, context) -> ClientSink.get().animSync(message));
            registrar.playToClient(com.arcadia.dungeon.net.ModelManifest.TYPE,
                    com.arcadia.dungeon.net.ModelManifest.CODEC,
                    (message, context) -> ClientSink.get().modelManifest(message));
            registrar.playToServer(com.arcadia.dungeon.net.ModelWant.TYPE, com.arcadia.dungeon.net.ModelWant.CODEC,
                    (message, context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            SERVICE.onWant(player, message);
                        }
                    });
            registrar.playToServer(com.arcadia.dungeon.net.ModelHistoryAsk.TYPE,
                    com.arcadia.dungeon.net.ModelHistoryAsk.CODEC, (message, context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            SERVICE.onHistory(player, message);
                        }
                    });
            registrar.playToClient(com.arcadia.dungeon.net.ModelHistoryList.TYPE,
                    com.arcadia.dungeon.net.ModelHistoryList.CODEC,
                    (message, context) -> ClientSink.get().modelHistory(message));
            registrar.playToClient(com.arcadia.dungeon.net.AtelierOpen.TYPE, com.arcadia.dungeon.net.AtelierOpen.CODEC,
                    (message, context) -> ClientSink.get().atelierOpen(message.id()));
            registrar.playToClient(ModelChunk.TYPE, ModelChunk.CODEC,
                    (message, context) -> ClientSink.get().modelChunk(message));
            registrar.playToClient(ModelResult.TYPE, ModelResult.CODEC,
                    (message, context) -> ClientSink.get().modelResult(message));
            registrar.playToServer(com.arcadia.dungeon.net.FxUpload.TYPE, com.arcadia.dungeon.net.FxUpload.CODEC,
                    (message, context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            SERVICE.fx().onUpload(player, message);
                        }
                    });
            // Essai d'une action en brouillon (lot FX3) : débit, permission et relecture côté serveur.
            registrar.playToServer(com.arcadia.dungeon.net.ActionTry.TYPE, com.arcadia.dungeon.net.ActionTry.CODEC,
                    (message, context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            com.arcadia.dungeon.skill.ActionTrials.onTry(player, message);
                        }
                    });
            registrar.playToClient(com.arcadia.dungeon.net.FxSync.TYPE, com.arcadia.dungeon.net.FxSync.CODEC,
                    (message, context) -> ClientSink.get().fxSync(message));
            registrar.playToClient(com.arcadia.dungeon.net.FxResult.TYPE, com.arcadia.dungeon.net.FxResult.CODEC,
                    (message, context) -> ClientSink.get().fxResult(message));
        });
        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener((ServerStartedEvent event) -> SERVICE.start(event.getServer()));
        game.addListener((ServerStoppedEvent event) -> SERVICE.stop());
        game.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent event) ->
                DUMMIES.clearAll(event.getServer()));
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                DUMMIES.clear(player.server, player.getUUID());
            }
        });
        game.addListener((ServerTickEvent.Post event) -> DUMMIES.tick(event.getServer()));
        game.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                SERVICE.onLogin(player);
            }
        });
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            SERVICE.onLogout(event.getEntity().getUUID());
            com.arcadia.dungeon.skill.ActionTrials.forget(event.getEntity().getUUID());
        });
        game.addListener((ServerTickEvent.Post event) -> SERVICE.tick(event.getServer()));
        // Actions composées (lot FX3) : exécution serveur bornée par tick.
        game.addListener((ServerTickEvent.Post event) -> com.arcadia.dungeon.skill.ActionRunner.tick(event.getServer()));
        game.addListener((ServerStoppedEvent event) -> com.arcadia.dungeon.skill.ActionRunner.clear());
        game.addListener((RegisterCommandsEvent event) -> register(event.getDispatcher()));
        game.addListener((RegisterCommandsEvent event) -> FxCommand.register(event.getDispatcher(), SERVICE));
    }

    private static final ModelDummies DUMMIES = new ModelDummies();

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("arcadia_dungeon")
                .then(Commands.literal("model").requires(ModPermissions.command(ModPermissions.MODELS_EDIT))
                        .then(Commands.literal("list").executes(ModelSetup::list))
                        .then(Commands.literal("reset").then(Commands.argument("id", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        java.util.stream.Stream.concat(ModelStore.all().stream()
                                                .map(ModelStore.Entry::id), AnimStore.all().stream()
                                                .map(AnimStore.Entry::model)).distinct(), builder))
                                .executes(ModelSetup::reset)
                                .then(Commands.argument("state", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                AnimStore.of(StringArgumentType.getString(context, "id")).stream()
                                                        .map(AnimStore.Entry::state), builder))
                                        .executes(ModelSetup::resetClip))))
                        .then(Commands.literal("reload").executes(ModelSetup::reload))
                        .then(Commands.literal("play").executes(context -> play(context, ""))
                                .then(Commands.argument("state", StringArgumentType.word())
                                        .executes(context -> play(context,
                                                StringArgumentType.getString(context, "state")))))
                        .then(Commands.literal("spawn").then(Commands.argument("id", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        CustomModels.allIds(), builder))
                                .executes(context -> spawn(context, ""))
                                .then(Commands.argument("state", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                AnimStore.of(StringArgumentType.getString(context, "id")).stream()
                                                        .map(AnimStore.Entry::state), builder))
                                        .executes(context -> spawn(context,
                                                StringArgumentType.getString(context, "state")))
                                        .then(Commands.argument("kind", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                        ModelDummies.KINDS, builder))
                                                .executes(context -> spawn(context,
                                                        StringArgumentType.getString(context, "state"),
                                                        StringArgumentType.getString(context, "kind")))
                                                .then(Commands.argument("scale", com.mojang.brigadier.arguments
                                                                .DoubleArgumentType.doubleArg(BodyShape.MIN_SCALE,
                                                                        BodyShape.MAX_SCALE))
                                                        .executes(context -> spawn(context,
                                                                StringArgumentType.getString(context, "state"),
                                                                StringArgumentType.getString(context, "kind"),
                                                                new BodyShape(scale(context), 0, 0)))
                                                        .then(Commands.argument("width", com.mojang.brigadier.arguments
                                                                        .DoubleArgumentType.doubleArg(BodyShape.MIN_BOX,
                                                                                BodyShape.MAX_WIDTH))
                                                                .then(Commands.argument("height",
                                                                                com.mojang.brigadier.arguments
                                                                                        .DoubleArgumentType.doubleArg(
                                                                                                BodyShape.MIN_BOX,
                                                                                                BodyShape.MAX_HEIGHT))
                                                                        .executes(context -> spawn(context,
                                                                                StringArgumentType.getString(context,
                                                                                        "state"),
                                                                                StringArgumentType.getString(context,
                                                                                        "kind"),
                                                                                new BodyShape(scale(context),
                                                                                        com.mojang.brigadier.arguments
                                                                                                .DoubleArgumentType
                                                                                                .getDouble(context,
                                                                                                        "width"),
                                                                                        com.mojang.brigadier.arguments
                                                                                                .DoubleArgumentType
                                                                                                .getDouble(context,
                                                                                                        "height")))))))))))
                        .then(Commands.literal("playat").executes(context -> playAt(context, ""))
                                .then(Commands.argument("state", StringArgumentType.word())
                                        .executes(context -> playAt(context,
                                                StringArgumentType.getString(context, "state")))))
                        .then(Commands.literal("detach").then(Commands.argument("id", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        CustomModels.allIds(), builder))
                                .executes(context -> detach(context, false))
                                .then(Commands.literal("confirm").executes(context -> detach(context, true)))))
                        .then(Commands.literal("despawn").executes(ModelSetup::despawn)))
                .then(Commands.literal("atelier").requires(ModPermissions.command(ModPermissions.MODELS_EDIT))
                        .executes(context -> atelier(context, ""))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        CustomModels.allIds(), builder))
                                .executes(context -> atelier(context, StringArgumentType.getString(context, "id"))))));
    }

    /** Ouvre l'Atelier chez le joueur (la permission est déjà jugée par la commande). */
    private static int atelier(CommandContext<CommandSourceStack> context, String id) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null || !id.isEmpty() && !com.arcadia.dungeon.core.model.ModelLimits.usable(id)) {
            com.arcadia.dungeon.net.CommandReplies.fail(context.getSource(), Component.translatable("arcadia_dungeon.atelier.unknown", id));
            return 0;
        }
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new com.arcadia.dungeon.net.AtelierOpen(id));
        return 1;
    }

    /** Lignes de {@code model list} envoyées par commande (chat et résultat structuré) ; le reste est compté. */
    static final int LIST_LINES = 48;

    private static int list(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        if (ModelStore.size() == 0 && AnimStore.size() == 0) {
            com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.model.list.empty"), false);
            return 0;
        }
        // Borné : au plus LIST_LINES lignes (et autant de résultats structurés) par commande, le reste est compté.
        int lines = 0;
        for (ModelStore.Entry entry : ModelStore.all()) {
            if (++lines > LIST_LINES) {
                continue;
            }
            com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.model.list.entry", entry.id(),
                    entry.bones(), entry.cubes(), entry.by().isEmpty() ? "?" : entry.by()), false);
        }
        for (AnimStore.Entry clip : AnimStore.all()) {
            if (++lines > LIST_LINES) {
                continue;
            }
            com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.model.list.clip",
                    clip.model(), clip.state(), clip.json().length,
                    clip.by().isEmpty() ? "?" : clip.by()), false);
        }
        if (lines > LIST_LINES) {
            int more = lines - LIST_LINES;
            com.arcadia.dungeon.net.CommandReplies.ok(source,
                    () -> Component.translatable("arcadia_dungeon.model.list.more", more), false);
        }
        return ModelStore.size() + AnimStore.size();
    }

    /** Retire un seul clip publié : l'état revient au clip par défaut ou au code. */
    private static int resetClip(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String id = StringArgumentType.getString(context, "id");
        String state = StringArgumentType.getString(context, "state");
        if (!ModelLimits.usable(id)) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, Component.translatable("arcadia_dungeon.model.unknown", id));
            return 0;
        }
        if (!com.arcadia.dungeon.core.anim.AnimJson.validState(state)
                || !SERVICE.anims().reset(source.getServer(), source.getTextName(), id, state)) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, Component.translatable("arcadia_dungeon.model.reset.clip.none",
                    id, state));
            return 0;
        }
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.model.reset.clip.done",
                id, state), true);
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String id = StringArgumentType.getString(context, "id");
        if (!ModelLimits.usable(id)) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, Component.translatable("arcadia_dungeon.model.unknown", id));
            return 0;
        }
        java.util.List<String> users = ModelLimits.custom(id) ? CustomModels.users(id) : java.util.List.of();
        if (!users.isEmpty()) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, Component.translatable(
                    "arcadia_dungeon.model.in_use", id, users.size(), shortList(users)));
            return 0;
        }
        // Le modèle et ses clips publiés reviennent ensemble au défaut.
        int clips = SERVICE.anims().resetAll(source.getServer(), source.getTextName(), id);
        if (!SERVICE.reset(source.getServer(), source.getTextName(), id) && clips == 0) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, Component.translatable("arcadia_dungeon.model.reset.none", id));
            return 0;
        }
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.model.reset.done", id), true);
        return 1;
    }

    /** Pose un mannequin inoffensif habillé du modèle, devant le joueur ; {@code state} : état de clip à jouer. */
    private static int spawn(CommandContext<CommandSourceStack> context, String state) {
        return spawn(context, state, "");
    }

    /** {@code state} : état de clip à jouer, {@code -} ou vide pour aucun ; {@code kind} : type du mannequin. */
    private static int spawn(CommandContext<CommandSourceStack> context, String state, String kind) {
        return spawn(context, state, kind, null);
    }

    private static double scale(CommandContext<CommandSourceStack> context) {
        return com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(context, "scale");
    }

    /** {@code body} : échelle et boîte du mannequin habillé d'un modèle personnalisé, {@code null} : le réglage. */
    private static int spawn(CommandContext<CommandSourceStack> context, String state, String kind,
                             com.arcadia.dungeon.core.model.BodyShape body) {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayer();
        String id = StringArgumentType.getString(context, "id");
        if (player == null) {
            return 0;
        }
        String code = DUMMIES.spawn(player, id, state.equals("-") ? "" : state, kind.equals("-") ? "" : kind, body);
        if (!code.isEmpty()) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, Component.translatable(
                    "arcadia_dungeon.model.spawn." + code, id, ModelDummies.MAX_PER_PLAYER));
            return 0;
        }
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable(
                "arcadia_dungeon.model.spawn.done", id, ModelDummies.LIFE / 20 / 60), false);
        return 1;
    }

    private static String shortList(java.util.List<String> names) {
        return String.join(", ", names.subList(0, Math.min(4, names.size()))) + (names.size() > 4 ? "…" : "");
    }

    /** Fait jouer un état à l'entité ou au coffre que le joueur regarde ({@code -} ou vide : retour au repos). */
    private static int playAt(CommandContext<CommandSourceStack> context, String given) {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        String state = given.equals("-") ? "" : given;
        if (!state.isEmpty() && !com.arcadia.dungeon.core.anim.AnimJson.validState(state)) {
            com.arcadia.dungeon.net.CommandReplies.fail(source,
                    Component.translatable("arcadia_dungeon.model.play.bad", state));
            return 0;
        }
        ClipHost host = ClipHosts.looked(player, 16);
        if (host == null) {
            com.arcadia.dungeon.net.CommandReplies.fail(source,
                    Component.translatable("arcadia_dungeon.model.playat.none"));
            return 0;
        }
        String model = host.clipModel();
        if (!state.isEmpty() && !model.isEmpty() && ModelLimits.custom(model) && AnimStore.get(model, state) == null) {
            // Modèle maison sans clip publié pour cet état : rien ne jouerait, on le dit plutôt que de répondre « fait ».
            com.arcadia.dungeon.net.CommandReplies.fail(source,
                    Component.translatable("arcadia_dungeon.model.playat.no_clip", model, state));
            return 0;
        }
        host.playState(state);
        com.arcadia.dungeon.ArcadiaDungeon.LOGGER.info("models event=playat state={} by={}", state.isEmpty() ? "-"
                : state, source.getTextName());
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable(
                "arcadia_dungeon.model.playat.done", state.isEmpty() ? "-" : state), false);
        return 1;
    }

    /** Détache un modèle de tous ses porteurs (ennemis et personnages) ; sans {@code confirm}, dit seulement qui. */
    private static int detach(CommandContext<CommandSourceStack> context, boolean confirmed) {
        CommandSourceStack source = context.getSource();
        String id = StringArgumentType.getString(context, "id");
        if (!ModelLimits.usable(id)) {
            com.arcadia.dungeon.net.CommandReplies.fail(source,
                    Component.translatable("arcadia_dungeon.model.unknown", id));
            return 0;
        }
        java.util.List<String> users = CustomModels.users(id);
        if (users.isEmpty()) {
            com.arcadia.dungeon.net.CommandReplies.fail(source,
                    Component.translatable("arcadia_dungeon.model.detach.none", id));
            return 0;
        }
        if (!confirmed) {
            com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable(
                    "arcadia_dungeon.model.detach.confirm", id, users.size(), shortList(users)), false);
            return users.size();
        }
        CustomModels.Detached done = CustomModels.detach(source.getServer(), id, source.getTextName());
        if (done.count() == 0) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, Component.translatable(
                    "arcadia_dungeon.model.detach.failed", id, Problems.list(String.join(" ; ",
                    done.refused().subList(0, Math.min(4, done.refused().size()))))));
            return 0;
        }
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable(
                "arcadia_dungeon.model.detach.done", id, done.count(), done.refused().size()), true);
        return done.count();
    }

    /** Commande d'aperçu : fait jouer un état (libre ou non) à ses mannequins ; sans état, ils reviennent au repos. */
    private static int play(CommandContext<CommandSourceStack> context, String state) {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            return 0;
        }
        if (!state.isEmpty() && !com.arcadia.dungeon.core.anim.AnimJson.validState(state)) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, Component.translatable("arcadia_dungeon.model.play.bad", state));
            return 0;
        }
        String bare = DUMMIES.withoutClip(source.getServer(), player.getUUID(), state);
        if (!bare.isEmpty()) {
            // Aucun clip publié : rien ne jouerait, et « fait » serait faux (le brouillon part avec l'écran).
            com.arcadia.dungeon.net.CommandReplies.fail(source,
                    Component.translatable("arcadia_dungeon.model.play.no_clip", bare, state));
            return 0;
        }
        int played = DUMMIES.play(source.getServer(), player.getUUID(), state);
        if (played == 0) {
            com.arcadia.dungeon.net.CommandReplies.fail(source, Component.translatable("arcadia_dungeon.model.play.none"));
            return 0;
        }
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.model.play.done", state.isEmpty() ? "-"
                : state, played), false);
        return played;
    }

    private static int despawn(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayer();
        int removed = player == null ? 0 : DUMMIES.clear(source.getServer(), player.getUUID());
        com.arcadia.dungeon.net.CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.model.despawn.done", removed), false);
        return removed;
    }

    /** Mannequins des modèles (commande {@code model spawn}). */
    public static ModelDummies dummies() {
        return DUMMIES;
    }

    private static int reload(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        SERVICE.reload(source.getServer(), count -> {
            if (count < 0) {
                // Lecture du dossier en échec : la commande répond quand même.
                com.arcadia.dungeon.net.CommandReplies.fail(source,
                        Component.translatable("arcadia_dungeon.model.reload.failed"));
                return;
            }
            com.arcadia.dungeon.net.CommandReplies.ok(source,
                    () -> Component.translatable("arcadia_dungeon.model.reload.done", count), true);
        });
        return 1;
    }
}
