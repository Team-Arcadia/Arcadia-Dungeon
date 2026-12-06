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

    /** 38 : point visé dans {@code SkillFx}, lanceur désigné dans {@code ActionTry}, ennemis génériques dans {@code ContentAction}/{@code ContentState}. */
    public static final String VERSION = "38";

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
            registrar.playToServer(FamiliarCommand.TYPE, FamiliarCommand.CODEC,
                    (FamiliarCommand message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            server.onFamiliarCommand(player, message);
                        }
                    });
            registrar.playToServer(GearAction.TYPE, GearAction.CODEC, (GearAction message, IPayloadContext context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    server.onGearAction(player, message);
                }
            });
            registrar.playToServer(TalentAction.TYPE, TalentAction.CODEC,
                    (TalentAction message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            server.onTalentAction(player, message);
                        }
                    });
            registrar.playToServer(ShopAction.TYPE, ShopAction.CODEC,
                    (ShopAction message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            server.onShopAction(player, message);
                        }
                    });
            registrar.playToServer(DialogueReply.TYPE, DialogueReply.CODEC,
                    (DialogueReply message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            com.arcadia.dungeon.ArcadiaDungeon.dialogues().onReply(player, message);
                        }
                    });
            registrar.playToServer(QuestAction.TYPE, QuestAction.CODEC,
                    (QuestAction message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            com.arcadia.dungeon.ArcadiaDungeon.quests().onAction(player, message);
                        }
                    });
            registrar.playToServer(AdminAction.TYPE, AdminAction.CODEC,
                    (AdminAction message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            com.arcadia.dungeon.ArcadiaDungeon.admin().onAction(player, message);
                        }
                    });
            registrar.playToServer(CheatAction.TYPE, CheatAction.CODEC,
                    (CheatAction message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            com.arcadia.dungeon.ArcadiaDungeon.admin().onCheat(player, message);
                        }
                    });
            registrar.playToServer(ContentAction.TYPE, ContentAction.CODEC,
                    (ContentAction message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            com.arcadia.dungeon.ArcadiaDungeon.content().onAction(player, message);
                        }
                    });
            registrar.playToClient(GuardNotice.TYPE, GuardNotice.CODEC,
                    (message, context) -> ClientSink.get().guardNotice(message));
            registrar.playToClient(CommandResult.TYPE, CommandResult.CODEC,
                    (message, context) -> ClientSink.get().commandResult(message));
            registrar.playToClient(StatePart.TYPE, StatePart.CODEC, (message, context) -> StatePart.receive(message));
            registrar.playToClient(AdminReply.TYPE, AdminReply.CODEC,
                    (message, context) -> ClientSink.get().adminReply(message));
            registrar.playToClient(ContentState.TYPE, ContentState.CODEC,
                    (message, context) -> ClientSink.get().contentState(message));
            registrar.playToServer(ChestLootAction.TYPE, ChestLootAction.CODEC,
                    (ChestLootAction message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            com.arcadia.dungeon.ArcadiaDungeon.chestLoot().onAction(player, message);
                        }
                    });
            registrar.playToServer(LootAdminAction.TYPE, LootAdminAction.CODEC,
                    (LootAdminAction message, IPayloadContext context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            com.arcadia.dungeon.ArcadiaDungeon.lootAdmin().onAction(player, message);
                        }
                    });
            registrar.playToClient(LootAdminState.TYPE, LootAdminState.CODEC,
                    (message, context) -> ClientSink.get().lootAdminState(message));
            registrar.playToClient(ChestLootState.TYPE, ChestLootState.CODEC,
                    (message, context) -> ClientSink.get().chestLoot(message));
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
            registrar.playToClient(GearState.TYPE, GearState.CODEC,
                    (message, context) -> ClientSink.get().gearState(message));
            registrar.playToClient(TalentState.TYPE, TalentState.CODEC,
                    (message, context) -> ClientSink.get().talentState(message));
            registrar.playToClient(ShopState.TYPE, ShopState.CODEC,
                    (message, context) -> ClientSink.get().shopState(message));
            registrar.playToClient(DialogueState.TYPE, DialogueState.CODEC,
                    (message, context) -> ClientSink.get().dialogueState(message));
            registrar.playToClient(QuestState.TYPE, QuestState.CODEC,
                    (message, context) -> ClientSink.get().questState(message));
            registrar.playToClient(AdminState.TYPE, AdminState.CODEC,
                    (message, context) -> ClientSink.get().adminState(message));
            registrar.playToClient(SkillFx.TYPE, SkillFx.CODEC,
                    (message, context) -> ClientSink.get().skillFx(message));
            registrar.playToClient(MistScene.TYPE, MistScene.CODEC,
                    (message, context) -> ClientSink.get().mistScene(message));
            registrar.playToClient(DecorState.TYPE, DecorState.CODEC,
                    (message, context) -> DecorState.handler.accept(message));
            registrar.playToClient(ActZones.TYPE, ActZones.CODEC,
                    (message, context) -> ActZones.handler.accept(message));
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
