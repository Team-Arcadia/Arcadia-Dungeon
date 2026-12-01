package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.mesh.FxEmit;
import com.arcadia.dungeon.client.fx.mesh.FxMesh;
import com.arcadia.dungeon.item.ScepterStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * Lumières du geste du sceptre, pour chaque joueur qui l'utilise (additif, sans allocation) : cercle de laiton et
 * de cristal tracé au sol, brume qui rampe vers le lanceur, vent ascendant (poussières qui montent en spirale),
 * cristal qui s'illumine et attire la lumière, halo des couronnes en orbite ; au plein, éclat et trait de lumière
 * du verrouillage ; à la relâche, onde de choc dans le cercle, rayons au sol, colonne de lumière, faisceau vers le
 * ciel et brume qui jaillit. Géométrie pleine (couronnes, pièces du cercle) : {@link MistGestureSolids}.
 */
final class MistGestureFx {

    static final int BRASS = 0xFFE8C27A;
    static final int CRYSTAL = 0xFFD6ECFF;
    static final int PALE = 0xFFF1F2F6;
    static final float CIRCLE = 2.4f;

    /** Image courante d'un geste : ancre (pieds), cristal, pied du sceptre, axe ; remplis par {@link #frame}. */
    static double ax;
    static double ay;
    static double az;
    static double tipX;
    static double tipY;
    static double tipZ;
    static double footX;
    static double footY;
    static double footZ;
    static float axisX;
    static float axisY;
    static float axisZ;
    static float yawRad;
    static int phase;
    static float p;
    static float held;
    static float age;
    static boolean firstPerson;
    /** Allure du sceptre du geste, couleur du cristal (teinte de la boule pour la lanterne et la clé). */
    static ScepterStyle style = ScepterStyle.CLASSIC;
    static int crystal = CRYSTAL;
    static float lookRad;

    private MistGestureFx() {}

    /** Prépare l'image du geste de la case ; faux si rien à dessiner. */
    static boolean frame(int slot, float partial) {
        Minecraft minecraft = Minecraft.getInstance();
        phase = MistGesture.phase(slot);
        if (phase == MistGesture.NONE || minecraft.level == null) {
            return false;
        }
        Entity entity = minecraft.level.getEntity(MistGesture.entity(slot));
        if (phase == MistGesture.CHARGE && entity != null) {
            ax = Mth.lerp(partial, entity.xo, entity.getX());
            ay = Mth.lerp(partial, entity.yo, entity.getY());
            az = Mth.lerp(partial, entity.zo, entity.getZ());
        } else {
            ax = MistGesture.x(slot);
            ay = MistGesture.y(slot);
            az = MistGesture.z(slot);
        }
        yawRad = MistGesture.yaw(slot) * Mth.DEG_TO_RAD;
        lookRad = MistGesture.look(slot) * Mth.DEG_TO_RAD;
        style = MistGesture.style(slot);
        crystal = style == ScepterStyle.CLASSIC ? CRYSTAL
                : 0xFF000000 | ScepterGlow.mix(MistCinematic.tint().flame, MistCinematic.tint().rim, 0.45f);
        p = phase == MistGesture.RELEASE ? 1 : MistGesture.charge(slot, partial);
        held = phase == MistGesture.RELEASE ? LOCKED : MistGesture.held(slot, partial);
        age = MistGesture.age(slot, partial);
        firstPerson = slot == MistGesture.localSlot() && minecraft.options.getCameraType().isFirstPerson();
        if (MistScepterRender.known(slot)) {
            double[] pts = MistScepterRender.POINTS;
            int o = slot * 12;
            tipX = pts[o + MistScepterRender.TIP];
            tipY = pts[o + MistScepterRender.TIP + 1];
            tipZ = pts[o + MistScepterRender.TIP + 2];
            footX = pts[o + MistScepterRender.BASE];
            footY = pts[o + MistScepterRender.BASE + 1];
            footZ = pts[o + MistScepterRender.BASE + 2];
        } else {
            float b = MistGesture.smooth((p - 0.3f) / 0.7f);
            tipX = ax - Mth.sin(yawRad) * 0.5 * (1 - b);
            tipY = ay + 1.6 + 1.2 * b;
            tipZ = az + Mth.cos(yawRad) * 0.5 * (1 - b);
            footX = tipX;
            footY = tipY - 1.6;
            footZ = tipZ;
        }
        float dx = (float) (tipX - footX);
        float dy = (float) (tipY - footY);
        float dz = (float) (tipZ - footZ);
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        axisX = len > 1e-4f ? dx / len : 0;
        axisY = len > 1e-4f ? dy / len : 1;
        axisZ = len > 1e-4f ? dz / len : 0;
        if (phase == MistGesture.RELEASE && !MistScepterRender.known(slot)) {
            footX = ax - Mth.sin(yawRad) * 0.45;
            footY = ay;
            footZ = az + Mth.cos(yawRad) * 0.45;
        }
        return true;
    }

