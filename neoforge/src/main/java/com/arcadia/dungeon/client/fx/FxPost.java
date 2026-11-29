package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxCurves;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Post-effets optionnels ({@code shaders/post/fx.json}) : bloom des effets (le lot d'effets est redessiné dans
 * une cible à part, floutée à basse résolution puis ajoutée), distorsion d'onde de choc, impact frames
 * (inversion ou désaturation contrastée sur 2-3 images), désaturation. La chaîne n'est construite qu'à
 * l'entrée en donjon et ne tourne que si quelque chose l'exige : rien au repos. Si elle ne compile pas, elle
 * reste éteinte jusqu'au prochain rechargement des ressources ; les effets du monde restent visibles.
 */
public final class FxPost {

    private static final float BLOOM = 1.25f;

    private static PostChain chain;
    private static boolean failed;
    private static boolean warmPending;
    private static int width;
    private static int height;

    // Impact frames, comptées en images rendues.
    private static int impactFrames;
    private static int impactMode;
    private static int impactTint = FxColors.WHITE;
    // Désaturation (ticks restants, force).
    private static float desaturate;
    // Onde de choc : une seule à la fois, la plus récente.
    private static double shockX;
    private static double shockY;
    private static double shockZ;
    private static float shockRadius;
    private static float shockStrength;
    private static long shockStart = Long.MIN_VALUE;
    private static int shockTicks;

    private static final Vector4f CLIP = new Vector4f();
    private static final Matrix4f VIEW_PROJ = new Matrix4f();

    private FxPost() {}

    // ---------------------------------------------------------------- demandes

    /** Vrai si les post-effets sont voulus et ont une chance de marcher. */
    static boolean usable() {
        return FxConfig.postEffects() && !failed;
    }

    /** Impact frame : {@code frames} images (2-3), inversion ou désaturation teintée. Ignorée si flashs réduits. */
    static void impact(int frames, boolean invert, int tint) {
        impactFrames = Math.max(impactFrames, Math.min(frames, 3));
        impactMode = invert ? 0 : 1;
        impactTint = tint;
    }

    static void desaturate(float amount) {
        desaturate = Math.max(desaturate, FxCurves.clamp(amount));
    }

    /** Onde de distorsion autour d'un point du monde, rayon maximal en blocs, durée en ticks. */
    static void shock(double x, double y, double z, float radius, int ticks, float strength, long gameTime) {
        shockX = x;
        shockY = y;
        shockZ = z;
        shockRadius = radius;
        shockTicks = Math.max(1, ticks);
        shockStrength = FxCurves.clamp(strength);
        shockStart = gameTime;
    }

    static void tick() {
        if (desaturate > 0) {
            desaturate = desaturate < 0.01f ? 0 : desaturate * 0.93f;
        }
    }

    static void clear() {
        impactFrames = 0;
        desaturate = 0;
        shockStart = Long.MIN_VALUE;
    }

    /** Ressources rechargées : la chaîne est refaite au prochain besoin. */
    static void reload() {
        if (chain != null) {
            chain.close();
        }
        chain = null;
        failed = false;
        width = height = 0;
    }

    /** Entrée en donjon : construit et fait tourner la chaîne une fois au prochain rendu. */
    static void prewarm() {
        warmPending = true;
    }

    // ---------------------------------------------------------------- rendu

    private static boolean shockActive(long gameTime, float partial) {
        return shockStart != Long.MIN_VALUE && gameTime + partial - shockStart < shockTicks;
    }

    /** Quelque chose exige la chaîne cette image. */
    static boolean needed(boolean worldFx, long gameTime, float partial) {
        if (!usable()) {
            return false;
        }
        return worldFx || impactFrames > 0 || desaturate > 0 || shockActive(gameTime, partial) || warmPending;
    }

    private static boolean ensure() {
        if (failed) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget main = minecraft.getMainRenderTarget();
        if (chain == null) {
            try {
                chain = new PostChain(minecraft.getTextureManager(), minecraft.getResourceManager(), main,
                        ArcadiaDungeon.id("shaders/post/fx.json"));
            } catch (Exception error) {
                failed = true;
                chain = null;
                ArcadiaDungeon.LOGGER.warn("Post-effets des effets désactivés jusqu'au prochain rechargement", error);
                return false;
            }
            width = height = 0;
        }
        if (main.width != width || main.height != height) {
            width = main.width;
            height = main.height;
            chain.resize(width, height);
        }
        return true;
    }

