package com.arcadia.dungeon.client;

import com.arcadia.dungeon.client.fx.FxClient;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.net.ClientSink;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.net.HubRequest;
import com.arcadia.dungeon.net.HubState;
import com.arcadia.dungeon.net.RunHud;
import com.arcadia.dungeon.net.RunResultPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;

/** Ce que le client sait du serveur ; reçu sur le thread client, lu par les écrans et le HUD. */
public final class ClientState implements ClientSink {

    /** Sans nouvelle depuis ce délai (ticks client), le HUD est masqué : la partie est finie ou quittée. */
    static final int HUD_TIMEOUT = 40;

    public static final ClientState INSTANCE = new ClientState();

    private HubState hub;
    private RunHud hud;
    private long hudAt;
    private long ticks;
    private RunResultPayload pendingResult;
    private com.arcadia.dungeon.net.GearState gear;
    private com.arcadia.dungeon.net.TalentState talents;
    private com.arcadia.dungeon.net.ShopState shop;
    private com.arcadia.dungeon.net.QuestState quests;
    private com.arcadia.dungeon.net.AdminState admin;
    private volatile com.arcadia.dungeon.net.LootAdminState lootAdmin;
    private com.arcadia.dungeon.net.ContentState content;
    private volatile com.arcadia.dungeon.net.ArchiveState archive;

    private ClientState() {}

