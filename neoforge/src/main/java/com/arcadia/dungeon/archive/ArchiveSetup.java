package com.arcadia.dungeon.archive;

import com.arcadia.dungeon.net.CommandReplies;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.core.archive.PackRemovals;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.net.ArchiveAction;
import com.arcadia.dungeon.net.ArchiveState;
import com.arcadia.dungeon.net.Network;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Branchement de l'export en datapack et de l'historique : payloads (même version de protocole que le reste du mod),
 * commandes {@code /arcadia_dungeon export} et {@code import}, retraits portés par les datapacks
 * ({@code dungeon_removed}), cycle de vie. Une ligne dans le point d'entrée.
 */
public final class ArchiveSetup {

    private static final ArchiveService SERVICE = new ArchiveService();
    /** Retraits des datapacks : quêtes et tables de butin des coffres d'autres packs ôtées. */
    private static final DataRegistry<PackRemovals> REMOVALS =
            new DataRegistry<>("dungeon_removed", PackRemovals::parse, removals -> List.of());
    private static volatile Consumer<ArchiveState> clientSink = state -> {};

    private ArchiveSetup() {}

    public static ArchiveService service() {
        return SERVICE;
    }

    public static DataRegistry<PackRemovals> removals() {
        return REMOVALS;
    }

    /** Branché par le client ; rien côté serveur dédié. */
    public static void useClientSink(Consumer<ArchiveState> sink) {
        clientSink = sink == null ? state -> {} : sink;
    }

    public static void install(IEventBus modBus) {
        DataRegistry<?> quests = ArcadiaDungeon.quests().definitions();
        DataRegistry<?> tables = ArcadiaDungeon.lootAdmin().tables().registry();
        quests.useRemovals(() -> ids(PackRemovals::quests));
        tables.useRemovals(() -> ids(PackRemovals::chestLoot));
        REMOVALS.onLoad(() -> {
            quests.merge();
            tables.merge();
        });
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar(Network.VERSION);
            registrar.playToServer(ArchiveAction.TYPE, ArchiveAction.CODEC,
                    (ArchiveAction message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            SERVICE.onAction(player, message);
                        }
                    });
            registrar.playToClient(ArchiveState.TYPE, ArchiveState.CODEC,
                    (message, context) -> clientSink.accept(message));
        });
        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener((AddReloadListenerEvent event) -> event.addListener(REMOVALS));
        game.addListener((ServerStartedEvent event) -> SERVICE.start(event.getServer()));
        game.addListener((ServerStoppedEvent event) -> SERVICE.stop());
        // Vidage à l'arrêt : PlayerDataSetup (un seul arrêt propre, avant les fichiers de joueurs).
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> SERVICE.forget(event.getEntity().getUUID()));
        game.addListener((RegisterCommandsEvent event) -> register(event.getDispatcher()));
    }

    private static Set<ResourceLocation> ids(Function<PackRemovals, Set<String>> part) {
        Set<ResourceLocation> ids = new HashSet<>();
        for (PackRemovals removals : REMOVALS.all()) {
            for (String id : part.apply(removals)) {
                ResourceLocation location = ResourceLocation.tryParse(id);
                if (location != null) {
                    ids.add(location);
                }
            }
        }
        return ids;
    }

    // ---------------------------------------------------------------- commandes

    /** Mots acceptés pour chaque catégorie (avec et sans accents). */
    private static final String[][] WORDS = {{"tout"}, {"butin"}, {"ennemis"}, {"donjons"}, {"quêtes", "quetes"},
            {"créés", "crees"}, {"kits"}, {"modèles", "modeles"}};

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var name = Commands.argument("nom", StringArgumentType.word())
                .executes(context -> export(context, DatapackExport.Category.ALL, ""));
        for (DatapackExport.Category category : DatapackExport.Category.values()) {
            for (String word : WORDS[category.ordinal()]) {
                LiteralArgumentBuilder<CommandSourceStack> literal = Commands.literal(word)
                        .executes(context -> export(context, category, ""));
                literal.then(Commands.argument("namespace", StringArgumentType.word())
                        .executes(context -> export(context, category,
                                StringArgumentType.getString(context, "namespace"))));
                name.then(literal);
            }
        }
        dispatcher.register(Commands.literal(ArcadiaDungeon.MOD_ID)
                .then(Commands.literal("export").requires(com.arcadia.dungeon.server.ModPermissions.command(com.arcadia.dungeon.server.ModPermissions.ADMIN))
                        .then(name))
                .then(Commands.literal("import").requires(com.arcadia.dungeon.server.ModPermissions.command(com.arcadia.dungeon.server.ModPermissions.ADMIN))
                        .then(Commands.argument("nom", StringArgumentType.word()).executes(ArchiveSetup::importPack))));
    }

    private static int export(CommandContext<CommandSourceStack> context, DatapackExport.Category category,
                              String namespace) {
        CommandSourceStack source = context.getSource();
        String refused = SERVICE.export(source.getServer(), source.getTextName(),
                StringArgumentType.getString(context, "nom"), namespace, category, done -> answer(source, done));
        return started(source, refused, "arcadia_dungeon.archive.export_started");
    }

    private static int importPack(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String refused = SERVICE.importPack(source.getServer(), source.getTextName(),
                StringArgumentType.getString(context, "nom"), done -> answer(source, done));
        return started(source, refused, "arcadia_dungeon.archive.import_started");
    }

    private static int started(CommandSourceStack source, String refused, String key) {
        if (refused != null) {
            CommandReplies.fail(source, Component.translatable("arcadia_dungeon.archive.refused",
                    com.arcadia.dungeon.model.Problems.list(refused)));
            return 0;
        }
        CommandReplies.ok(source, () -> Component.translatable(key), true);
        return 1;
    }

    private static void answer(CommandSourceStack source, ArchiveService.Done done) {
        if (done.ok()) {
            CommandReplies.ok(source, () -> Component.translatable("arcadia_dungeon.archive.done",
                    com.arcadia.dungeon.model.Problems.list(done.message())), true);
        } else {
            CommandReplies.fail(source, Component.translatable("arcadia_dungeon.archive.failed", com.arcadia.dungeon.model.Problems.list(done.message())));
        }
    }
}
