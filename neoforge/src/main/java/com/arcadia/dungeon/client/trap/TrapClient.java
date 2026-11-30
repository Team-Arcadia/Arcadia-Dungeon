package com.arcadia.dungeon.client.trap;

import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.mesh.FxSolids;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * Côté client des pièges : suit les noyaux présents ({@value #MAX} au plus), dessine leurs effets lumineux
 * ({@link TrapGlow}, moteur {@code client.fx}) et leurs pièces multiples ({@link TrapSolids} : chaînes, boulons,
 * dalles, engrenages, rails) après les entités. Tout se lit dans l'état synchronisé du noyau : aucun paquet à
 * part, rien à nettoyer quand le serveur retire le noyau.
 */
public final class TrapClient {

    static final int MAX = 64;
    /** Distance au-delà de laquelle un piège n'est plus dessiné (blocs). */
    static final double RANGE = 48;

    static final TrapCoreEntity[] TRAPS = new TrapCoreEntity[MAX];
    /** Case d'effet de chaque piège (graine, niveau de détail) pour les émetteurs de {@code client.fx.mesh}. */
    static final FxInstance[] FX = new FxInstance[MAX];
    static int count;
    /** Créé au premier rendu : son constructeur charge {@code Sheets}, interdit avant le chargement des ressources. */
    private static FxSolids solids;

    static {
        for (int i = 0; i < MAX; i++) {
            FX[i] = new FxInstance();
        }
    }

    private TrapClient() {}

    public static void register(IEventBus modBus) {
        FxEngine.ambient(new TrapGlow());
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (event.getLevel().isClientSide() && event.getEntity() instanceof TrapCoreEntity trap) {
                add(trap);
            }
        });
        NeoForge.EVENT_BUS.addListener(TrapClient::render);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
    }

    /** Pièges suivis (auto-test). */
    public static int tracked() {
        compact();
        return count;
    }

    static void add(TrapCoreEntity trap) {
        compact();
        if (trap.tracked || count >= MAX) {
            return;
        }
        trap.tracked = true;
        TRAPS[count++] = trap;
    }

    /** Retire les noyaux disparus ou d'un autre niveau (sans allocation). */
    static void compact() {
        Minecraft minecraft = Minecraft.getInstance();
        int n = 0;
        for (int i = 0; i < count; i++) {
            TrapCoreEntity trap = TRAPS[i];
            if (trap != null && !trap.isRemoved() && trap.level() == minecraft.level) {
                TRAPS[n++] = trap;
            } else if (trap != null) {
                trap.tracked = false;
            }
        }
        for (int i = n; i < count; i++) {
            TRAPS[i] = null;
        }
        count = n;
    }

    static void clear() {
        for (int i = 0; i < count; i++) {
            if (TRAPS[i] != null) {
                TRAPS[i].tracked = false;
            }
            TRAPS[i] = null;
        }
        count = 0;
    }

    /** Case d'effet du piège {@code i}, graine changée à chaque tick (émetteurs différents d'un tick à l'autre). */
    static FxInstance fx(int i, long salt) {
        TrapCoreEntity trap = TRAPS[i];
        FxInstance fx = FX[i];
        fx.x = trap.getX();
        fx.y = trap.getY();
        fx.z = trap.getZ();
        fx.seed = trap.getId() * 0x9E3779B97F4A7C15L + salt;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double d = cam.distanceTo(trap.position());
        fx.lod = d < 20 ? 1F : d < 36 ? 0.5F : 0.25F;
        return fx;
    }

    static boolean near(TrapCoreEntity trap, Vec3 cam) {
        return trap.position().distanceToSqr(cam) < RANGE * RANGE;
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || count == 0) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        compact();
        if (count == 0) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        if (solids == null) {
            solids = new FxSolids();
        }
        FxSolids out = solids;
        out.begin(event.getPoseStack(), minecraft.level, cam.x, cam.y, cam.z);
        for (int i = 0; i < count; i++) {
            TrapCoreEntity trap = TRAPS[i];
            if (near(trap, cam)) {
                out.lightAt(trap.getX(), trap.getY(), trap.getZ());
                TrapSolids.draw(trap, FX[i], trap.stateAge(partial), out);
            }
        }
        out.end();
    }
}
