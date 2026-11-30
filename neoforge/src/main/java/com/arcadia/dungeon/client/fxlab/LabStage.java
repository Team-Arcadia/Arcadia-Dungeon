package com.arcadia.dungeon.client.fxlab;

import com.arcadia.dungeon.client.fx.mesh.*;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.fx.ScreenFx;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

/**
 * Mise en scène des sorts d'essai : pendant la charge, l'écran s'assombrit (voile bleu nuit, vignette serrée) et
 * des bandes noires de cinéma glissent pour les grands sorts ; à la relâche, flash coloré, secousse, coup de FOV,
 * bref ralenti et onde de distorsion (moteur {@code client.fx}). Tout est pondéré par l'option
 * {@code spellCinematics} (0 = rien) et par la distance ; flashs réduits et tremblement suivent leurs options.
 * Le voile est dessiné dans la scène, sous la lumière des sorts ; les bandes dans l'interface.
 */
final class LabStage {

    /** Au-delà de cette distance (blocs), un sort ne met rien en scène. */
    static final float RANGE = 48;
    private static final int VEIL = 0x05070F;
    private static final Matrix4f IDENTITY = new Matrix4f();

    private static float dark;
    private static float darkPrevious;
    private static float darkTarget;
    private static float bars;
    private static float barsPrevious;
    private static float barsTarget;

    private LabStage() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerBelowAll(ArcadiaDungeon.id("spell_lab_stage"), LabStage::overlay));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
    }

    private static float weight(double x, double y, double z) {
        float k = FxConfig.spellCinematics();
        if (k <= 0) {
            return 0;
        }
        return k * FxEmit.clamp(1.2f - FxEmit.cameraDistance(x, y, z) / RANGE);
    }

    /** Charge en cours (appelé chaque tick) : assombrit vers {@code darkness}, bandes de cinéma si {@code wide}. */
    static void hold(double x, double y, double z, float darkness, boolean wide) {
        float w = weight(x, y, z);
        darkTarget = Math.max(darkTarget, darkness * w);
        if (wide) {
            barsTarget = Math.max(barsTarget, w);
        }
    }

    /**
     * Relâche : flash de couleur {@code rgb}, secousse, coup de FOV, ralenti bref et onde de distorsion, pondérés
     * par {@code power} (1 pour un sort moyen, 2 pour un grand).
     */
    static void release(double x, double y, double z, float power, int rgb, float radius) {
        float w = weight(x, y, z);
        if (w <= 0) {
            return;
        }
        float dist = FxEmit.cameraDistance(x, y, z);
        ScreenFx.flash(rgb & 0xFFFFFF, Math.min(1, 0.45f * power * w), 6 + Math.round(3 * power));
        ScreenFx.shake(Math.min(1, 0.35f * power * w), dist * 0.5f);
        ScreenFx.kickFov(Math.min(ScreenFx.MAX_FOV_KICK, 0.04f * power * w));
        ScreenFx.shockwave(x, y + 1, z, radius, 16, 0.5f * w);
        if (power >= 1.5f && w > 0.6f) {
            ScreenFx.slowmo(Math.round(5 * power), 0.35f);
            ScreenFx.impactFrame(2, false, rgb);
        }
        ScreenFx.vignette(rgb & 0xFFFFFF, 0.6f * w);
    }

    /** Coup sourd intermédiaire (impact secondaire) : secousse et léger FOV. */
    static void thud(double x, double y, double z, float power) {
        float w = weight(x, y, z);
        if (w > 0) {
            ScreenFx.shake(Math.min(1, 0.25f * power * w), FxEmit.cameraDistance(x, y, z) * 0.5f);
            ScreenFx.kickFov(Math.min(ScreenFx.MAX_FOV_KICK, 0.02f * power * w));
        }
    }

    static void clear() {
        dark = darkPrevious = darkTarget = 0;
        bars = barsPrevious = barsTarget = 0;
    }

    private static void tick() {
        darkPrevious = dark;
        barsPrevious = bars;
        // Montée rapide, retombée douce ; la cible retombe d'elle-même si plus rien ne la tient.
        dark += (darkTarget - dark) * (darkTarget > dark ? 0.35f : 0.12f);
        bars += (barsTarget - bars) * (barsTarget > bars ? 0.3f : 0.1f);
        darkTarget = 0;
        barsTarget = 0;
        if (dark < 0.002f && darkPrevious < 0.002f) {
            dark = 0;
        }
        if (bars < 0.002f && barsPrevious < 0.002f) {
            bars = 0;
        }
    }

    /**
     * Voile et vignette, dessinés dans la scène (après les entités, avant la part lumineuse des sorts : le voile
     * assombrit le monde mais pas les sorts), en coordonnées d'écran.
     */
    static void veil(float partial) {
        float d = darkPrevious + (dark - darkPrevious) * partial;
        if (d <= 0.004f) {
            return;
        }
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(IDENTITY, VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int flat = argb(VEIL, d * 0.6f);
        quad(b, -1, -1, 1, -1, 1, 1, -1, 1, flat, flat);
        int edge = argb(VEIL, d * 0.85f);
        int clear = VEIL & 0xFFFFFF;
        float in = 0.45f;
        // Vignette : quatre trapèzes du bord de l'écran (sombre) vers un rectangle intérieur (transparent).
        quad(b, -1, 1, 1, 1, in, in, -in, in, edge, clear);
        quad(b, -1, -1, 1, -1, in, -in, -in, -in, edge, clear);
        quad(b, -1, -1, -1, 1, -in, in, -in, -in, edge, clear);
        quad(b, 1, -1, 1, 1, in, in, in, -in, edge, clear);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
    }

    /** Quad d'écran : deux premiers coins couleur {@code outer}, deux derniers {@code inner}. */
    private static void quad(BufferBuilder b, float ax, float ay, float bx, float by, float cx, float cy, float dx,
                             float dy, int outer, int inner) {
        b.addVertex(ax, ay, 0).setColor(outer);
        b.addVertex(bx, by, 0).setColor(outer);
        b.addVertex(cx, cy, 0).setColor(inner);
        b.addVertex(dx, dy, 0).setColor(inner);
    }

    /** Couche d'interface sous toutes les autres : bandes de cinéma des grands sorts. */
    private static void overlay(GuiGraphics graphics, DeltaTracker delta) {
        if (bars <= 0 && barsPrevious <= 0) {
            return;
        }
        float b = barsPrevious + (bars - barsPrevious) * delta.getGameTimeDeltaPartialTick(false);
        if (b > 0.004f) {
            int w = graphics.guiWidth();
            int h = graphics.guiHeight();
            int bar = Math.round(h * 0.085f * FxEmit.easeOut(FxEmit.clamp(b)));
            RenderSystem.defaultBlendFunc();
            graphics.fill(0, 0, w, bar, 0xFF000000);
            graphics.fill(0, h - bar, w, h, 0xFF000000);
        }
    }

    private static int argb(int rgb, float alpha) {
        return (Math.round(FxEmit.clamp(alpha) * 255) << 24) | (rgb & 0xFFFFFF);
    }
}
