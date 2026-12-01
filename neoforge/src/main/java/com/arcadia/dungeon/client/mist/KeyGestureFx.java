package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.mesh.FxEmit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Lumières du monde du geste de la clé (version B) : marches de lumière qui se dessinent au sol devant le lanceur
 * pendant la charge ; une grande porte en volume ({@link KeyDoor}) sort du sol au bout des marches ; à la relâche
 * (clé tournée, {@link #TURN_TICK}) ses vantaux pivotent sur leurs gonds, lumière et brume passent par
 * l'entrebâillement, voile de lumière bleu-noir dans l'ouverture. Ici : traits et sphères lumineuses du cadre,
 * lumière, brume. La caméra du lanceur la traverse ({@link MistCamera}). Au retour, porte de sortie
 * symétrique derrière le joueur ({@link #exit}). Teinte de la boule. Rien d'alloué.
 */
final class KeyGestureFx {

    /** Tick de la relâche où la clé finit de tourner : déclic, la porte s'ouvre. */
    static final int TURN_TICK = (int) ScepterHeadKey.TURNED;
    /** Distance de la porte devant le lanceur, demi-largeur, hauteur des naissances de l'arc (blocs). */
    static final float DOOR_DIST = 4.2f;
    static final float DOOR_HALF = 1.6f;
    static final float DOOR_SPRING = 3.2f;
    /** Durée de l'ouverture des vantaux (ticks). */
    static final float OPENING = 14;
    static final float DOOR_STEP = 0.3f;
    /** Distance de la porte de sortie derrière le joueur, au retour. */
    static final float EXIT_DIST = 2.4f;
    private static final int STEPS = 6;
    private static final int ARC = 10;

    /** Porte courante : base (centre du seuil), avant (vers où elle mène), droite. */
    private static double bx;
    private static double by;
    private static double bz;
    private static float fx;
    private static float fz;
    private static float rx;
    private static float rz;
    /** Sens où roule la brume : -1 vers le lanceur (départ), 1 vers le joueur devant la porte de sortie. */
    private static float flow = -1;

    private KeyGestureFx() {}

    private static void basis(double x, double y, double z, float yawRad, float dist) {
        fx = -Mth.sin(yawRad);
        fz = Mth.cos(yawRad);
        rx = -fz;
        rz = fx;
        bx = x + fx * dist;
        by = y;
        bz = z + fz * dist;
    }

    static void render(FxDraw d, float time, float fade, float flashes) {
        int phase = MistGestureFx.phase;
        boolean release = phase == MistGesture.RELEASE;
        float p = MistGestureFx.p;
        float age = MistGestureFx.age;
        int crystal = MistGestureFx.crystal;
        basis(MistGestureFx.ax, MistGestureFx.ay, MistGestureFx.az, MistGestureFx.lookRad, DOOR_DIST);
        flow = -1;
        float lock = !release && MistGestureFx.held > 0 ? Math.max(0, 1 - MistGestureFx.held / 8) : 0;
        stairs(d, time, release ? 1 : p, fade, lock * flashes, crystal);
        float open = release ? Mth.clamp((age - TURN_TICK) / OPENING, 0, 1) : 0;
        float end = release ? 1 - MistGesture.smooth((age - 30) / 14f) : 1;
        float preview = release ? 1 : MistGesture.smooth((p - 0.55f) / 0.45f) * fade;
        door(d, time, preview * end, open * end, crystal, flashes);
        if (release && age >= TURN_TICK && age < TURN_TICK + 10) {
            float k = 1 - (age - TURN_TICK) / 10;
            d.flare(bx, by + 1.8, bz, 3.5f * k * flashes, time * 0.02f, FxEmit.alpha(MistGestureFx.PALE, 0.5f * k * flashes));
        }
    }

    /** Marches de lumière qui se dessinent l'une après l'autre jusqu'au seuil de la porte. */
    private static void stairs(FxDraw d, float time, float p, float fade, float flash, int crystal) {
        double ax = MistGestureFx.ax;
        double ay = MistGestureFx.ay;
        double az = MistGestureFx.az;
        float span = DOOR_DIST - 0.9f;
        for (int i = 0; i < STEPS; i++) {
            float on = Mth.clamp((p * 1.25f - i / (float) STEPS) * 4, 0, 1) * fade;
            if (on <= 0) {
                continue;
            }
            float dist = 0.7f + span * i / STEPS;
            float depth = span / STEPS * 0.82f;
            float half = 0.55f + 0.06f * i;
            double y = ay + 0.03 + DOOR_STEP * i / (STEPS - 1f) * on;
            double cx = ax + fx * dist;
            double cz = az + fz * dist;
            float pulse = 0.8f + 0.2f * Mth.sin(time * 0.15f - i * 0.9f);
            float a = (0.3f + 0.35f * on) * pulse + 0.6f * flash;
            // Giron (plein, doux) et nez de marche (trait vif), contremarche en lumière verticale.
            quad(d, cx - rx * half, y, cz - rz * half, cx + rx * half, y, cz + rz * half,
                    cx + rx * half + fx * depth, y, cz + rz * half + fz * depth,
                    cx - rx * half + fx * depth, y, cz - rz * half + fz * depth, FxEmit.alpha(crystal, 0.22f * a));
            double nx = cx + fx * 0.02;
            double nz = cz + fz * 0.02;
            d.beam(nx - rx * half, y + 0.02, nz - rz * half, nx + rx * half, y + 0.02, nz + rz * half, 0.07f,
                    FxEmit.alpha(MistGestureFx.PALE, 0.8f * a));
            d.quad(nx - rx * half, y - 0.14, nz - rz * half, nx + rx * half, y - 0.14, nz + rz * half,
                    nx + rx * half, y + 0.02, nz + rz * half, nx - rx * half, y + 0.02, nz - rz * half,
                    FxAtlas.HALO, 0.5f, 0.5f, 1, 0.5f, FxEmit.alpha(crystal, 0.5f * a), 0.3f);
            d.sprite(cx - rx * half, y + 0.05, cz - rz * half, 0.25f, 0, FxAtlas.DOT, FxEmit.alpha(MistGestureFx.PALE, a), 1);
            d.sprite(cx + rx * half, y + 0.05, cz + rz * half, 0.25f, 0, FxAtlas.DOT, FxEmit.alpha(MistGestureFx.PALE, a), 1);
        }
    }

    private static void quad(FxDraw d, double ax, double ay, double az, double bx, double by, double bz, double cx,
                             double cy, double cz, double dx, double dy, double dz, int argb) {
        d.quad(ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, FxAtlas.HALO, 0.5f, 0.5f, 0.5f, 0.5f, argb, 0.2f);
    }

    /** Point du pourtour de la porte : {@code s} de 0 (pied gauche) à 1 (pied droit) en passant par la clé. */
    private static double outlineU;
    private static double outlineV;

    private static void outline(float s) {
        float jamb = DOOR_SPRING;
        float arc = Mth.PI * DOOR_HALF;
        float total = 2 * jamb + arc;
        float t = s * total;
        if (t < jamb) {
            outlineU = -DOOR_HALF;
            outlineV = t;
        } else if (t < jamb + arc) {
            float a = Mth.PI - (t - jamb) / DOOR_HALF;
            outlineU = DOOR_HALF * Mth.cos(a);
            outlineV = jamb + DOOR_HALF * Mth.sin(a);
        } else {
            outlineU = DOOR_HALF;
            outlineV = jamb - (t - jamb - arc);
        }
    }

    /**
     * Porte de lumière : {@code shown} 0 à 1 (esquisse puis cadre plein), {@code open} 0 à 1 (vantaux qui pivotent,
     * lumière derrière, brume qui sort).
     */
    private static void door(FxDraw d, float time, float shown, float open, int crystal, float flashes) {
        if (shown <= 0.01f) {
            return;
        }
        double y0 = by + DOOR_STEP;
        float frame = 0.25f + 0.75f * Math.max(open * 1.5f, 0);
        frame = Math.min(1, frame) * shown;
        // Cadre en plein cintre : piédroits et arc en traits de lumière.
        double px = bx - rx * DOOR_HALF;
        double py = y0;
        double pz = bz - rz * DOOR_HALF;
        int segments = 2 + ARC;
        for (int i = 1; i <= segments; i++) {
            outline(i / (float) segments);
            double qx = bx + rx * outlineU;
            double qy = y0 + outlineV;
            double qz = bz + rz * outlineU;
            if (open > 0) {
                d.beam(px, py, pz, qx, qy, qz, 0.16f, FxEmit.alpha(crystal, 0.75f * frame));
            }
            d.beam(px, py, pz, qx, qy, qz, 0.06f, FxEmit.alpha(MistGestureFx.PALE, 0.9f * frame));
            px = qx;
            py = qy;
            pz = qz;
        }
        // Sphères lumineuses du pourtour, au-delà des voussoirs.
        float out = (DOOR_HALF + 0.75f) / DOOR_HALF;
        for (int i = 0; i <= 16; i++) {
            outline(i / 16f);
            float tw = 0.6f + 0.4f * Mth.sin(time * 0.2f + i * 1.7f);
            double v = outlineV > DOOR_SPRING ? DOOR_SPRING + (outlineV - DOOR_SPRING) * out : outlineV;
            double x = bx + rx * outlineU * out - fx * 0.45;
            double y = y0 + v;
            double z = bz + rz * outlineU * out - fz * 0.45;
            d.sprite(x, y, z, 0.18f + 0.1f * tw, 0, FxAtlas.DOT, FxEmit.alpha(MistGestureFx.PALE, (0.5f + 0.5f * tw) * shown), 1);
            d.halo(x, y, z, 0.6f + 0.3f * tw, FxEmit.alpha(crystal, 0.3f * shown));
        }
        if (open <= 0) {
            return;
        }
        // Voile de lumière bleu-noir dans l'ouverture (rectangle puis éventail du cintre), juste derrière les
        // vantaux : il se découvre à mesure qu'ils s'ouvrent.
        int light = 0xFF000000 | ScepterGlow.mix(MistCinematic.tint().rim, crystal, 0.35f);
        // Moins vive quand la caméra la traverse (passage de la porte).
        float glow = Math.min(1, open * 1.4f) * shown * (0.25f + 0.75f * FxEmit.nearFade(bx, y0 + 1.6, bz));
        double lx = bx + fx * 0.3;
        double lz = bz + fz * 0.3;
        int veil = 0xFF000000 | ScepterGlow.mix(0x1C2C70, light, 0.3f);
        quad(d, lx - rx * DOOR_HALF, y0, lz - rz * DOOR_HALF, lx + rx * DOOR_HALF, y0, lz + rz * DOOR_HALF,
                lx + rx * DOOR_HALF, y0 + DOOR_SPRING, lz + rz * DOOR_HALF,
                lx - rx * DOOR_HALF, y0 + DOOR_SPRING, lz - rz * DOOR_HALF, FxEmit.alpha(veil, 0.6f * glow));
        double cy = y0 + DOOR_SPRING;
        for (int i = 0; i < 8; i++) {
            float a0 = Mth.PI * i / 8;
            float a1 = Mth.PI * (i + 1) / 8;
            double ux0 = DOOR_HALF * Mth.cos(a0);
            double ux1 = DOOR_HALF * Mth.cos(a1);
            quad(d, lx, cy, lz, lx, cy, lz, lx + rx * ux1, cy + DOOR_HALF * Mth.sin(a1), lz + rz * ux1,
                    lx + rx * ux0, cy + DOOR_HALF * Mth.sin(a0), lz + rz * ux0, FxEmit.alpha(veil, 0.6f * glow));
        }
        d.halo(lx, y0 + 2.2, lz, 4.5f + 2.5f * open, FxEmit.alpha(veil, 0.35f * glow));
        d.halo(lx, y0 + 1.9, lz, 1.6f, FxEmit.alpha(light, 0.18f * glow * (0.5f + 0.5f * flashes)));
        fog(y0);
        // Couches de brume animées en parallaxe devant le fond, lueur bleu-noir qui pulse au centre.
        float pulse = 0.75f + 0.25f * Mth.sin(time * 0.07f);
        float depth = Math.min(1, open * 3) * shown;
        if (depth > 0.01f) {
            d.halo(bx + fx * 0.25, y0 + DOOR_SPRING * 0.62, bz + fz * 0.25, 2.6f * pulse,
                    FxEmit.alpha(veil, 0.55f * depth));
            for (int k = 0; k < 12; k++) {
                int h = MistWorldFx.hash(k, 61, 17);
                float u = (h & 1023) / 1023f;
                float v = ((h >> 10) & 1023) / 1023f;
                int layer = k % 3;
                float speed = 0.004f + 0.004f * layer;
                float side = ((u + time * speed) % 1f) * 2 - 1;
                double mx = rx * side * DOOR_HALF * 0.7;
                double mz = rz * side * DOOR_HALF * 0.7;
                double back = 0.3 - 0.1 * layer;
                d.sprite(bx + mx + fx * back, y0 + 0.5 + v * (DOOR_SPRING + 0.4), bz + mz + fz * back,
                        1.2f + 0.5f * layer, time * 0.004f * (layer + 1) + k, FxAtlas.SMOKE,
                        FxEmit.alpha(layer == 0 ? veil : MistGestureFx.PALE, (0.22f - 0.05f * layer) * depth
                                * Mth.sin((side + 1) * 0.5f * Mth.PI)), 0);
            }
        }
        // Entrebâillement : lame de lumière verticale qui passe entre les vantaux dès qu'ils s'écartent.
        float gap = 2 * DOOR_HALF * (1 - Mth.cos(KeyDoor.swing(open) * Mth.DEG_TO_RAD));
        float blade = (1 - MistGesture.smooth(open * 1.6f)) * Math.min(1, open * 12) * shown;
        if (blade > 0.01f) {
            double top = y0 + DOOR_SPRING + DOOR_HALF * 0.97;
            d.beam(bx - fx * 0.2, y0, bz - fz * 0.2, bx - fx * 0.2, top, bz - fz * 0.2, 0.12f + gap * 0.8f,
                    FxEmit.alpha(light, 0.9f * blade * flashes));
            d.beam(bx - fx * 0.2, y0, bz - fz * 0.2, bx - fx * 0.2, top, bz - fz * 0.2, 0.05f + gap * 0.3f,
                    FxEmit.alpha(0xFFFFFFFF, blade * flashes));
            d.halo(bx - fx * 0.4, y0 + 0.2, bz - fz * 0.4, 2.5f + gap * 2, FxEmit.alpha(light, 0.5f * blade));
        }
        // Brume qui sort de la porte et roule vers le lanceur.
        for (int n = 0; n < 18; n++) {
            int h = MistWorldFx.hash(n, 53, 11);
            float u = (h & 1023) / 1023f;
            float v = ((h >> 10) & 1023) / 1023f;
            float f = (time * (0.02f + 0.012f * v) + u) % 1f;
            float side = (u - 0.5f) * 2 * DOOR_HALF * (0.6f + 0.8f * f);
            float back = flow * DOOR_DIST * 0.9f * f;
            double x = bx + rx * side + fx * back;
            double z = bz + rz * side + fz * back;
            d.sprite(x, by + 0.25 + 0.5 * v * (1 - f), z, 1.4f + 2.2f * f, (h & 255) * 0.03f + time * 0.005f,
                    FxAtlas.SMOKE, FxEmit.alpha(MistGestureFx.PALE, 0.38f * Mth.sin(f * Mth.PI) * glow), 0);
        }
    }

    /** Au retour (redescente), porte de sortie derrière le joueur : elle se referme une fois la caméra passée. */
    static void exit(FxDraw d, float time, float partial) {
        if (!exitBasis(partial)) {
            return;
        }
        int crystal = 0xFF000000 | ScepterGlow.mix(MistCinematic.tint().flame, MistCinematic.tint().rim, 0.45f);
        door(d, time, exitShown, exitOpen, crystal, 1);
    }

    private static float exitOpen;
    private static float exitShown;

    /** Porte de sortie de la redescente en cours (base, ouverture) ; faux s'il n'y en a pas. */
    static boolean exitBasis(float partial) {
        if (MistCinematic.mode() != MistCinematic.Mode.REVEAL || !MistCinematic.door()) {
            return false;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        float t = MistCinematic.age(partial);
        double x = Mth.lerp(partial, player.xo, player.getX());
        double y = Mth.lerp(partial, player.yo, player.getY());
        double z = Mth.lerp(partial, player.zo, player.getZ());
        basis(x, y, z, MistCinematic.savedYaw() * Mth.DEG_TO_RAD, -EXIT_DIST);
        flow = 1;
        exitOpen = 1 - MistGesture.smooth((t - 24) / 14f);
        exitShown = 1 - MistGesture.smooth((t - 36) / 14f);
        return true;
    }

    /**
     * Brume plein écran quand la caméra traverse le fond de brume de la porte ({@link KeyDoor#fog}) : pleine au plan
     * du fond, effacée à deux blocs, seulement dans l'ouverture.
     */
    private static void fog(double y0) {
        double cx = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().x - bx;
        double cy = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y - y0;
        double cz = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().z - bz;
        double along = cx * fx + cz * fz - KeyDoor.BACK;
        double lateral = cx * rx + cz * rz;
        if (Math.abs(lateral) < DOOR_HALF + 0.3 && cy > -0.5 && cy < DOOR_SPRING + DOOR_HALF) {
            KeyDoor.fog = Math.max(KeyDoor.fog, 1 - Mth.clamp((float) (Math.abs(along) - 0.3) / 2.0f, 0, 1));
        }
    }

    // ---------------------------------------------------------------- porte pleine

    /**
     * Porte pleine du geste ({@link KeyDoor}) : elle sort du sol pendant la fin de la charge, ses vantaux pivotent à
     * la relâche, elle rentre dans le sol à la fin.
     */
    static void solids(com.arcadia.dungeon.client.fx.mesh.FxSolids s) {
        boolean release = MistGestureFx.phase == MistGesture.RELEASE;
        float age = MistGestureFx.age;
        float shown = release ? 1 - MistGesture.smooth((age - 30) / 14f)
                : MistGesture.smooth((MistGestureFx.p - 0.55f) / 0.45f) * MistGestureFx.fade();
        float open = release ? Mth.clamp((age - TURN_TICK) / OPENING, 0, 1) : 0;
        basis(MistGestureFx.ax, MistGestureFx.ay, MistGestureFx.az, MistGestureFx.lookRad, DOOR_DIST);
        KeyDoor.render(s, bx, by, bz, fx, fz, shown, open);
    }

    /** Porte de sortie (pleine). */
    static void exitSolids(com.arcadia.dungeon.client.fx.mesh.FxSolids s, float partial) {
        if (exitBasis(partial)) {
            KeyDoor.render(s, bx, by, bz, fx, fz, exitShown, exitOpen);
        }
    }

    /** Porte d'essai de l'auto-test ({@link KeyDoor#test}) : lumières. */
    static void test(FxDraw d, float time) {
        if (!KeyDoor.testing()) {
            return;
        }
        testBasis();
        flow = -1;
        int crystal = 0xFF000000 | ScepterGlow.mix(MistCinematic.tint().flame, MistCinematic.tint().rim, 0.45f);
        door(d, time, 1, KeyDoor.testOpen(), crystal, 1);
    }

    /** Porte d'essai de l'auto-test : géométrie pleine. */
    static void testSolids(com.arcadia.dungeon.client.fx.mesh.FxSolids s) {
        if (KeyDoor.testing()) {
            testBasis();
            KeyDoor.render(s, bx, by, bz, fx, fz, 1, KeyDoor.testOpen());
        }
    }

    private static void testBasis() {
        basis(KeyDoor.testX(), KeyDoor.testY(), KeyDoor.testZ(), KeyDoor.testYaw(), 0);
    }

    /** Base (centre du seuil) de la porte vue par la caméra du lanceur : départ devant, retour derrière. */
    static double doorX(double x, float yawRad, float dist) {
        return x - Mth.sin(yawRad) * dist;
    }

    static double doorZ(double z, float yawRad, float dist) {
        return z + Mth.cos(yawRad) * dist;
    }
}
