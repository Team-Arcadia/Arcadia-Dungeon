package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Effets d'écran : tremblement « trauma² » atténué par la distance, secousse directionnelle (ressort amorti),
 * coup de FOV (élargi ou resserré), ralenti visuel, impact frames, flash et vignette (couche d'interface).
 * Tout est borné, décroît seul et ne coûte rien quand c'est au repos.
 */
public final class ScreenFx {

    /** Portée du tremblement en blocs : au-delà, rien. */
    public static final float SHAKE_RANGE = 24;
    /** Angle maximal du tremblement, en degrés, à trauma 1 et intensité 1. */
    private static final float SHAKE_DEGREES = 3.5f;
    private static final float TRAUMA_DECAY = 0.05f;
    /** Coup de FOV maximal (fraction du FOV). */
    public static final float MAX_FOV_KICK = 0.12f;
    private static final float FOV_DECAY = 0.85f;
    private static final float MAX_FLASH_ALPHA = 0.55f;
    private static final int MAX_FLASH_TICKS = 12;
    private static final int REDUCED_FLASH_TICKS = 5;

    private static float trauma;
    private static float fovKick;
    private static float fovKickPrevious;
    private static int flashColor;
    private static float flashStrength;
    private static int flashTicks;
    private static int flashAge = Integer.MAX_VALUE;
    private static float vignette;
    private static int vignetteColor;
    private static long clock;

    private ScreenFx() {}

    // ---------------------------------------------------------------- déclencheurs

    /** Ajoute du trauma (0 à 1) pour une source à {@code distance} blocs de la caméra. */
    public static void shake(float amount, float distance) {
        float falloff = FxCurves.clamp(1 - distance / SHAKE_RANGE);
        trauma = FxCurves.clamp(trauma + amount * falloff);
    }

    /** Élargit brièvement le champ de vision ({@code amount} fraction, plafonné). */
    public static void kickFov(float amount) {
        fovKick = Math.min(MAX_FOV_KICK, Math.max(fovKick, amount));
    }

    /** Resserre le champ de vision (anticipation) : {@code amount} positif, plafonné. */
    public static void pullFov(float amount) {
        fovKick = Math.max(-MAX_FOV_KICK, Math.min(fovKick, -Math.abs(amount)));
    }

    /**
     * Secousse directionnelle : la vue est poussée de {@code yaw}/{@code pitch} degrés puis revient en oscillant
     * (ressort amorti). Atténuée par la distance et l'option de tremblement.
     */
    public static void kick(float yaw, float pitch, float distance) {
        float falloff = FxCurves.clamp(1 - distance / SHAKE_RANGE);
        kickYawVelocity += yaw * falloff;
        kickPitchVelocity += pitch * falloff;
    }

    /** Ralenti visuel : particules et oscillations de caméra à {@code rate} pendant {@code ticks}, retour progressif. */
    public static void slowmo(int ticks, float rate) {
        slowTicks = Math.max(slowTicks, Math.min(ticks, 40));
        slowRate = Math.max(0.1f, Math.min(1, rate));
    }

    /** Vitesse du temps visuel (1 normal). */
    public static float timeScale() {
        if (slowTicks <= 0) {
            return 1;
        }
        // Les 6 derniers ticks rattrapent doucement la vitesse normale.
        float back = FxCurves.clamp((6 - slowTicks) / 6f);
        return slowRate + (1 - slowRate) * back;
    }

    /**
     * Impact frame (2-3 images) : inversion ou désaturation contrastée teintée. Réservée au lanceur par les
     * effets, désactivée par « flashs réduits ». Sans post-effets : bref flash d'interface à la place.
     */
    public static void impactFrame(int frames, boolean invert, int tint) {
        if (FxConfig.reducedFlashes()) {
            return;
        }
        if (FxPost.usable()) {
            FxPost.impact(frames, invert, tint & 0xFFFFFF);
        } else {
            flash(invert ? 0xFFFFFF : tint, 0.6f, 2);
        }
    }

    /** Désaturation de l'écran (post-effets seulement), qui s'estompe seule. */
    public static void desaturate(float amount) {
        if (FxPost.usable()) {
            FxPost.desaturate(amount);
        }
    }

    /** Onde de distorsion à l'écran autour d'un point du monde (post-effets seulement). */
    public static void shockwave(double x, double y, double z, float radius, int ticks, float strength) {
        Minecraft minecraft = Minecraft.getInstance();
        if (FxPost.usable() && minecraft.level != null) {
            FxPost.shock(x, y, z, radius, ticks, strength, minecraft.level.getGameTime());
        }
    }

    /** Flash plein écran de la couleur donnée, {@code strength} 0 à 1, sur {@code ticks}. */
    public static void flash(int rgb, float strength, int ticks) {
        flashColor = rgb & 0xFFFFFF;
        flashStrength = FxCurves.clamp(strength);
        flashTicks = Math.max(1, Math.min(ticks, MAX_FLASH_TICKS));
        flashAge = 0;
    }

    /** Vignette colorée (danger, soin…) qui s'estompe seule. */
    public static void vignette(int rgb, float strength) {
        vignetteColor = rgb & 0xFFFFFF;
        vignette = Math.max(vignette, FxCurves.clamp(strength));
    }

    static void clear() {
        trauma = 0;
        fovKick = 0;
        fovKickPrevious = 0;
        flashAge = Integer.MAX_VALUE;
        vignette = 0;
        freezeTicks = 0;
        frozen = false;
        kickYaw = kickPitch = kickYawPrevious = kickPitchPrevious = 0;
        kickYawVelocity = kickPitchVelocity = 0;
        slowTicks = 0;
        FxPost.clear();
    }

    // ---------------------------------------------------------------- tick et événements

    static void tick() {
        clock++;
        if (freezeTicks > 0 && --freezeTicks == 0) {
            frozen = false;
        }
        if (trauma > 0) {
            trauma = Math.max(0, trauma - TRAUMA_DECAY);
        }
        fovKickPrevious = fovKick;
        if (fovKick != 0) {
            fovKick = Math.abs(fovKick) < 0.002f ? 0 : fovKick * FOV_DECAY;
        }
        if (flashAge < Integer.MAX_VALUE) {
            flashAge++;
        }
        if (vignette > 0) {
            vignette = vignette < 0.01f ? 0 : vignette * 0.9f;
        }
        if (slowTicks > 0) {
            slowTicks--;
        }
        // Ressort amorti de la secousse directionnelle.
        kickYawPrevious = kickYaw;
        kickPitchPrevious = kickPitch;
        if (kickYaw != 0 || kickPitch != 0 || kickYawVelocity != 0 || kickPitchVelocity != 0) {
            float scale = timeScale();
            kickYawVelocity = (kickYawVelocity - kickYaw * 0.55f * scale) * 0.62f;
            kickPitchVelocity = (kickPitchVelocity - kickPitch * 0.55f * scale) * 0.62f;
            kickYaw += kickYawVelocity * scale;
            kickPitch += kickPitchVelocity * scale;
            if (Math.abs(kickYaw) + Math.abs(kickPitch) + Math.abs(kickYawVelocity) + Math.abs(kickPitchVelocity) < 0.01f) {
                kickYaw = kickPitch = kickYawVelocity = kickPitchVelocity = 0;
            }
        }
        FxPost.tick();
    }

    private static float kickYaw;
    private static float kickPitch;
    private static float kickYawPrevious;
    private static float kickPitchPrevious;
    private static float kickYawVelocity;
    private static float kickPitchVelocity;
    private static int slowTicks;
    private static float slowRate = 1;

    /** Image figée : la vue reste immobile pendant {@code ticks} ticks (plafonné à 5). */
    public static void freeze(int ticks) {
        freezeTicks = Math.max(freezeTicks, Math.min(ticks, 5));
        frozen = false;
    }

    private static int freezeTicks;
    private static boolean frozen;
    private static float frozenYaw;
    private static float frozenPitch;

    static void angles(ViewportEvent.ComputeCameraAngles event) {
        if (freezeTicks > 0) {
            if (!frozen) {
                frozen = true;
                frozenYaw = event.getYaw();
                frozenPitch = event.getPitch();
            }
            event.setYaw(frozenYaw);
            event.setPitch(frozenPitch);
            return;
        }
        float intensity = FxConfig.shakeIntensity();
        if (intensity <= 0) {
            return;
        }
        float partial = (float) event.getPartialTick();
        if (kickYaw != 0 || kickPitch != 0 || kickYawPrevious != 0 || kickPitchPrevious != 0) {
            event.setYaw(event.getYaw() + (kickYawPrevious + (kickYaw - kickYawPrevious) * partial) * intensity);
            event.setPitch(event.getPitch() + (kickPitchPrevious + (kickPitch - kickPitchPrevious) * partial) * intensity);
        }
        if (trauma <= 0) {
            return;
        }
        float amount = trauma * trauma * intensity * SHAKE_DEGREES;
        float t = (float) ((clock + partial) * 0.9 * timeScale());
        event.setYaw(event.getYaw() + amount * noise(t, 0));
        event.setPitch(event.getPitch() + amount * noise(t, 1.7f));
        event.setRoll(event.getRoll() + amount * 0.5f * noise(t, 3.1f));
    }

    static void fov(ViewportEvent.ComputeFov event) {
        if (!FxConfig.postEffects() || (fovKick == 0 && fovKickPrevious == 0)) {
            return;
        }
        float kick = fovKickPrevious + (fovKick - fovKickPrevious) * (float) event.getPartialTick();
        event.setFOV(event.getFOV() * (1 + kick));
    }

    /** Couche d'interface : vignette puis flash. */
    static void renderOverlay(GuiGraphics graphics, DeltaTracker delta) {
        boolean flashing = flashAge < flashTicks;
        if (!flashing && vignette <= 0) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui) {
            return;
        }
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        if (vignette > 0 && FxConfig.postEffects()) {
            int edge = Math.max(8, Math.min(w, h) / 5);
            int outer = argb(vignetteColor, vignette * 0.45f);
            int inner = vignetteColor & 0xFFFFFF;
            graphics.fillGradient(0, 0, w, edge, outer, inner);
            graphics.fillGradient(0, h - edge, w, h, inner, outer);
            // Côtés : dégradé horizontal par bandes (fillGradient est vertical).
            int bands = 6;
            for (int i = 0; i < bands; i++) {
                int a = argb(vignetteColor, vignette * 0.45f * (1 - (float) i / bands));
                int x0 = edge * i / bands;
                int x1 = edge * (i + 1) / bands;
                graphics.fill(x0, 0, x1, h, a);
                graphics.fill(w - x1, 0, w - x0, h, a);
            }
        }
        if (flashing) {
            boolean reduced = FxConfig.reducedFlashes();
            int ticks = reduced ? Math.min(flashTicks, REDUCED_FLASH_TICKS) : flashTicks;
            float age = flashAge + delta.getGameTimeDeltaPartialTick(false);
            float alpha = flashStrength * MAX_FLASH_ALPHA * (1 - FxCurves.easeOutCubic(age / ticks));
            if (reduced) {
                alpha *= FxConfig.REDUCED_FLASH_FACTOR;
            }
            if (alpha > 0.004f) {
                graphics.fill(0, 0, w, h, argb(flashColor, alpha));
            }
        }
    }

    // ---------------------------------------------------------------- outils

    /** Bruit doux dans [-1, 1] : somme de sinus incommensurables, sans allocation. */
    private static float noise(float t, float offset) {
        return (float) ((Math.sin(t * 1.3 + offset) + Math.sin(t * 2.9 + offset * 2.3) * 0.5) / 1.5);
    }

    private static int argb(int rgb, float alpha) {
        return (Math.round(FxCurves.clamp(alpha) * 255) << 24) | (rgb & 0xFFFFFF);
    }
}
