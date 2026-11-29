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

    private ClientState() {}

    @Override
    public void hubState(HubState state) {
        hub = state;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof HubScreen screen) {
            screen.refresh();
        } else if (state.open() && minecraft.screen == null) {
            minecraft.setScreen(new HubScreen());
        }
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
    public void skillFx(SkillFx fx) {
        com.arcadia.dungeon.client.anim.PlayerPoses.onFx(fx);
        FxEngine.receive(fx);
    }

    @Override
    public void runResult(RunResultPayload result) {
        hud = null;
        pendingResult = result;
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
    }
}