    /** Prépare la cible de lumière (profondeur du monde recopiée) ; faux si indisponible. */
    static boolean beginBloomTarget() {
        if (!ensure()) {
            return false;
        }
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        RenderTarget fx = chain.getTempTarget("fx");
        if (fx == null) {
            return false;
        }
        fx.setClearColor(0, 0, 0, 0);
        fx.clear(Minecraft.ON_OSX);
        fx.copyDepthFrom(main);
        fx.bindWrite(false);
        return true;
    }

    static void endBloomTarget() {
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
    }

    /**
     * Fait tourner la chaîne. {@code bloom} vrai si la cible de lumière a été remplie cette image.
     * Matrices de la vue et de la projection du monde, pour placer l'onde de choc à l'écran.
     */
    static void process(boolean bloom, Matrix4f view, Matrix4f projection, Vector3f cameraLeft, double camX,
                        double camY, double camZ, long gameTime, float partial) {
        if (!ensure()) {
            return;
        }
        if (warmPending && !bloom) {
            RenderTarget fx = chain.getTempTarget("fx");
            if (fx != null) {
                fx.setClearColor(0, 0, 0, 0);
                fx.clear(Minecraft.ON_OSX);
            }
        }
        warmPending = false;
        boolean flashes = !FxConfig.reducedFlashes();
        chain.setUniform("BloomStrength", bloom ? BLOOM : 0);
        float impact = flashes && impactFrames > 0 ? 1 : 0;
        chain.setUniform("ImpactAmount", impact);
        chain.setUniform("ImpactMode", impactMode);
        chain.setUniform("ImpactR", (impactTint >> 16 & 0xFF) / 255f);
        chain.setUniform("ImpactG", (impactTint >> 8 & 0xFF) / 255f);
        chain.setUniform("ImpactB", (impactTint & 0xFF) / 255f);
        chain.setUniform("Desaturate", desaturate);
        chain.setUniform("Aberration", impact > 0 ? 1.5f : desaturate * 0.8f);
        chain.setUniform("Aspect", height <= 0 ? 1 : (float) width / height);
        float strength = 0;
        if (shockActive(gameTime, partial)) {
            float t = FxCurves.clamp((gameTime + partial - shockStart) / shockTicks);
            strength = shockStrength * (1 - t);
            strength = projectShock(view, projection, cameraLeft, camX, camY, camZ,
                    shockRadius * FxCurves.easeOutCubic(t) + 0.2f, strength);
        }
        chain.setUniform("ShockStrength", strength);
        if (impactFrames > 0) {
            impactFrames--;
        }
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        chain.process(partial);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    /** Place l'onde à l'écran ; renvoie la force à utiliser (0 si le centre est derrière la caméra). */
    private static float projectShock(Matrix4f view, Matrix4f projection, Vector3f left, double camX, double camY,
                                      double camZ, float radius, float strength) {
        VIEW_PROJ.set(projection).mul(view);
        float cx = (float) (shockX - camX);
        float cy = (float) (shockY - camY);
        float cz = (float) (shockZ - camZ);
        CLIP.set(cx, cy, cz, 1).mul(VIEW_PROJ);
        if (CLIP.w <= 0.05f) {
            return 0;
        }
        float u = CLIP.x / CLIP.w * 0.5f + 0.5f;
        float v = CLIP.y / CLIP.w * 0.5f + 0.5f;
        CLIP.set(cx + left.x * radius, cy + left.y * radius, cz + left.z * radius, 1).mul(VIEW_PROJ);
        if (CLIP.w <= 0.05f) {
            return 0;
        }
        float aspect = height <= 0 ? 1 : (float) width / height;
        float du = (CLIP.x / CLIP.w * 0.5f + 0.5f - u) * aspect;
        float dv = CLIP.y / CLIP.w * 0.5f + 0.5f - v;
        chain.setUniform("ShockX", u);
        chain.setUniform("ShockY", v);
        chain.setUniform("ShockRadius", Math.min(2, (float) Math.sqrt(du * du + dv * dv)));
        return strength;
    }
}
