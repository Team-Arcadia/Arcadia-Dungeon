package com.arcadia.dungeon.client.fxlab;

import com.arcadia.dungeon.client.fx.mesh.*;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.fxlab.LabSpell;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Côté client du banc d'essai de sorts : enregistre les effets {@code arcadia_dungeon:lab_*} dans le moteur
 * {@code client.fx} et dessine leur part pleine après les entités. Suivi de {@value #MAX} effets au plus, sans
 * allocation par image. À retirer avec le paquet {@code fxlab} si le banc disparaît.
 */
public final class LabClient {

    static final int MAX = 32;
    private static final FxInstance[] FX = new FxInstance[MAX];
    private static final LabFx[] HANDLER = new LabFx[MAX];
    private static final long[] START = new long[MAX];
    private static final long[] SEED = new long[MAX];
    private static final String[] ID = new String[MAX];
    /** Créé au premier rendu : son constructeur charge {@code Sheets}, interdit avant le chargement des ressources. */
    private static FxSolids solids;
    private static int next;

    private LabClient() {}

    public static void register(IEventBus modBus) {
        LabStage.register(modBus);
        LabBindFx.register();
        LabStrikeFx.register();
        LabFieldFx.register();
        LabGrandFx.register();
        LabGrandFx2.register();
        NeoForge.EVENT_BUS.addListener(LabClient::render);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            clear();
            LabStage.clear();
        });
    }

    static void register(LabFx handler) {
        FxEngine.register(handler.spell.effectId(), handler);
    }

    /** Nombre d'effets du banc suivis et encore vivants (auto-test). */
    public static int activeCount() {
        int n = 0;
        for (int i = 0; i < MAX; i++) {
            if (valid(i)) {
                n++;
            }
        }
        return n;
    }

    static void track(FxInstance fx, LabFx handler) {
        int i = next;
        next = (next + 1) % MAX;
        FX[i] = fx;
        HANDLER[i] = handler;
        START[i] = fx.startTick;
        SEED[i] = fx.seed;
        ID[i] = fx.effectId;
    }

    /** Effet suivi de même graine et de phase donnée (bond précédent d'un arc en chaîne), ou {@code null}. */
    static FxInstance find(LabSpell spell, long seed, int phase) {
        for (int i = 0; i < MAX; i++) {
            if (valid(i) && SEED[i] == seed && FX[i].phase == phase && HANDLER[i].spell == spell) {
                return FX[i];
            }
        }
        return null;
    }

    private static boolean valid(int i) {
        FxInstance fx = FX[i];
        if (fx == null) {
            return false;
        }
        if (!ID[i].equals(fx.effectId) || fx.startTick != START[i] || fx.seed != SEED[i]) {
            FX[i] = null;
            HANDLER[i] = null;
            ID[i] = null;
            return false;
        }
        return true;
    }

    static void clear() {
        for (int i = 0; i < MAX; i++) {
            FX[i] = null;
            HANDLER[i] = null;
            ID[i] = null;
        }
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        LabStage.veil(partial);
        boolean any = false;
        for (int i = 0; i < MAX && !any; i++) {
            any = FX[i] != null;
        }
        if (!any) {
            return;
        }
        long gameTime = minecraft.level.getGameTime();
        Vec3 cam = event.getCamera().getPosition();
        if (solids == null) {
            solids = new FxSolids();
        }
        FxSolids out = solids;
        out.begin(event.getPoseStack(), minecraft.level, cam.x, cam.y, cam.z);
        for (int i = 0; i < MAX; i++) {
            if (!valid(i)) {
                continue;
            }
            float age = (gameTime - START[i]) + partial;
            if (age < 0) {
                continue;
            }
            if (age > HANDLER[i].durationTicks(FX[i])) {
                FX[i] = null;
                HANDLER[i] = null;
                ID[i] = null;
                continue;
            }
            HANDLER[i].drawSolids(FX[i], age, out);
        }
        out.end();
    }
}
