package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.mist.OrbTint;
import com.arcadia.dungeon.net.MistScene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.resources.ResourceLocation;

/**
 * Branche le voyage dans la brume côté client : réception des étapes, caméra pilotée, interface masquée, entrées
 * gelées, couches d'écran (y compris par-dessus l'écran de chargement), ciel et brouillard, effets, sons.
 */
public final class MistClient {

    public static final ResourceLocation LAYER = ArcadiaDungeon.id("mist_overlay");
    private static final double[] POSE = new double[6];

    private MistClient() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(MistSky::register);
        MistScepterRender.register(modBus);
        ScepterItemRenderer.register(modBus);
        NeoForge.EVENT_BUS.addListener(MistGestureSolids::render);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, MistGesturePose::renderHand);
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(LAYER, MistOverlay::render));
        FxEngine.ambient(new MistWorldFx());
        FxEngine.ambient(new MistHallFx());
        NeoForge.EVENT_BUS.addListener(MistWorldFx::renderSolids);
        NeoForge.EVENT_BUS.addListener(MistSky::fogColor);
        NeoForge.EVENT_BUS.addListener(MistSky::fog);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            MistCinematic.tick();
            MistCharge.tick();
            MistGesture.tick();
            MistSounds.tick(Math.round(MistCinematic.age(0)));
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderGuiLayerEvent.Pre event) -> {
            if (MistCinematic.active() && !event.getName().equals(LAYER)) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderHandEvent event) -> {
            // Le début de la relâche (sceptre planté) reste visible pendant que la brume monte.
            if (MistCinematic.active() && !MistGesturePose.handVisible()) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((MovementInputUpdateEvent event) -> {
            if (MistCinematic.active()) {
                var input = event.getInput();
                input.forwardImpulse = 0;
                input.leftImpulse = 0;
                input.up = input.down = input.left = input.right = false;
                input.jumping = false;
                input.shiftKeyDown = false;
            }
        });
        NeoForge.EVENT_BUS.addListener((InputEvent.InteractionKeyMappingTriggered event) -> {
            if (MistCinematic.active()) {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFov event) -> {
            if (MistCinematic.mode() == MistCinematic.Mode.FLIGHT && MistCinematic.drivesCamera()) {
                event.setFOV(64);
            }
        });
        // L'écran de chargement du changement de dimension n'est jamais montré pendant le voyage : la brume reste.
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening event) -> {
            if (event.getNewScreen() instanceof ReceivingLevelScreen && MistCinematic.active()) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> frame());
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) -> {
            if (event.getScreen() instanceof ReceivingLevelScreen && MistCinematic.active()) {
                MistOverlay.draw(event.getGuiGraphics(), event.getPartialTick(), 0, true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
    }

    /** Étape annoncée par le serveur. */
    public static void receive(MistScene scene) {
        if (scene.kind() == MistScene.TINT) {
            MistCinematic.setTint(OrbTint.byIndex(scene.tint()));
        }
        MistCinematic.receive(scene);
    }

    /** Pose de caméra (x, y, z, lacet, tangage, détachée) ou {@code null} : lue par le mixin de la caméra. */
    public static double[] cameraPose(float partial) {
        if (Minecraft.getInstance().player == null || !MistCamera.pose(partial, POSE)) {
            return null;
        }
        POSE[5] = MistCinematic.mode() == MistCinematic.Mode.FLIGHT ? 1 : 0;
        return POSE;
    }

    private static long lastFrame;
    private static long frames;
    private static long totalNanos;
    private static long worstNanos;

    /** Temps de frame pendant le vol (mesure de l'auto-test). */
    private static void frame() {
        long now = System.nanoTime();
        if (MistCinematic.mode() == MistCinematic.Mode.FLIGHT && lastFrame != 0) {
            long dt = now - lastFrame;
            frames++;
            totalNanos += dt;
            worstNanos = Math.max(worstNanos, dt);
        }
        lastFrame = now;
    }

    /** Images mesurées, FPS moyen et FPS minimal (pire frame) depuis la dernière remise à zéro. */
    public static String frameStats(boolean reset) {
        String out = frames == 0 ? "aucune image" : String.format(java.util.Locale.ROOT,
                "%d images, %.1f FPS moyen, %.1f FPS min (pire frame %.1f ms)", frames,
                frames * 1e9 / totalNanos, 1e9 / worstNanos, worstNanos / 1e6);
        if (reset) {
            frames = 0;
            totalNanos = 0;
            worstNanos = 0;
        }
        return out;
    }

    static void clear() {
        MistCinematic.stop();
        MistCharge.clear();
        MistGesture.clear();
        MistSounds.clear();
    }
}
