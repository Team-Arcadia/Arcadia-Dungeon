package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.fx.mesh.FxSolids;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;

import static com.arcadia.dungeon.client.mist.ScepterItemRenderer.BRASS;
import static com.arcadia.dungeon.client.mist.ScepterItemRenderer.COPPER_DARK;
import static com.arcadia.dungeon.client.mist.ScepterItemRenderer.COPPER_LIGHT;
import static com.arcadia.dungeon.client.mist.ScepterItemRenderer.material;

/**
 * Tête « clé de la porte » (version B) : arc de laiton en forme de la porte du fond de la salle (seuil, piédroits,
 * plein cintre, clé de voûte), voile de lumière bleu-noir tendu dedans, fines sphères lumineuses sur le pourtour.
 * Repos : le voile ondule ; charge : l'arc grandit, le voile s'illumine (teinte de la boule) ; relâche : le sceptre
 * tourne d'un quart de tour sur son manche, comme une clé ({@link #turn}). Cotes en pixels du modèle (mêmes que
 * {@code generate_scepter_variants.key_head}).
 */
final class ScepterHeadKey {

    static final float HALF = 2.15f;
    static final float SPRING = 21.0f;
    private static final float BASE = 15.2f;
    private static final float VEIL_HALF = HALF - 0.35f;
    private static final int COLS = 6;
    private static final int ROWS = 10;
    /** Demi-épaisseur du voile (deux feuillets), pixels du modèle. */
    private static final float DEPTH = 0.14f;
    /** Tick de la relâche où la clé finit de tourner (déclic, la porte s'ouvre). */
    static final float TURNED = 8;

    private ScepterHeadKey() {}

    /** Quart de tour de la clé à la relâche (radians), 0 sinon. */
    static float turn() {
        if (ScepterItemRenderer.phase != MistGesture.RELEASE) {
            return 0;
        }
        float t = Mth.clamp((ScepterItemRenderer.age - 2) / (TURNED - 2), 0, 1);
        return -Mth.HALF_PI * t * t * (3 - 2 * t);
    }

    /** Agrandissement de l'arc (0 à 1). */
    static float grow() {
        float p = MistGesture.smooth(ScepterItemRenderer.charge / 0.85f);
        return switch (ScepterItemRenderer.phase) {
            case MistGesture.CHARGE -> p;
            case MistGesture.RELEASE -> 1 - MistGesture.smooth((ScepterItemRenderer.age - 26) / 12f);
            case MistGesture.CANCEL -> p * (1 - MistGesture.smooth(ScepterItemRenderer.age / (MistGesture.CANCEL_TICKS - 2f)));
            default -> 0;
        };
    }

    private static float flash() {
        float f = 0;
        if (ScepterItemRenderer.phase == MistGesture.CHARGE && ScepterItemRenderer.held > 0) {
            f = Math.max(0, 1 - ScepterItemRenderer.held / 8);
        } else if (ScepterItemRenderer.phase == MistGesture.RELEASE) {
            float a = ScepterItemRenderer.age - TURNED;
            f = a >= 0 ? Math.max(0, 1 - a / 10) : 0;
        }
        return FxConfig.reducedFlashes() ? f * 0.3f : f;
    }

    static void render(PoseStack pose, MultiBufferSource buffers, int light) {
        FxSolids s = ScepterItemRenderer.solids;
        float time = ScepterItemRenderer.time;
        float grow = grow();
        float illum = Math.max(grow, ScepterItemRenderer.phase == MistGesture.RELEASE ? 1 : 0);
        float k = 1 + 0.55f * grow;
        pose.pushPose();
        pose.translate(8, BASE, 8);
        pose.scale(k, k, k);
        pose.translate(-8, -BASE, -8);
        ScepterGlow.begin(pose.last(), buffers);
        frame(s, light);
        veil(time, illum);
        beads(time, illum);
        pose.popPose();
        ScepterGlow.begin(pose.last(), buffers);
    }

