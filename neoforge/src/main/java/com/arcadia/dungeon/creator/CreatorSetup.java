package com.arcadia.dungeon.creator;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.gear.DungeonLoot;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.net.Network;
import com.arcadia.dungeon.run.RunManager;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Consumer;

/**
 * Branchement du Créateur : payloads (même version de protocole que le reste du mod), commandes
 * {@code /arcadia_dungeon creator} et {@code creator back}, cycle de vie du serveur. Tout est ici pour ne toucher qu'une
 * ligne du point d'entrée.
 */
public final class CreatorSetup {

    private static CreatorService service;
    /** Branché par le client ; rien côté serveur dédié. */
    private static volatile Consumer<CreatorPlan> clientSink = plan -> {};

    private CreatorSetup() {}

    public static CreatorService service() {
        return service;
    }

    public static void useClientSink(Consumer<CreatorPlan> sink) {
        clientSink = sink == null ? plan -> {} : sink;
    }

    public static void install(IEventBus modBus, RunManager runs, KitRegistry kits,
                               DataRegistry<DungeonDefinition> dungeons, DataRegistry<DungeonLoot> loot) {
        service = new CreatorService(runs, kits, dungeons, loot);
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar(Network.VERSION);
            registrar.playToServer(CreatorAction.TYPE, CreatorAction.CODEC,
                    (CreatorAction message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            service.onAction(player, message);
                        }
                    });
            registrar.playToClient(CreatorPlan.TYPE, CreatorPlan.CODEC,
                    (message, context) -> clientSink.accept(message));
        });
        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener((ServerStartedEvent event) -> service.start(event.getServer()));
        game.addListener((ServerStoppedEvent event) -> service.stop());
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> service.onLogout(event.getEntity().getUUID()));
        game.addListener((RegisterCommandsEvent event) -> register(event.getDispatcher()));
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(ArcadiaDungeon.MOD_ID)
                .then(Commands.literal("creator")
                        .requires(source -> source.hasPermission(CreatorService.PERMISSION))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            return service.open(player) == CreatorPlan.REFUSED ? 0 : 1;
                        })
                        .then(Commands.literal("back").executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            String refused = service.back(player);
                            if (refused != null) {
                                context.getSource().sendFailure(Component.translatable(refused));
                                return 0;
                            }
                            context.getSource().sendSuccess(
                                    () -> Component.translatable("arcadia_dungeon.creator.back_done"), false);
                            return 1;
                        }))));
    }
}
