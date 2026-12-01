package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.mesh.FxEmit;
import com.arcadia.dungeon.client.fx.mesh.FxSolids;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Géométrie pleine du geste : les trois couronnes du sceptre qui s'en détachent, grandissent et orbitent autour du
 * lanceur, se verrouillent au plein (alignées sur son axe : taille, cristal, sol), puis s'abattent au sol à la
 * relâche ou reviennent sur le sceptre à l'annulation ; pièces de laiton du cercle et éclats de cristal qui sortent
 * du sol. Dessinée après les entités, sans allocation par image.
 */
final class MistGestureSolids {

    private static final ResourceLocation QUARTZ = ResourceLocation.withDefaultNamespace("block/quartz_block_bottom");
    /** Par couronne : rayon sur le sceptre, rayon d'orbite, dents, épaisseur, inclinaison, vitesse, phase, hauteur. */
    private static final float[] MODEL_R = {0.164f, 0.12f, 0.149f};
    private static final float[] ORBIT_R = {1.55f, 1.15f, 1.95f};
    private static final int[] TEETH = {40, 24, 56};
    private static final float[] DEPTH = {0.05f, 0.045f, 0.035f};
    private static final float[] TILT = {0.55f, 0.8f, 0.35f};
    private static final float[] SPEED = {0.05f, -0.07f, 0.035f};
    private static final float[] PHASE = {0, 2.1f, 4.2f};
    private static final float[] HEIGHT = {1.05f, 1.2f, 0.85f};
    private static final float[] SPIN = {1, -1.6f, 0.6f};
    private static final float[] SLAM_R = {1.8f, 1.1f, MistGestureFx.CIRCLE};
    private static FxSolids solids;

    /** Couronne courante : centre, normale, rayon. */
    private static double cx;
    private static double cy;
    private static double cz;
    private static float nx;
    private static float ny;
    private static float nz;
    private static float radius;

    private MistGestureSolids() {}

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        boolean exit = MistCinematic.mode() == MistCinematic.Mode.REVEAL && MistCinematic.door();
        if (!MistGesture.any() && !exit && !KeyDoor.testing()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = minecraft.level.getGameTime() + partial;
        Vec3 cam = event.getCamera().getPosition();
        if (solids == null) {
            solids = new FxSolids();
        }
        solids.begin(event.getPoseStack(), minecraft.level, cam.x, cam.y, cam.z);
        if (exit) {
            KeyGestureFx.exitSolids(solids, partial);
        }
        KeyGestureFx.testSolids(solids);
        for (int s = 0; s < MistGesture.SLOTS; s++) {
            if (!MistGestureFx.frame(s, partial)) {
                continue;
            }
            solids.lightAt(MistGestureFx.ax, MistGestureFx.ay, MistGestureFx.az);
            if (MistGestureFx.style == com.arcadia.dungeon.item.ScepterStyle.KEY) {
                KeyGestureFx.solids(solids);
                continue;
            }
            float detach = MistGestureFx.phase == MistGesture.RELEASE ? 1 : MistGesture.detach(s, partial);
            if (detach > 0.02f && MistGestureFx.style == com.arcadia.dungeon.item.ScepterStyle.CLASSIC) {
                for (int k = 0; k < 3; k++) {
                    crown(s, k, detach, time);
                    solids.push(cx, cy, cz);
                    solids.alignY(nx, ny, nz);
                    solids.pitch(90);
                    float spin = spin(k, partial, s);
                    solids.rim(radius, DEPTH[k] * Math.min(1, 0.4f + radius), TEETH[k], spin,
                            k == 2 ? FxSolids.COPPER : FxSolids.BRASS, k == 2 ? 0xFFF0C8A8 : 0xFFF0D498,
                            solids.light());
                    solids.pop();
                }
            }
            pieces(time);
        }
        solids.end();
    }

