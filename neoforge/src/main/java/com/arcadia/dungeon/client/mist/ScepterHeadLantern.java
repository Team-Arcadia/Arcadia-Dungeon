package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.fx.mesh.FxSolids;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;

import static com.arcadia.dungeon.client.mist.ScepterItemRenderer.BRASS;
import static com.arcadia.dungeon.client.mist.ScepterItemRenderer.COPPER_DARK;
import static com.arcadia.dungeon.client.mist.ScepterItemRenderer.COPPER_LIGHT;
import static com.arcadia.dungeon.client.mist.ScepterItemRenderer.material;

/**
 * Tête « lanterne du palais » (version A) : palais miniature, coupole de laiton en huit pétales sur quatre
 * colonnettes, anneau qui tourne sous la coupole, petite boule de cristal flottante à flamme vivante (jumelle de la
 * grande boule, même teinte), brume qui coule de la lanterne le long du manche. Repos : flamme qui vacille, lueur qui
 * respire ; charge : colonnettes qui s'écartent, coupole qui se soulève et s'ouvre en fleur, boule qui monte et
 * grossit, brume qui coule vers le haut ; plein : arrêt net et éclat ; relâche : la coupole se referme d'un coup sec.
 * Cotes en pixels du modèle (mêmes que {@code generate_scepter_variants.lantern_head}).
 */
final class ScepterHeadLantern {

    private static final float COLUMN_R = 1.85f;
    private static final float COLUMN_Y0 = 15.9f;
    private static final float COLUMN_Y1 = 20.5f;
    private static final float DOME_Y = 21.1f;
    private static final float ORB_Y = 18.35f;
    private static final float ORB_R = 1.25f;
    private static final int PETALS = 8;
    private static final float PETAL_LEN = 2.3f;
    private static final float PETAL_CLOSED = 62;
    private static final float PETAL_OPEN = -38;
    private static final int MIST = 7;

    private ScepterHeadLantern() {}

    /** Ouverture de la coupole (0 fermée, 1 fleur ouverte) : suit la charge, se referme d'un coup à la relâche. */
    static float open() {
        float p = ScepterItemRenderer.charge;
        return switch (ScepterItemRenderer.phase) {
            case MistGesture.CHARGE -> MistGesture.smooth((p - 0.1f) / 0.75f);
            case MistGesture.RELEASE -> 1 - cube(Mth.clamp(ScepterItemRenderer.age / MistGesture.IMPACT, 0, 1));
            case MistGesture.CANCEL -> MistGesture.smooth((p - 0.1f) / 0.75f)
                    * (1 - MistGesture.smooth(ScepterItemRenderer.age / (MistGesture.CANCEL_TICKS - 2f)));
            default -> 0;
        };
    }

    /** Éclat (0 à 1) : arrêt net au plein, choc de la fermeture à la relâche. */
    static float flash() {
        float f = 0;
        if (ScepterItemRenderer.phase == MistGesture.CHARGE && ScepterItemRenderer.held > 0) {
            f = Math.max(0, 1 - ScepterItemRenderer.held / 8);
        } else if (ScepterItemRenderer.phase == MistGesture.RELEASE) {
            float a = ScepterItemRenderer.age - MistGesture.IMPACT;
            f = a >= 0 ? Math.max(0, 1 - a / 8) : 0;
        }
        return FxConfig.reducedFlashes() ? f * 0.3f : f;
    }

    private static float cube(float x) {
        return x * x * x;
    }