    /** Seuil, piédroits, chapiteaux, voussoirs, clé de voûte. */
    private static void frame(FxSolids s, int light) {
        material(BRASS);
        s.box(8, 15.35f, 8, 5.4f, 0.7f, 1.6f, FxSolids.BRASS, 0xFFFFFFFF, light);
        material(COPPER_DARK);
        s.box(8, 14.8f, 8, 3.6f, 0.4f, 1.2f, FxSolids.BRASS, 0xFFFFFFFF, light);
        material(BRASS);
        float jamb = SPRING - 15.7f;
        s.box(8 - HALF, 15.7f + jamb / 2, 8, 0.7f, jamb, 1.1f, FxSolids.BRASS, 0xFFFFFFFF, light);
        s.box(8 + HALF, 15.7f + jamb / 2, 8, 0.7f, jamb, 1.1f, FxSolids.BRASS, 0xFFFFFFFF, light);
        material(COPPER_LIGHT);
        s.box(8 - HALF, SPRING - 0.2f, 8, 1.0f, 0.4f, 1.3f, FxSolids.BRASS, 0xFFFFFFFF, light);
        s.box(8 + HALF, SPRING - 0.2f, 8, 1.0f, 0.4f, 1.3f, FxSolids.BRASS, 0xFFFFFFFF, light);
        material(BRASS);
        for (int i = 1; i < 8; i++) {
            float a = (180 - i * 22.5f) * Mth.DEG_TO_RAD;
            s.pushLocal(8 + HALF * Mth.cos(a), SPRING + HALF * Mth.sin(a), 8);
            s.roll(90 - i * 22.5f);
            if (i == 4) {
                material(COPPER_LIGHT);
                s.box(0, 0.15f, 0, 1.0f, 1.1f, 1.35f, FxSolids.BRASS, 0xFFFFFFFF, light);
                material(BRASS);
            } else {
                s.box(0, 0, 0, 0.92f, 0.7f, 1.1f, FxSolids.BRASS, 0xFFFFFFFF, light);
            }
            s.pop();
        }
    }

    /** Demi-largeur du voile à la hauteur {@code y} (rectangle puis plein cintre). */
    private static float half(float y) {
        if (y <= SPRING) {
            return VEIL_HALF;
        }
        float d = y - SPRING;
        return Mth.sqrt(Math.max(0, VEIL_HALF * VEIL_HALF - d * d));
    }

    private static float wave(float x, float y, float time, float amp) {
        return amp * (Mth.sin(time * 0.13f + y * 1.1f + x * 0.6f) + 0.5f * Mth.sin(time * 0.21f - x * 1.4f + y * 0.4f));
    }

    /** Voile bleu-noir qui ondule, rides de lumière qui le parcourent, plus clair et teinté à la charge. */
    private static void veil(float time, float illum) {
        float y0 = 15.7f;
        float y1 = SPRING + VEIL_HALF;
        float amp = 0.12f + 0.12f * illum;
        int dark = ScepterGlow.mix(0x05081A, ScepterItemRenderer.flame, 0.06f + 0.22f * illum);
        int bright = ScepterGlow.mix(ScepterItemRenderer.rim, 0xFFFFFF, 0.35f);
        for (int r = 0; r < ROWS; r++) {
            float ya = y0 + (y1 - y0) * r / ROWS;
            float yb = y0 + (y1 - y0) * (r + 1) / ROWS;
            float ha = half(ya);
            float hb = half(yb);
            for (int c = 0; c < COLS; c++) {
                float ua = -1 + 2f * c / COLS;
                float ub = -1 + 2f * (c + 1) / COLS;
                float xa0 = 8 + ha * ua;
                float xa1 = 8 + ha * ub;
                float xb0 = 8 + hb * ua;
                float xb1 = 8 + hb * ub;
                float za0 = 8 + wave(xa0, ya, time, amp);
                float za1 = 8 + wave(xa1, ya, time, amp);
                float zb0 = 8 + wave(xb0, yb, time, amp);
                float zb1 = 8 + wave(xb1, yb, time, amp);
                // Deux feuillets décalés (épaisseur du voile) au lieu d'un plan unique.
                for (int side = -1; side <= 1; side += 2) {
                    float o = DEPTH * side;
                    ScepterGlow.flat(xa0, ya, za0 + o, xa1, ya, za1 + o, xb1, yb, zb1 + o, xb0, yb, zb0 + o,
                            ScepterGlow.alpha(dark, 0.62f));
                }
                float cx = (xa0 + xb1) / 2;
                float cy = (ya + yb) / 2;
                float ripple = Mth.sin(time * 0.15f - cy * 1.25f + Mth.sin(cx * 1.6f + time * 0.05f) * 1.4f);
                ripple = ripple > 0 ? ripple * ripple * ripple : 0;
                float a = (0.18f + 0.55f * illum) * ripple + 0.12f * illum;
                if (a > 0.02f) {
                    for (int side = -1; side <= 1; side += 2) {
                        float o = (DEPTH + 0.06f) * side;
                        ScepterGlow.flat(xa0, ya, za0 + o, xa1, ya, za1 + o, xb1, yb, zb1 + o, xb0, yb, zb0 + o,
                                ScepterGlow.alpha(bright, a));
                    }
                }
            }
        }
        edge(y0, time, illum, bright);
        float flash = flash();
        float cy = (y0 + y1) / 2;
        ScepterGlow.front(8, cy, 8, -0.8f, 9 + 5 * illum, 9 + 5 * illum, 0, FxAtlas.HALO,
                ScepterGlow.alpha(ScepterItemRenderer.flame, 0.12f + 0.3f * illum));
        if (flash > 0) {
            ScepterGlow.front(8, cy, 8, 1.2f, 16 * flash, 16 * flash, time * 0.02f, FxAtlas.FLARE,
                    ScepterGlow.alpha(ScepterGlow.mix(ScepterItemRenderer.flame, 0xFFFFFF, 0.6f), flash));
        }
    }