    /** Couronne {@code k} : orbite, verrouillage, détachement du sceptre, chute à la relâche. */
    private static void crown(int slot, int k, float detach, float time) {
        boolean fp = MistGestureFx.firstPerson;
        double ax = MistGestureFx.ax;
        double ay = MistGestureFx.ay;
        double az = MistGestureFx.az;
        // Orbite inclinée qui précesse.
        float tilt = TILT[k] * (fp ? 0.35f : 1);
        float phi = time * SPEED[k] + PHASE[k];
        float ox = Mth.sin(tilt) * Mth.cos(phi);
        float oy = Mth.cos(tilt);
        float oz = Mth.sin(tilt) * Mth.sin(phi);
        double ocy = ay + HEIGHT[k] * (fp ? 0.7f : 1);
        float or = ORBIT_R[k] * (fp ? 1.2f : 1);
        // Verrouillage : toutes à plat, alignées sur l'axe (taille, cristal, sol).
        float held = MistGestureFx.held;
        float lock = held > 0 ? FxEmit.back(Math.min(1, held / MistGesture.LOCK)) : 0;
        float lc = Mth.clamp(lock, 0, 1);
        double lx = ax;
        double ly = ay + 0.95;
        double lz = az;
        float lr = 1.55f;
        if (k == 1) {
            boolean overhead = !fp && MistScepterRender.known(slot);
            lx = overhead ? MistGestureFx.tipX : ax;
            ly = overhead ? MistGestureFx.tipY - 0.05 : ay + 0.45;
            lz = overhead ? MistGestureFx.tipZ : az;
            lr = overhead ? 0.55f : 1.0f;
        } else if (k == 2) {
            ly = ay + 0.06;
            lr = MistGestureFx.CIRCLE;
        }
        cx = Mth.lerp(lc, ax, lx);
        cy = Mth.lerp(lc, ocy, ly);
        cz = Mth.lerp(lc, az, lz);
        radius = Mth.lerp(lock, or, lr);
        nx = Mth.lerp(lc, ox, 0);
        ny = Mth.lerp(lc, oy, 1);
        nz = Mth.lerp(lc, oz, 0);
        // Détachement : du sceptre (point de la couronne, axe du sceptre) vers l'orbite.
        double[] pts = MistScepterRender.POINTS;
        int o = slot * 12 + (k == 1 ? MistScepterRender.COG : MistScepterRender.CROWN);
        boolean known = MistScepterRender.known(slot);
        double sx = known ? pts[o] : MistGestureFx.tipX;
        double sy = known ? pts[o + 1] : MistGestureFx.tipY;
        double sz = known ? pts[o + 2] : MistGestureFx.tipZ;
        float e = MistGesture.smooth(detach);
        cx = Mth.lerp(e, sx, cx);
        cy = Mth.lerp(e, sy, cy);
        cz = Mth.lerp(e, sz, cz);
        radius = Mth.lerp((float) Math.pow(e, 1.5), MODEL_R[k], radius);
        nx = Mth.lerp(e, MistGestureFx.axisX, nx);
        ny = Mth.lerp(e, MistGestureFx.axisY, ny);
        nz = Mth.lerp(e, MistGestureFx.axisZ, nz);
        if (MistGestureFx.phase == MistGesture.RELEASE) {
            float age = MistGestureFx.age;
            float slam = 1 - cube(1 - Mth.clamp(age / MistGesture.IMPACT, 0, 1));
            float after = FxEmit.easeOut(Mth.clamp((age - MistGesture.IMPACT) / 10, 0, 1));
            float sink = MistGesture.smooth((age - 12) / 26);
            cx = Mth.lerp(slam, cx, ax);
            cy = Mth.lerp(slam, cy, ay + 0.1 - 0.03 * k) - 0.7 * sink;
            cz = Mth.lerp(slam, cz, az);
            radius = Mth.lerp(slam, radius, SLAM_R[k]) + 0.5f * after;
            nx = Mth.lerp(slam, nx, 0);
            ny = Mth.lerp(slam, ny, 1);
            nz = Mth.lerp(slam, nz, 0);
        }
    }