    static void render(PoseStack pose, MultiBufferSource buffers, int light) {
        FxSolids s = ScepterItemRenderer.solids;
        float time = ScepterItemRenderer.time;
        float open = open();
        boolean frozen = ScepterItemRenderer.phase == MistGesture.CHARGE && ScepterItemRenderer.held > 0;
        // Socle : plaque, gradin (fixes, au même dessin que le modèle de repos).
        material(BRASS);
        s.box(8, 15.3f, 8, 4.6f, 0.6f, 4.6f, FxSolids.BRASS, 0xFFFFFFFF, light);
        material(COPPER_DARK);
        s.box(8, 14.85f, 8, 3.2f, 0.3f, 3.2f, FxSolids.BRASS, 0xFFFFFFFF, light);
        s.box(8, 15.75f, 8, 2.8f, 0.3f, 2.8f, FxSolids.BRASS, 0xFFFFFFFF, light);
        // Colonnettes : s'écartent et s'inclinent vers l'extérieur.
        float r = COLUMN_R + 1.1f * open;
        float lean = 16 * open;
        float h = COLUMN_Y1 - COLUMN_Y0;
        for (int k = 0; k < 4; k++) {
            float a = 45 + 90 * k;
            s.pushLocal(8, COLUMN_Y0, 8);
            s.yaw(-a);
            s.pushLocal(r, 0, 0);
            s.roll(-lean);
            material(COPPER_LIGHT);
            s.box(0, h / 2, 0, 0.5f, h, 0.5f, FxSolids.BRASS, 0xFFFFFFFF, light);
            material(BRASS);
            s.box(0, 0.15f, 0, 0.85f, 0.3f, 0.85f, FxSolids.BRASS, 0xFFFFFFFF, light);
            s.box(0, h - 0.15f, 0, 0.85f, 0.35f, 0.85f, FxSolids.BRASS, 0xFFFFFFFF, light);
            s.pop();
            s.pop();
        }
        // Entablement carré sur les colonnettes (suit leur écart).
        float top = COLUMN_Y1 + 0.3f;
        float side = (r + h * Mth.sin(lean * Mth.DEG_TO_RAD)) * 0.7071f;
        material(BRASS);
        s.box(8, top, 8 - side, side * 2 + 0.6f, 0.6f, 0.6f, FxSolids.BRASS, 0xFFFFFFFF, light);
        s.box(8, top, 8 + side, side * 2 + 0.6f, 0.6f, 0.6f, FxSolids.BRASS, 0xFFFFFFFF, light);
        s.box(8 - side, top, 8, 0.6f, 0.6f, side * 2 - 0.6f, FxSolids.BRASS, 0xFFFFFFFF, light);
        s.box(8 + side, top, 8, 0.6f, 0.6f, side * 2 - 0.6f, FxSolids.BRASS, 0xFFFFFFFF, light);
        // Anneau qui tourne sous la coupole (figé au plein).
        float spin = frozen ? 0 : time * (4 + 14 * ScepterItemRenderer.charge);
        s.pushLocal(8, COLUMN_Y1 - 0.35f, 8);
        s.pitch(90);
        material(COPPER_LIGHT);
        s.rim(1.35f + 0.5f * open, 0.3f, 12, spin, FxSolids.BRASS, 0xFFFFFFFF, LightTexture.FULL_BRIGHT);
        s.pop();
        dome(s, open, light);
        orb(open, time, frozen);
        mist(open, time);
    }

    /** Coupole : anneau de base et huit pétales articulés, soulevés puis ouverts en fleur. */
    private static void dome(FxSolids s, float open, int light) {
        float lift = 2.4f * MistGesture.smooth(open / 0.6f);
        float y = DOME_Y + lift;
        float petal = Mth.lerp(MistGesture.smooth((open - 0.25f) / 0.75f), PETAL_CLOSED, PETAL_OPEN);
        float ring = 2.0f + 0.4f * open;
        material(BRASS);
        for (int k = 0; k < PETALS; k++) {
            s.pushLocal(8, y, 8);
            s.yaw(-k * 360f / PETALS);
            s.box(ring, 0.15f, 0, 0.5f, 0.5f, 1.75f + 0.3f * open, FxSolids.BRASS, 0xFFFFFFFF, light);
            s.pushLocal(ring, 0.3f, 0);
            s.roll(petal);
            material(k % 2 == 0 ? BRASS : COPPER_LIGHT);
            s.box(0, PETAL_LEN / 2, 0, 0.22f, PETAL_LEN, 1.45f, FxSolids.BRASS, 0xFFFFFFFF, light);
            s.box(0.12f, PETAL_LEN * 0.55f, 0, 0.12f, PETAL_LEN * 0.6f, 0.35f, FxSolids.BRASS, 0xFFFFFFFF, light);
            material(BRASS);
            s.pop();
            s.pop();
        }
        // Fleuron : posé au sommet de la coupole fermée, il s'élève au-dessus de la fleur ouverte.
        // Fleuron : au sommet de la coupole fermée ; il rentre dans l'anneau quand la fleur s'ouvre.
        float keep = 1 - MistGesture.smooth(open / 0.3f);
        if (keep > 0.02f) {
            float tip = y + 0.3f + PETAL_LEN * Mth.cos(PETAL_CLOSED * Mth.DEG_TO_RAD) * keep + 0.2f;
            material(COPPER_LIGHT);
            s.box(8, tip, 8, 0.7f * keep, 0.7f * keep, 0.7f * keep, FxSolids.BRASS, 0xFFFFFFFF, light);
            s.box(8, tip + 0.6f * keep, 8, 0.3f * keep, 0.6f * keep, 0.3f * keep, FxSolids.BRASS, 0xFFFFFFFF,
                    light);
        }
    }