    /**
     * Épaisseur du voile vue de profil : liseré lumineux tourné vers la caméra sur tout le contour (piédroits puis
     * cintre) et colonne de brume douce, d'autant plus présente que le voile est vu par la tranche.
     */
    private static void edge(float y0, float time, float illum, int bright) {
        float side = 1 - ScepterGlow.facing(8, SPRING, 8, 0, 0, 1);
        int line = ScepterGlow.alpha(bright, 0.35f + 0.3f * illum + 0.45f * side);
        float w = 0.45f + 0.7f * side;
        ScepterGlow.strip(8 - VEIL_HALF, y0, 8, 8 - VEIL_HALF, SPRING, 8, w, line);
        ScepterGlow.strip(8 + VEIL_HALF, y0, 8, 8 + VEIL_HALF, SPRING, 8, w, line);
        ScepterGlow.strip(8 - VEIL_HALF, y0, 8, 8 + VEIL_HALF, y0, 8, w, line);
        float pa = Mth.PI;
        for (int i = 1; i <= 8; i++) {
            float pb = Mth.PI - i * Mth.PI / 8;
            ScepterGlow.strip(8 + VEIL_HALF * Mth.cos(pa), SPRING + VEIL_HALF * Mth.sin(pa), 8,
                    8 + VEIL_HALF * Mth.cos(pb), SPRING + VEIL_HALF * Mth.sin(pb), 8, w, line);
            pa = pb;
        }
        if (side > 0.05f) {
            int mist = ScepterGlow.mix(ScepterItemRenderer.flame, ScepterItemRenderer.rim, 0.5f);
            for (int k = 0; k < 5; k++) {
                float y = y0 + 0.6f + k * 1.25f + 0.2f * Mth.sin(time * 0.05f + k);
                ScepterGlow.billboard(8, y, 8, 3.2f, 2.8f, time * 0.01f + k, FxAtlas.SMOKE,
                        ScepterGlow.alpha(mist, (0.35f + 0.3f * illum) * side));
            }
        }
    }

    /** Fines sphères lumineuses sur le pourtour de l'arc, qui scintillent une à une. */
    private static void beads(float time, float illum) {
        float out = HALF + 0.62f;
        int color = ScepterGlow.mix(ScepterItemRenderer.rim, 0xFFFFFF, 0.3f);
        for (int i = 0; i < 4; i++) {
            float y = 16.1f + i * 1.4f;
            bead(8 - out, y, time, illum, i, color);
            bead(8 + out, y, time, illum, i + 11, color);
        }
        for (int i = 1; i < 8; i++) {
            float a = (180 - i * 22.5f) * Mth.DEG_TO_RAD;
            bead(8 + out * Mth.cos(a), SPRING + out * Mth.sin(a), time, illum, i + 4, color);
        }
        float key = 0.8f + 0.2f * Mth.sin(time * 0.1f);
        ScepterGlow.front(8, SPRING + HALF + 0.25f, 8, 0.9f, 1.6f * key, 1.6f * key, 0, FxAtlas.HALO,
                ScepterGlow.alpha(ScepterItemRenderer.flame, 0.9f));
        ScepterGlow.front(8, SPRING + HALF + 0.25f, 8, 1.0f, 0.6f, 0.6f, 0, FxAtlas.DOT,
                ScepterGlow.alpha(0xFFFFFF, 0.95f));
    }

    private static void bead(float x, float y, float time, float illum, int i, int color) {
        float twinkle = 0.55f + 0.45f * Mth.sin(time * 0.17f + i * 1.9f);
        float size = 0.55f + 0.25f * twinkle + 0.3f * illum;
        ScepterGlow.front(x, y, 8, 0.8f, size * 2.2f, size * 2.2f, 0, FxAtlas.HALO,
                ScepterGlow.alpha(ScepterItemRenderer.flame, 0.35f * twinkle + 0.3f * illum));
        ScepterGlow.front(x, y, 8, 0.9f, size, size, 0, FxAtlas.DOT,
                ScepterGlow.alpha(color, 0.6f + 0.4f * twinkle));
    }
}