    /** Rotation (degrés) : accélère avec la charge, ralentit au verrouillage puis avance par crans d'horloge. */
    private static float spin(int k, float partial, int slot) {
        float c = Math.min(MistGesture.chargeTicks(slot, partial), 24);
        float spin = 2 * c + 10 * c * c / 48;
        float held = MistGestureFx.held;
        if (held > 0) {
            float h = Math.min(held, MistGesture.LOCK);
            spin += 12 * (h - h * h / (2 * MistGesture.LOCK));
            if (held > MistGesture.LOCK) {
                float step = (held - MistGesture.LOCK) / 10;
                float whole = (float) Math.floor(step);
                spin += 7.5f * (whole + MistGesture.smooth((step - whole) * 3));
            }
        }
        if (MistGestureFx.phase == MistGesture.RELEASE) {
            spin += 40 * MistGestureFx.age;
        }
        return spin * SPIN[k];
    }

    /** Pièces de laiton du cercle et éclats de cristal qui sortent du sol à mesure que le cercle se trace. */
    private static void pieces(float time) {
        float draw = MistGestureFx.draw();
        if (draw <= 0.001f) {
            return;
        }
        double ax = MistGestureFx.ax;
        double ay = MistGestureFx.ay;
        double az = MistGestureFx.az;
        float sink = 1 - MistGestureFx.fade();
        float rot = time * 0.006f;
        float r = MistGestureFx.CIRCLE + 0.12f;
        float seg = Mth.TWO_PI * r / 32 * 1.04f;
        for (int k = 0; k < 32; k++) {
            float f = k / 32f;
            float up = Mth.clamp((draw - f) * 8, 0, 1);
            if (up <= 0) {
                break;
            }
            float a = rot + (f + 0.5f / 32) * Mth.TWO_PI;
            solids.push(ax + Mth.cos(a) * r, ay + 0.02 - (1 - up) * 0.1 - 0.12 * sink, az + Mth.sin(a) * r);
            solids.yaw(-(a * Mth.RAD_TO_DEG + 90));
            solids.box(0, 0, 0, seg, 0.05f, k % 4 == 0 ? 0.16f : 0.1f, FxSolids.BRASS, 0xFFE6C07A, solids.light());
            solids.pop();
        }
        float burst = 0;
        if (MistGestureFx.phase == MistGesture.RELEASE) {
            float age = MistGestureFx.age - MistGesture.IMPACT;
            burst = age > 0 ? Mth.sin(Math.min(1, age / 8) * Mth.PI) : 0;
        }
        for (int k = 0; k < 6; k++) {
            float f = k / 6f;
            float on = Mth.clamp((draw - f) * 6, 0, 1) * (1 - sink);
            if (on <= 0) {
                continue;
            }
            float a = -rot + f * Mth.TWO_PI;
            float rr = MistGestureFx.CIRCLE * 0.72f;
            float h = (0.42f + 0.2f * burst) * on;
            solids.push(ax + Mth.cos(a) * rr, ay - 0.03, az + Mth.sin(a) * rr);
            // Grappe d'éclats penchés vers l'extérieur, en losange.
            solids.yaw(-(a * Mth.RAD_TO_DEG + 90));
            solids.pitch(-14);
            shard(0, h, 0.075f);
            solids.roll(24);
            shard(0.05f, h * 0.6f, 0.055f);
            solids.roll(-46);
            shard(-0.05f, h * 0.48f, 0.05f);
            solids.pop();
        }
    }

    /** Éclat de cristal debout, en losange, pointe effilée. */
    private static void shard(float x, float h, float w) {
        solids.pushLocal(x, 0, 0);
        solids.yaw(45);
        solids.box(0, h * 0.4f, 0, w, h * 0.8f, w, QUARTZ, 0xFFE2F0FF, solids.glow());
        solids.box(0, h * 0.88f, 0, w * 0.55f, h * 0.2f, w * 0.55f, QUARTZ, 0xFFF2F8FF, solids.glow());
        solids.pop();
    }

    private static float cube(float x) {
        return x * x * x;
    }
}
