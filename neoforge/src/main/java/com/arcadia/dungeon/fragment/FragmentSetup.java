package com.arcadia.dungeon.fragment;

import com.arcadia.dungeon.block.FragmentBlocks;
import com.arcadia.dungeon.block.FragmentSteleBlock;
import com.arcadia.dungeon.net.FragmentState;
import com.arcadia.dungeon.net.Network;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.function.Consumer;

/**
 * Branchement des fragments de récit : bloc de la stèle, données, message du codex, clic de lecture (permis en mode
 * aventure, comme le coffre de donjon), envoi du codex à la connexion et au rechargement des datapacks.
 */
public final class FragmentSetup {

    public static final FragmentService SERVICE = new FragmentService();
    private static Consumer<FragmentState> clientSink = state -> {};

    private FragmentSetup() {}

    /** Branché par le client ; rien côté serveur dédié. */
    public static void useClientSink(Consumer<FragmentState> sink) {
        clientSink = sink == null ? state -> {} : sink;
    }

    public static void install(IEventBus modBus) {
        FragmentBlocks.register(modBus);
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar(Network.VERSION)
                .playToClient(FragmentState.TYPE, FragmentState.CODEC, (message, context) -> clientSink.accept(message)));
        SERVICE.use((player, state) -> {
            // Joueurs factices et connexions sans le canal du mod (essais, clients sans le mod) : rien n'est envoyé.
            if (player.connection != null && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer)
                    && player.connection.hasChannel(FragmentState.TYPE)) {
                PacketDistributor.sendToPlayer(player, state);
            }
        });
        SERVICE.definitions().onLoad(() -> {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) {
                server.execute(() -> server.getPlayerList().getPlayers().forEach(SERVICE::sync));
            }
        });
        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener((AddReloadListenerEvent event) -> event.addListener(SERVICE.definitions()));
        // Lecture : prise même si un autre écouteur a refusé le clic (mode aventure), seulement sur une stèle du mod.
        game.addListener(EventPriority.LOWEST, true, PlayerInteractEvent.RightClickBlock.class, event -> {
            if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)
                    || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof FragmentSteleBlock)) {
                return;
            }
            if (SERVICE.onUse(player, event.getPos(), event.getHand())) {
                event.setUseItem(TriState.FALSE);
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        });
        game.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                SERVICE.sync(player);
            }
        });
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> SERVICE.forget(event.getEntity().getUUID()));
        game.addListener((ServerStoppedEvent event) -> SERVICE.clear());
    }
}