    /** {@code held} vu par la relâche : verrouillage fini. */
    static final float LOCKED = 30;

    /** Effacement général : annulation (retour), fin de relâche. */
    static float fade() {
        return switch (phase) {
            case MistGesture.CANCEL -> 1 - MistGesture.smooth(age / 8f);
            case MistGesture.RELEASE -> 1 - MistGesture.smooth((age - 22) / 20f);
            default -> 1;
        };
    }

    /** Tracé du cercle au sol (0 à 1). */
    static float draw() {
        return phase == MistGesture.RELEASE ? 1 : MistGesture.smooth((p - 0.04f) / 0.72f);
    }

    static void render(FxDraw d, long gameTime, float partial) {
        float time = gameTime + partial;
        float flashes = FxConfig.reducedFlashes() ? 0.35f : 1;
        KeyGestureFx.exit(d, time, partial);
        for (int s = 0; s < MistGesture.SLOTS; s++) {
            if (!frame(s, partial)) {
                continue;
            }
            float fade = fade();
            if (style == ScepterStyle.KEY) {
                KeyGestureFx.render(d, time, fade, flashes);
                continue;
            }
            circle(d, time, fade, flashes);
            if (style != ScepterStyle.LANTERN || phase != MistGesture.RELEASE) {
                creep(d, time, fade);
            }
            if (style == ScepterStyle.LANTERN) {
                LanternGestureFx.render(d, time, fade, flashes);
                continue;
            }
            updraft(d, time, fade);
            crystal(d, time, fade, flashes);
            if (phase == MistGesture.RELEASE) {
                release(d, time, flashes);
            }
        }
    }

    // ---------------------------------------------------------------- cercle

    static void circle(FxDraw d, float time, float fade, float flashes) {
        float draw = draw();
        if (draw <= 0.001f || fade <= 0) {
            return;
        }
        double y = ay + 0.03;
        float rot = time * 0.006f;
        float lock = held > 0 ? Math.max(0, 1 - held / 10) : 0;
        float burst = phase == MistGesture.RELEASE && age > MistGesture.IMPACT
                ? Math.max(0, 1 - (age - MistGesture.IMPACT) / 10) : 0;
        float glow = (0.55f + 0.25f * p + 0.6f * (lock + burst) * flashes) * fade;
        d.groundCircle(ax, y, az, CIRCLE * 1.2f, -rot * 2, FxDraw.CIRCLE_ENGINEER, 2, draw,
                FxEmit.alpha(BRASS, 0.32f * glow));
        FxMesh.ring(d, ax, y, az, 0, 1, 0, CIRCLE, 0.08f, rot, 0, draw, FxEmit.alpha(BRASS, 0.9f * glow), 0.35f);
        FxMesh.ring(d, ax, y, az, 0, 1, 0, CIRCLE - 0.16f, 0.03f, rot, 0, draw, FxEmit.alpha(BRASS, 0.7f * glow), 0.2f);
        FxMesh.ring(d, ax, y, az, 0, 1, 0, CIRCLE * 0.72f, 0.05f, -rot, 1 - draw, 1,
                FxEmit.alpha(crystal, 0.85f * glow), 0.5f);
        FxMesh.ring(d, ax, y, az, 0, 1, 0, CIRCLE * 0.26f, 0.04f, rot * 3, 0, draw,
                FxEmit.alpha(crystal, 0.7f * glow), 0.5f);
        // Graduations de laiton et six nœuds de cristal, posés à mesure que le tracé passe.
        for (int k = 0; k < 24; k++) {
            float f = k / 24f;
            if (f > draw) {
                break;
            }
            float a = rot + f * Mth.TWO_PI;
            float r0 = k % 4 == 0 ? CIRCLE * 0.74f : CIRCLE * 0.86f;
            radial(d, ax, y, az, a, r0, CIRCLE - 0.2f, k % 4 == 0 ? 0.06f : 0.03f, FxEmit.alpha(BRASS, 0.6f * glow));
        }
        for (int k = 0; k < 6; k++) {
            float f = k / 6f;
            float on = Mth.clamp((draw - f) * 6, 0, 1);
            if (on <= 0) {
                continue;
            }
            float a = -rot + f * Mth.TWO_PI;
            double nx = ax + Mth.cos(a) * CIRCLE * 0.72f;
            double nz = az + Mth.sin(a) * CIRCLE * 0.72f;
            d.halo(nx, y + 0.25, nz, 0.7f + 0.5f * lock, FxEmit.alpha(crystal, 0.4f * on * glow));
            radial(d, ax, y, az, a, CIRCLE * 0.26f, CIRCLE * 0.72f, 0.025f, FxEmit.alpha(crystal, 0.35f * on * glow));
        }
    }