    /**
     * Boule de cristal à flamme vivante, jumelle de la grande boule (même teinte) : verre en sphère maillée, flamme en
     * plans croisés, halo et éclats tournés vers la caméra (lisible sous tous les angles, 1re et 3e personne).
     */
    private static void orb(float open, float time, boolean frozen) {
        float p = ScepterItemRenderer.charge;
        float rise = MistGesture.smooth(open);
        float flash = flash();
        float breath = 0.82f + 0.18f * Mth.sin(time * 0.08f);
        float size = 1 + 1.4f * rise;
        float x = 8 + Mth.clamp(ScepterItemRenderer.lagX * 0.45f, -0.7f, 0.7f);
        float y = ORB_Y + 7.6f * rise + Mth.clamp(ScepterItemRenderer.lagY * 0.45f, -0.6f, 0.6f)
                + 0.12f * Mth.sin(time * 0.06f);
        float z = 8 + Mth.clamp(ScepterItemRenderer.lagZ * 0.45f, -0.7f, 0.7f);
        int flame = ScepterItemRenderer.flame;
        int rim = ScepterItemRenderer.rim;
        float glow = Mth.clamp(breath * (0.7f + 0.6f * p) + flash, 0, 1.6f);
        // Halo tourné vers la caméra ; verre en vrai volume (sphère fresnel : liseré clair au bord, intérieur teinté).
        ScepterGlow.front(x, y, z, -0.6f, 7.5f * size * (0.8f + 0.2f * glow), 7.5f * size * (0.8f + 0.2f * glow), 0,
                FxAtlas.HALO, ScepterGlow.alpha(flame, 0.45f * glow));
        float glass = 1.08f * ORB_R * size;
        ScepterGlow.sphere(x, y, z, glass, ScepterGlow.alpha(ScepterGlow.mix(rim, 0xFFFFFF, 0.25f), 0.95f),
                ScepterGlow.alpha(ScepterGlow.mix(flame, 0x0A0E1A, 0.45f), 0.3f));
        // Flamme : trois langues en plans croisés autour de l'axe (volume vu de côté, étoile vue d'en haut) qui
        // vacillent (figées au plein), cœur blanc et reflet tournés vers la caméra.
        float t = frozen ? 0 : time;
        for (int k = 0; k < 3; k++) {
            float f = 0.75f + 0.25f * Mth.sin(t * (0.55f + 0.17f * k) + k * 2.1f)
                    + 0.12f * Mth.sin(t * 1.37f + k);
            float w = (1.7f - 0.35f * k) * size;
            float hgt = (2.6f - 0.45f * k) * f * size;
            float sway = 0.1f * Mth.sin(t * 0.43f + k) * size;
            float turn = k * Mth.PI / 3 + t * 0.03f;
            float ax = Mth.cos(turn) * w / 2;
            float az = Mth.sin(turn) * w / 2;
            ScepterGlow.planar(x + sway, y - 0.3f * size + hgt * 0.35f, z, ax, 0, az, 0, hgt / 2, 0, FxAtlas.HALO,
                    ScepterGlow.alpha(ScepterGlow.mix(flame, 0xFFFFFF, 0.2f + 0.3f * k), 1));
        }
        ScepterGlow.front(x, y - 0.1f * size, z, 0.3f, 1.4f * size, 1.4f * size, 0, FxAtlas.DOT,
                ScepterGlow.alpha(0xFFFFFF, 0.9f));
        ScepterGlow.front(x - 0.45f * size, y + 0.5f * size, z, glass, 1.1f * size, 1.1f * size, 0, FxAtlas.DOT,
                ScepterGlow.alpha(0xFFFFFF, 0.6f));
        if (flash > 0) {
            ScepterGlow.front(x, y, z, 1.0f, 9 * flash * size, 9 * flash * size, time * 0.02f, FxAtlas.FLARE,
                    ScepterGlow.alpha(ScepterGlow.mix(flame, 0xFFFFFF, 0.5f), 0.8f * flash));
            ScepterGlow.front(x, y, z, 1.1f, 5 * size, 5 * size, -time * 0.03f, FxAtlas.STAR,
                    ScepterGlow.alpha(0xFFFFFF, 0.8f * flash));
        }
    }

    /**
     * Brume qui coule de la lanterne : au repos, elle déborde du socle et glisse le long du manche (vers le bas du
     * monde) ; pendant la charge, elle monte de la fleur ouverte.
     */
    private static void mist(float open, float time) {
        int pale = ScepterGlow.mix(0xE8ECF4, ScepterItemRenderer.flame, 0.25f);
        float down = 1 - open;
        for (int k = 0; k < MIST; k++) {
            float f = (time * 0.011f + k / (float) MIST) % 1f;
            float a = k * 2.4f + time * 0.004f;
            float spread = 1.6f + 2.4f * f;
            float alpha = Mth.sin(f * Mth.PI);
            if (down > 0.01f) {
                // Bord du socle, puis le long du manche dans le sens du bas du monde.
                float fall = 15f * f;
                float x = 8 + Mth.cos(a) * spread * 0.6f + ScepterItemRenderer.downX * fall
                        + ScepterItemRenderer.lagX * 0.3f * f;
                float y = 15.2f + ScepterItemRenderer.downY * fall * 0.85f - 1.2f * f;
                float z = 8 + Mth.sin(a) * spread * 0.6f + ScepterItemRenderer.downZ * fall
                        + ScepterItemRenderer.lagZ * 0.3f * f;
                float size = 2.6f + 3.4f * f;
                ScepterGlow.billboard(x, y, z, size, size, k + time * 0.01f, FxAtlas.SMOKE,
                        ScepterGlow.alpha(pale, 0.34f * alpha * down));
            }
            if (open > 0.01f) {
                float y = DOME_Y + 2 + 13 * f;
                float x = 8 + Mth.cos(a) * spread * (0.4f + f);
                float z = 8 + Mth.sin(a) * spread * (0.4f + f);
                float size = 3 + 4 * f;
                ScepterGlow.billboard(x, y, z, size, size, -k - time * 0.012f, FxAtlas.SMOKE,
                        ScepterGlow.alpha(pale, 0.38f * alpha * open));
            }
        }
    }
}
