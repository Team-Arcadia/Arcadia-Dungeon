package com.arcadia.dungeon.net;

import com.arcadia.dungeon.editor.EditorService;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.BiFunction;

/**
 * Enregistrement des payloads. Les messages entrants sont traités sur le thread serveur ; les messages
 * sortants vont au {@link ClientSink} branché par le paquet {@code client}.
 */
public final class Network {

    public static final String VERSION = "4";

    private Network() {}

    public static void register(IEventBus modBus, IEventBus gameBus, NetServer server, EditorService editor) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            PayloadRegistrar registrar = event.registrar(VERSION);
            registrar.playToServer(HubRequest.TYPE, HubRequest.CODEC,
                    serverSide(server, (net, player) -> net.onHubRequest(player)));
            registrar.playToServer(HubAction.TYPE, HubAction.CODEC, (HubAction message, IPayloadContext context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    server.onHubAction(player, message);
                }
            });
            registrar.playToServer(UseSkill.TYPE, UseSkill.CODEC, (UseSkill message, IPayloadContext context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    server.onUseSkill(player, message);
                }
            });
            registrar.playToServer(AbandonRun.TYPE, AbandonRun.CODEC,
                    serverSide(server, (net, player) -> net.onAbandon(player)));
            registrar.playToServer(EditorRequest.TYPE, EditorRequest.CODEC,
                    (EditorRequest message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            editor.onRequest(player);
                        }
                    });
            registrar.playToClient(EditorState.TYPE, EditorState.CODEC,
                    (message, context) -> ClientSink.get().editorState(message));
            registrar.playToClient(HubState.TYPE, HubState.CODEC,
                    (message, context) -> ClientSink.get().hubState(message));
            registrar.playToClient(RunHud.TYPE, RunHud.CODEC,
                    (message, context) -> ClientSink.get().runHud(message));
            registrar.playToClient(RunResultPayload.TYPE, RunResultPayload.CODEC,
                    (message, context) -> ClientSink.get().runResult(message));
            registrar.playToClient(SkillFx.TYPE, SkillFx.CODEC,
                    (message, context) -> ClientSink.get().skillFx(message));
        });
        gameBus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            server.onLogout(event.getEntity().getUUID());
            editor.onLogout(event.getEntity().getUUID());
        });
        gameBus.addListener((ServerStoppedEvent event) -> {
            server.clear();
            editor.clear();
        });
    }

    private static <T extends net.minecraft.network.protocol.common.custom.CustomPacketPayload>
    net.neoforged.neoforge.network.handling.IPayloadHandler<T> serverSide(
            NetServer server, BiFunction<NetServer, ServerPlayer, NetServer.NetAnswer> action) {
        return (message, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                action.apply(server, player);
            }
        };
    }
}