    /** Trait radial à plat au sol, de {@code r0} à {@code r1}, à l'angle {@code a}. */
    static void radial(FxDraw d, double x, double y, double z, float a, float r0, float r1, float w, int argb) {
        float c = Mth.cos(a);
        float s = Mth.sin(a);
        d.quad(x + c * r0 - s * w, y, z + s * r0 + c * w, x + c * r0 + s * w, y, z + s * r0 - c * w,
                x + c * r1 + s * w, y, z + s * r1 - c * w, x + c * r1 - s * w, y, z + s * r1 + c * w,
                FxAtlas.HALO, 0, 1, 0.5f, 0.5f, argb, 0.4f);
    }

    // ---------------------------------------------------------------- brume et vent

    /** Brume basse qui rampe vers le lanceur pendant la charge, puis jaillit vers l'extérieur à la relâche. */
    static void creep(FxDraw d, float time, float fade) {
        float burst = phase == MistGesture.RELEASE
                ? FxEmit.easeOut(Mth.clamp((age - MistGesture.IMPACT) / 18f, 0, 1)) : 0;
        float strength = (phase == MistGesture.RELEASE ? 1 : p) * fade;
        if (strength <= 0.01f) {
            return;
        }
        for (int k = 0; k < 30; k++) {
            int h = MistWorldFx.hash(k, 7, 41);
            float u = (h & 1023) / 1023f;
            float v = ((h >> 10) & 1023) / 1023f;
            float a = u * Mth.TWO_PI + time * 0.003f;
            float f = (time * (0.008f + 0.006f * v) + v) % 1f;
            float r = 8 - 5.2f * f;
            float alpha = 0.3f * Mth.sin(f * Mth.PI) * strength;
            double y = ay + 0.3 + 0.25 * f;
            float size = 2.2f + 1.8f * (1 - f);
            if (burst > 0) {
                r = 1 + (2.5f + 6 * v) * burst;
                y = ay + 0.3 + (0.5 + 3 * u) * burst;
                size = 2 + 3.5f * burst;
                alpha = 0.3f * Math.min(1, burst * 4) * (1 - burst * 0.5f) * fade;
            }
            d.sprite(ax + Mth.cos(a) * r, y, az + Mth.sin(a) * r, size, (h & 255) * 0.03f + time * 0.004f,
                    FxAtlas.SMOKE, FxEmit.alpha(PALE, alpha), 0);
        }
    }

    /** Vent ascendant : poussières et éclats qui montent en spirale autour du lanceur. */
    private static void updraft(FxDraw d, float time, float fade) {
        float strength = (phase == MistGesture.RELEASE ? Math.max(0, 1 - age / 16) : p) * fade;
        if (strength <= 0.01f) {
            return;
        }
        float speed = phase == MistGesture.RELEASE ? 0.06f : 0.02f + 0.03f * p;
        for (int k = 0; k < 26; k++) {
            int h = MistWorldFx.hash(k, 19, 5);
            float u = (h & 1023) / 1023f;
            float v = ((h >> 10) & 1023) / 1023f;
            float f = (time * speed * (0.7f + 0.6f * v) + u) % 1f;
            float r = (0.6f + 1.4f * v) * (1.2f - 0.6f * f);
            float a = u * Mth.TWO_PI + time * 0.07f + f * 4;
            double x = ax + Mth.cos(a) * r;
            double z = az + Mth.sin(a) * r;
            double y = ay + 0.1 + f * (3.2 + 0.8 * v);
            float alpha = strength * Mth.sin(f * Mth.PI);
            if (k % 3 == 0) {
                d.streak(x, y - 0.35, z, x, y, z, 0.05f, FxEmit.alpha(PALE, 0.5f * alpha), 0.6f);
            } else {
                d.sprite(x, y, z, 0.07f + 0.07f * v, 0, FxAtlas.DOT, FxEmit.alpha(k % 2 == 0 ? BRASS : PALE, alpha),
                        1);
            }
        }
    }

    // ---------------------------------------------------------------- cristal