    @Override
    public void hubState(HubState state) {
        hub = state;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof HubScreen screen) {
            screen.refresh();
        } else if (state.open() != HubState.OPEN_NONE && minecraft.screen == null) {
            minecraft.setScreen(new HubScreen(switch (state.open()) {
                case HubState.OPEN_DUNGEONS -> HubScreen.DUNGEONS;
                case HubState.OPEN_CLASSES -> HubScreen.CLASSES;
                case HubState.OPEN_TALENTS -> HubScreen.TALENTS;
                case HubState.OPEN_QUESTS -> HubScreen.QUESTS;
                case HubState.OPEN_ADMIN -> HubScreen.ADMIN;
                default -> -1;
            }));
        }
    }

    @Override
    public void shopState(com.arcadia.dungeon.net.ShopState state) {
        shop = state;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof com.arcadia.dungeon.client.shop.MerchantScreen screen) {
            screen.refresh();
        } else if (state.open() && minecraft.screen == null) {
            minecraft.setScreen(new com.arcadia.dungeon.client.shop.MerchantScreen());
        }
    }

    @Override
    public void dialogueState(com.arcadia.dungeon.net.DialogueState state) {
        com.arcadia.dungeon.client.dialogue.DialogueClient.receive(state);
    }

    /** La boutique reçue, ou {@code null} avant la première réponse. */
    public com.arcadia.dungeon.net.ShopState shop() {
        return shop;
    }

    @Override
    public void gearState(com.arcadia.dungeon.net.GearState state) {
        gear = state;
        if (Minecraft.getInstance().screen instanceof HubScreen screen) {
            screen.refreshGear();
        } else if (Minecraft.getInstance().screen instanceof com.arcadia.dungeon.client.shop.MerchantScreen screen) {
            screen.refresh();
        }
    }

    @Override
    public void talentState(com.arcadia.dungeon.net.TalentState state) {
        talents = state;
        if (Minecraft.getInstance().screen instanceof HubScreen screen) {
            screen.refreshTalents();
        }
    }

    @Override
    public void questState(com.arcadia.dungeon.net.QuestState state) {
        quests = state;
        com.arcadia.dungeon.client.quest.QuestToast.offer(state);
        if (Minecraft.getInstance().screen instanceof HubScreen screen) {
            screen.refreshQuests();
        }
    }

    @Override
    public void adminState(com.arcadia.dungeon.net.AdminState state) {
        admin = state;
        if (Minecraft.getInstance().screen instanceof HubScreen screen) {
            screen.refreshAdmin();
        }
    }

    @Override
    public void lootAdminState(com.arcadia.dungeon.net.LootAdminState state) {
        lootAdmin = state;
        if (Minecraft.getInstance().screen instanceof HubScreen screen) {
            screen.refreshAdmin();
        }
    }

    @Override
    public void contentState(com.arcadia.dungeon.net.ContentState state) {
        content = state;
        if (Minecraft.getInstance().screen instanceof HubScreen screen) {
            screen.refreshAdmin();
        }
    }

    @Override
    public void adminReply(com.arcadia.dungeon.net.AdminReply reply) {
        switch (reply.kind()) {
            case com.arcadia.dungeon.net.StatePart.ADMIN -> {
                if (admin != null) {
                    adminState(com.arcadia.dungeon.net.AdminReply.apply(admin, reply));
                }
            }
            case com.arcadia.dungeon.net.StatePart.CONTENT -> {
                if (content != null) {
                    contentState(com.arcadia.dungeon.net.AdminReply.apply(content, reply));
                }
            }
            default -> {
                com.arcadia.dungeon.net.LootAdminState last = lootAdmin;
                if (last != null) {
                    lootAdminState(com.arcadia.dungeon.net.AdminReply.apply(last, reply));
                }
            }
        }
    }

    /** L'état de l'écran Butin reçu (tables, simulation), ou {@code null} avant la première réponse. */
    public com.arcadia.dungeon.net.LootAdminState lootAdmin() {
        return lootAdmin;
    }

    /** Sections Export et Historique du menu d'administration (opérateurs). */
    public void archiveState(com.arcadia.dungeon.net.ArchiveState state) {
        archive = state;
        if (Minecraft.getInstance().screen instanceof HubScreen screen) {
            screen.refreshAdmin();
        }
    }

    /** L'état des sections Export et Historique reçu, ou {@code null} avant la première réponse. */
    public com.arcadia.dungeon.net.ArchiveState archive() {
        return archive;
    }

    /** L'état des sections Ennemis et Donjons reçu, ou {@code null} avant la première réponse. */
    public com.arcadia.dungeon.net.ContentState content() {
        return content;
    }

    /** L'état du menu d'administration reçu, ou {@code null} avant la première réponse. */
    public com.arcadia.dungeon.net.AdminState admin() {
        return admin;
    }

    /** Le journal de quêtes reçu, ou {@code null} avant la première réponse. */
    public com.arcadia.dungeon.net.QuestState quests() {
        return quests;
    }

    /** Les talents reçus, ou {@code null} avant la première réponse. */
    public com.arcadia.dungeon.net.TalentState talents() {
        return talents;
    }

    /** L'équipement de donjon reçu, ou {@code null} avant la première réponse. */
    public com.arcadia.dungeon.net.GearState gear() {
        return gear;
    }

    @Override
    public void runHud(RunHud value) {
        if (hud() == null) {
            // Premier HUD : entrée en donjon.
            FxClient.preload();
            if (hub == null) {
                // Le portrait du HUD a besoin de la classe active ; une seule demande, limitée côté serveur.
                PacketDistributor.sendToServer(new HubRequest());
            }
        }
        hud = value;
        hudAt = ticks;
    }

    @Override
    public void editorState(com.arcadia.dungeon.net.EditorState state) {
        com.arcadia.dungeon.client.editor.EditorClientState.receive(state);
    }

    @Override
    public void mistScene(com.arcadia.dungeon.net.MistScene scene) {
        com.arcadia.dungeon.client.mist.MistClient.receive(scene);
    }

    @Override
    public void modelChunk(com.arcadia.dungeon.net.ModelChunk chunk) {
        com.arcadia.dungeon.client.model.ModelClient.receive(chunk);
    }

    @Override
    public void modelManifest(com.arcadia.dungeon.net.ModelManifest manifest) {
        com.arcadia.dungeon.client.model.ModelClient.receive(manifest);
    }

    @Override
    public void animSync(com.arcadia.dungeon.net.AnimSync chunk) {
        com.arcadia.dungeon.client.model.ModelClient.receive(chunk);
    }

    @Override
    public void fxSync(com.arcadia.dungeon.net.FxSync chunk) {
        com.arcadia.dungeon.client.model.ModelClient.receive(chunk);
    }

    @Override
    public void fxResult(com.arcadia.dungeon.net.FxResult result) {
        com.arcadia.dungeon.client.fx.FxPublish.result(result);
    }

    @Override
    public void guardNotice(com.arcadia.dungeon.net.GuardNotice notice) {
        ServerReplies.guard(notice);
    }

    @Override
    public void commandResult(com.arcadia.dungeon.net.CommandResult result) {
        ServerReplies.command(result);
    }

    @Override
    public void modelHistory(com.arcadia.dungeon.net.ModelHistoryList list) {
        com.arcadia.dungeon.client.atelier.AtelierClient.history(list);
    }

    @Override
    public void atelierOpen(String id) {
        com.arcadia.dungeon.client.atelier.AtelierClient.open(id);
    }

    @Override
    public void modelResult(com.arcadia.dungeon.net.ModelResult result) {
        com.arcadia.dungeon.client.model.ModelClient.result(result);
    }

    @Override
    public void chestLoot(com.arcadia.dungeon.net.ChestLootState state) {
        com.arcadia.dungeon.client.chest.ChestLootClient.receive(state);
    }

    @Override
    public void skillFx(SkillFx fx) {
        com.arcadia.dungeon.client.anim.PlayerPoses.onFx(fx);
        if (com.arcadia.dungeon.client.chest.ChestClient.receive(fx)) {
            FxEngine.receive(fx);
        }
    }

    @Override
    public void runResult(RunResultPayload result) {
        hud = null;
        pendingResult = result;
        // Boss mort pendant son introduction : sa réplique ne reste pas sous l'écran de résultat.
        com.arcadia.dungeon.client.dialogue.DialogueOverlay.stop();
        MusicDirector.onResult(result.outcome());
        showPendingResult();
    }

    void tick() {
        ticks++;
        if (pendingResult != null) {
            showPendingResult();
        }
    }

    private void showPendingResult() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen == null || minecraft.screen instanceof HubScreen) {
            minecraft.setScreen(new ResultScreen(pendingResult));
            pendingResult = null;
        }
    }

    public HubState hub() {
        return hub;
    }

    /** Le HUD reçu, s'il est encore frais. */
    public RunHud hud() {
        return hud != null && ticks - hudAt <= HUD_TIMEOUT ? hud : null;
    }

    void clear() {
        hub = null;
        hud = null;
        pendingResult = null;
        gear = null;
        talents = null;
        shop = null;
        quests = null;
        lootAdmin = null;
    }
}