    private static void crystal(FxDraw d, float time, float fade, float flashes) {
        float lock = held > 0 && held < LOCKED ? Math.max(0, 1 - held / 8) : 0;
        float strength = (phase == MistGesture.RELEASE ? Math.max(0, 1 - age / 6) : p) * fade;
        if (strength <= 0.01f) {
            return;
        }
        // En 1re personne, la lueur du cristal est dessinée sur l'objet en main (MistScepterRender).
        if (!firstPerson) {
            d.halo(tipX, tipY, tipZ, 0.4f + 1.4f * p, FxEmit.alpha(CRYSTAL, 0.2f + 0.35f * strength));
            d.sprite(tipX, tipY, tipZ, 0.3f + 0.4f * p, time * 0.05f, FxAtlas.STAR, FxEmit.alpha(PALE, strength), 1);
            if (lock > 0) {
                d.flare(tipX, tipY, tipZ, 2.6f * lock * flashes, time * 0.02f, FxEmit.alpha(PALE, lock * flashes));
            }
        }
        FxMesh.converge(d, tipX, tipY, tipZ, 2.6f, time, p, 12, 91, FxEmit.alpha(PALE, 0.45f * strength
                * (firstPerson ? 0.5f : 1)));
        if (lock > 0) {
            // Trait de lumière le long de l'axe du lanceur : les couronnes se verrouillent.
            float a = lock * flashes * fade;
            d.beam(ax, ay, az, ax, ay + 3.6, az, 0.25f + 0.4f * lock, FxEmit.alpha(PALE, 0.5f * a));
            FxMesh.flatRing(d, ax, ay + 0.05, az, CIRCLE * (1 + 0.25f * (1 - lock)), 0.12f,
                    FxEmit.alpha(CRYSTAL, 0.8f * a), 0.6f);
        }
    }

    // ---------------------------------------------------------------- relâche

    private static void release(FxDraw d, float time, float flashes) {
        float r = age - MistGesture.IMPACT;
        if (r < 0) {
            return;
        }
        float end = 1 - MistGesture.smooth((age - 26) / 16f);
        float k = FxEmit.easeOut(Mth.clamp(r / 12, 0, 1));
        // Onde de choc dans le cercle, mur qui s'élève au bord, rayons au sol depuis le pied du sceptre.
        if (r < 14) {
            float fadeOut = 1 - r / 14;
            d.shockRing(footX, ay + 0.04, footZ, 0.6f + 9 * k, FxEmit.alpha(PALE, 0.9f * fadeOut), 7);
            FxMesh.flatRing(d, ax, ay + 0.06, az, CIRCLE + 3.5f * k, 0.25f * fadeOut, FxEmit.alpha(BRASS, fadeOut),
                    0.6f);
            FxMesh.wall(d, ax, ay, az, CIRCLE * (1 + 0.5f * k), 1.8f * fadeOut, FxEmit.alpha(CRYSTAL,
                    0.6f * fadeOut), 0.5f);
            FxMesh.rays(d, footX, ay, footZ, CIRCLE * 1.4f, 10, 23, FxEmit.alpha(PALE, 0.8f * fadeOut));
            d.flare(footX, ay + 0.2, footZ, 1.6f * fadeOut * flashes, 0, FxEmit.alpha(PALE, 0.7f * fadeOut * flashes));
        }
        // Les six éclats de cristal du cercle lancent chacun un trait de lumière vers le ciel.
        float shoot = FxEmit.easeOut(Mth.clamp((r - 1) / 7, 0, 1));
        float rot = time * 0.006f;
        for (int n = 0; n < 6 && shoot > 0; n++) {
            float a = -rot + n * Mth.TWO_PI / 6;
            double nx = ax + Mth.cos(a) * CIRCLE * 0.72f;
            double nz = az + Mth.sin(a) * CIRCLE * 0.72f;
            d.beam(nx, ay + 0.3, nz, nx, ay + 0.3 + 30 * shoot, nz, 0.16f,
                    FxEmit.alpha(CRYSTAL, 0.8f * end * (0.5f + 0.5f * flashes)));
        }
        // Colonne de lumière qui monte du cercle et faisceau du cristal vers le ciel.
        float rise = FxEmit.easeOut(Mth.clamp(r / 9, 0, 1));
        float column = Math.min(1, r / 2) * end * (0.55f + 0.45f * flashes);
        FxMesh.pillar(d, ax, ay, az, 0.8f + 0.4f * rise, 3 + 45 * rise, time, FxEmit.alpha(CRYSTAL, 0.3f * column));
        d.beam(footX, ay, footZ, footX, ay + 3 + 70 * rise, footZ, 0.25f + 0.3f * (1 - rise),
                FxEmit.alpha(PALE, 0.75f * column));
    }
}
