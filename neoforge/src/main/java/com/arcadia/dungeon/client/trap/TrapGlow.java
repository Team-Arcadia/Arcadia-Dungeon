package com.arcadia.dungeon.client.trap;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.mesh.FxEmit;
import com.arcadia.dungeon.client.fx.mesh.FxMesh;
import com.arcadia.dungeon.core.trap.TrapGeometry;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.core.trap.TrapTrigger;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Part lumineuse des pièges (lot additif du moteur {@code client.fx}) et leurs particules : au repos, l'indice
 * du déclencheur (rayon arcanique, plaque, portée) ; au télégraphe, le cercle qui se charge sous la zone, la bande
 * de danger, le voyant qui clignote de plus en plus vite et l'annonce propre au piège (portails, fissures, bouches
 * qui rougissent, bobines qui crépitent, faille au plafond, rail qui s'allume) ; au coup, l'effet du piège. Tout est
 * calculé depuis l'état synchronisé du noyau et son âge.
 */
final class TrapGlow implements FxEngine.Ambient {

    private static final int WARN = 0xFF4A2E;
    /** Voyant de chaque piège, en pixels du modèle (x à droite, y en haut, z vers l'arrière). */
    private static final float[][] LAMPS = {
            {6, 3, 6}, {-4, 10, 4}, {-6, 18, 6}, {0, 9, 0}, {-4, 11, 4},
            {4, 3, 4}, {6, 3, -6}, {0, 3, 5}, {6, 3, 6}, {-5, 11, 5}, {5, 14, 0}};

    @Override
    public boolean active() {
        return TrapClient.count > 0;
    }

    // ---------------------------------------------------------------- particules (tick client)

    @Override
    public void tick(long gameTime) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (int i = 0; i < TrapClient.count; i++) {
            TrapCoreEntity trap = TrapClient.TRAPS[i];
            if (trap == null || trap.isRemoved() || !TrapClient.near(trap, cam)) {
                continue;
            }
            FxInstance fx = TrapClient.fx(i, gameTime);
            particles(trap, fx, trap.state(), trap.stateAge(0), Math.max(1, trap.stateSpan()), gameTime);
        }
    }

    private static void particles(TrapCoreEntity trap, FxInstance fx, int state, float age, float span, long time) {
        TrapGeometry g = trap.geometry();
        boolean warning = state == TrapCoreEntity.TELEGRAPH;
        boolean active = state == TrapCoreEntity.ACTIVE;
        int a = (int) age;
        if (state == TrapCoreEntity.DISARMED && a < 2) {
            FxEmit.sparks(fx, 1, 18, g.coreX, g.coreY + 0.4, g.coreZ, 0.25f, 0.6f, g.coreY);
            FxEmit.shards(fx, 2, 8, g.coreX, g.coreY + 0.4, g.coreZ, 0.15f, g.coreY);
            return;
        }
        switch (trap.kind()) {
            case CHAIN_SNARE -> {
                if (warning && a % 3 == 0) {
                    FxEmit.motes(fx, 3, 4, g.coreX, g.coreY, g.coreZ, g.sizeX / 2f, argb(trap.kind().mainColor(), 1));
                } else if (active && a == 6) {
                    FxEmit.sparks(fx, 4, 20, g.coreX, g.coreY + 0.6, g.coreZ, 0.2f, 0.5f, g.coreY);
                }
            }
            case PENDULUM -> {
                if (active && Math.abs(g.pendulum(age) - (g.start + g.length / 2.0)) < 0.4 && a % 2 == 0) {
                    double s = g.pendulum(age);
                    FxEmit.sparks(fx, 5, 3, g.lineX(s, 0), g.coreY + 0.4, g.lineZ(s, 0), 0.15f, 0.3f, g.coreY);
                }
            }
            case PISTON_WALL -> {
                if (warning && a % 2 == 0) {
                    FxEmit.steam(fx, 6, 2, g.lineX(0.1, 0.45), g.coreY + 0.4, g.lineZ(0.1, 0.45), 0.1f, 0.05f, 0.5f);
                    FxEmit.steam(fx, 7, 2, g.lineX(0.1, -0.45), g.coreY + 0.4, g.lineZ(0.1, -0.45), 0.1f, 0.05f, 0.5f);
                } else if (active && a == 3) {
                    FxEmit.dustRing(fx, 8, 16, g.lineX(1.3, 0), g.coreY, g.lineZ(1.3, 0), 0.6f, 0.08f);
                    FxEmit.shake(0.25f, g.coreX, g.coreY, g.coreZ);
                }
            }
            case COLLAPSE_RIFT -> {
                if (warning && a % 4 == 0) {
                    FxEmit.debris(fx, 3, g.coreX + FxDraw.signed(fx.seed, 1) * g.sizeX / 2.0, g.coreY,
                            g.coreZ + FxDraw.signed(fx.seed, 2) * g.sizeZ / 2.0, 0.05f);
                } else if (active && a % 3 == 0) {
                    FxEmit.motes(fx, 9, 5, g.coreX, g.coreY - 0.6, g.coreZ, g.sizeX / 2f, argb(trap.kind().mainColor(), 1));
                }
            }
            case STEAM_VENTS -> {
                for (int v = 0; v < g.length; v++) {
                    double s = g.vent(v);
                    if (active && TrapGeometry.ventActive(v, age)) {
                        FxEmit.steam(fx, 10 + v, 5, g.lineX(s, 0), g.coreY + 0.1, g.lineZ(s, 0), 0.3f, 0.32f, 1.3f);
                    } else if (warning && a % 6 == v % 6) {
                        FxEmit.steam(fx, 30 + v, 1, g.lineX(s, 0), g.coreY + 0.05, g.lineZ(s, 0), 0.25f, 0.04f, 0.4f);
                    }
                }
            }
            case TESLA_COILS -> {
                if ((warning && a % 3 == 0) || (active && a % 4 == 0)) {
                    FxEmit.sparks(fx, 11, 3, g.coreX, g.coreY + 1.3, g.coreZ, 0.12f, 0.7f, g.coreY);
                    double b = g.coilB();
                    FxEmit.sparks(fx, 12, 3, g.lineX(b, 0), g.coreY + 1.3, g.lineZ(b, 0), 0.12f, 0.7f, g.coreY);
                }
            }
            case GEAR_GRINDER -> {
                if (active && a % 2 == 0) {
                    FxEmit.sparks(fx, 13, 6, g.coreX + FxDraw.signed(fx.seed, 3) * g.sizeX / 2.5, g.coreY + 0.3,
                            g.coreZ + FxDraw.signed(fx.seed, 4) * g.sizeZ / 2.5, 0.22f, 0.7f, g.coreY);
                }
            }
            case BOLT_RAIN -> {
                if (active && a >= 10 && a % 2 == 0) {
                    FxEmit.sparks(fx, 14, 3, g.coreX + FxDraw.signed(fx.seed, 5) * g.sizeX / 2.0, g.coreY + 0.05,
                            g.coreZ + FxDraw.signed(fx.seed, 6) * g.sizeZ / 2.0, 0.18f, 0.6f, g.coreY);
                } else if (warning && a % 3 == 0) {
                    FxEmit.motes(fx, 15, 3, g.coreX, g.coreY + 3.6, g.coreZ, g.sizeX / 2f, argb(trap.kind().mainColor(), 1));
                }
            }
            case CRYSTAL_TURRET -> {
                if (active && a % TrapKind.TURRET_PERIOD == 0 && a > 0) {
                    Vector3f aim = trap.aimPoint();
                    FxEmit.shards(fx, 16, 8, aim.x, aim.y, aim.z, 0.12f, g.coreY);
                }
            }
            case SAW_RAIL -> {
                if (active) {
                    double s = g.saw(age);
                    FxEmit.sparks(fx, 17, 4, g.lineX(s, 0), g.coreY + 0.1, g.lineZ(s, 0), 0.25f, 0.6f, g.coreY);
                } else if (warning && a % 3 == 0) {
                    FxEmit.sparks(fx, 18, 2, g.coreX, g.coreY + 0.5, g.coreZ, 0.1f, 0.5f, g.coreY);
                }
            }
        }
    }

    // ---------------------------------------------------------------- lumière (image)

    @Override
    public void render(long gameTime, float partial, FxDraw d) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float time = gameTime + partial;
        for (int i = 0; i < TrapClient.count; i++) {
            TrapCoreEntity trap = TrapClient.TRAPS[i];
            if (trap == null || trap.isRemoved() || !TrapClient.near(trap, cam)) {
                continue;
            }
            int state = trap.state();
            float age = trap.stateAge(partial);
            float span = Math.max(1, trap.stateSpan());
            TrapGeometry g = trap.geometry();
            TrapKind kind = trap.kind();
            int main = kind.mainColor();
            if (state == TrapCoreEntity.DISARMED || state == TrapCoreEntity.SPENT) {
                if (state == TrapCoreEntity.DISARMED && age < 12) {
                    d.halo(g.coreX, g.coreY + 0.4, g.coreZ, 1.6f * (1 - age / 12), argb(0xFFFFFF, 1 - age / 12));
                }
                continue;
            }
            lamp(trap, g, state, age, span, d);
            if (state == TrapCoreEntity.IDLE || state == TrapCoreEntity.COOLDOWN || state == TrapCoreEntity.ARMING) {
                hint(trap, g, time, state == TrapCoreEntity.IDLE ? 1F : 0.35F, d);
                core(g, kind, time, 0.5f, d);
                continue;
            }
            float t = Math.min(1, age / span);
            if (state == TrapCoreEntity.TELEGRAPH) {
                danger(g, kind, t, time, d);
                telegraph(trap, g, kind, t, age, time, d);
                core(g, kind, time, 0.6f + t, d);
            } else {
                strike(trap, g, kind, age, time, d);
                core(g, kind, time, 1.4f, d);
            }
        }
    }

    /** Voyant : halo rouge qui clignote au télégraphe (fréquence qui monte), doux au repos. */
    private static void lamp(TrapCoreEntity trap, TrapGeometry g, int state, float age, float span, FxDraw d) {
        float[] l = LAMPS[trap.kind().ordinal()];
        double s = -l[2] / 16.0;
        double lat = l[0] / 16.0;
        double x = g.lineX(s, lat);
        double y = g.coreY + l[1] / 16.0;
        double z = g.lineZ(s, lat);
        if (state == TrapCoreEntity.TELEGRAPH) {
            float t = Math.min(1, age / span);
            boolean on = Math.sin(age * (0.35f + 1.4f * t)) > -0.2f;
            d.halo(x, y, z, on ? 0.9f + t * 0.6f : 0.35f, argb(WARN, on ? 1 : 0.4f));
            d.flare(x, y, z, on ? 0.7f : 0.2f, age * 0.1f, argb(0xFFD0A0, on ? 0.8f : 0.2f));
        } else if (state == TrapCoreEntity.ACTIVE) {
            d.halo(x, y, z, 1.2f, argb(WARN, 0.9f));
        } else if (state == TrapCoreEntity.IDLE) {
            d.halo(x, y, z, 0.35f, argb(0x6CFFB0, 0.55f));
        } else {
            d.halo(x, y, z, 0.25f, argb(0xFFB040, 0.35f));
        }
    }

    /** Cœur de cristal : lueur du noyau à frapper. */
    private static void core(TrapGeometry g, TrapKind kind, float time, float power, FxDraw d) {
        float pulse = 0.8f + 0.2f * (float) Math.sin(time * 0.15f);
        double y = g.coreY + (kind == TrapKind.TESLA_COILS ? 1.35 : kind == TrapKind.CRYSTAL_TURRET ? 0.9 : 0.25);
        d.halo(g.coreX, y, g.coreZ, 0.5f * power * pulse, argb(kind.mainColor(), Math.min(1, 0.45f * power)));
    }

    /** Indice du déclencheur au repos : rayon arcanique, plaque, portée. */
    private static void hint(TrapCoreEntity trap, TrapGeometry g, float time, float a, FxDraw d) {
        TrapTrigger trigger = trap.trigger();
        int violet = 0xB48CFF;
        float flicker = 0.75f + 0.25f * (float) Math.sin(time * 0.6f);
        switch (trigger) {
            case BEAM -> {
                double y = g.coreY + 0.4;
                d.beam(g.lineX(g.start, 0), y, g.lineZ(g.start, 0), g.lineX(g.end(), 0), y, g.lineZ(g.end(), 0), 0.05f,
                        argb(violet, 0.55f * a * flicker));
                d.halo(g.lineX(g.start, 0), y, g.lineZ(g.start, 0), 0.3f, argb(violet, 0.6f * a));
                d.halo(g.lineX(g.end(), 0), y, g.lineZ(g.end(), 0), 0.3f, argb(violet, 0.6f * a));
            }
            case PLATE -> plate(g, argb(0xFFC870, 0.16f * a), d);
            case PROXIMITY -> FxMesh.flatRing(d, g.coreX, g.coreY + 0.03, g.coreZ, (float) g.radius, 0.04f,
                    argb(violet, 0.14f * a * flicker), 0.2f);
            default -> {
            }
        }
    }

    /** Contour lumineux de la part dangereuse au sol. */
    private static void plate(TrapGeometry g, int argb, FxDraw d) {
        double y = g.coreY + 0.03;
        if (g.kind.shape() == TrapKind.Shape.ZONE) {
            double hx = g.sizeX / 2.0;
            double hz = g.sizeZ / 2.0;
            edge(d, g.coreX - hx, y, g.coreZ - hz, g.coreX + hx, y, g.coreZ - hz, argb);
            edge(d, g.coreX + hx, y, g.coreZ - hz, g.coreX + hx, y, g.coreZ + hz, argb);
            edge(d, g.coreX + hx, y, g.coreZ + hz, g.coreX - hx, y, g.coreZ + hz, argb);
            edge(d, g.coreX - hx, y, g.coreZ + hz, g.coreX - hx, y, g.coreZ - hz, argb);
        } else if (g.kind.shape() == TrapKind.Shape.LINE) {
            double w = g.halfWidth;
            edge(d, g.lineX(g.start, -w), y, g.lineZ(g.start, -w), g.lineX(g.end(), -w), y, g.lineZ(g.end(), -w), argb);
            edge(d, g.lineX(g.start, w), y, g.lineZ(g.start, w), g.lineX(g.end(), w), y, g.lineZ(g.end(), w), argb);
        } else {
            FxMesh.flatRing(d, g.coreX, y, g.coreZ, 1.5f, 0.05f, argb, 0.2f);
        }
    }

    private static void edge(FxDraw d, double x0, double y0, double z0, double x1, double y1, double z1, int argb) {
        d.quad(x0, y0, z0, x1, y1, z1, x1, y1 + 0.001, z1, x0, y0 + 0.001, z0, FxAtlas.HALO, 0, 1, 0.5f, 0.5f, argb, 0);
        d.streak(x0, y0, z0, x1, y1, z1, 0.06f, argb, 0.1f);
    }

    /** Part dangereuse au télégraphe : cercle qui se charge (zone, portée) ou bande qui rougit (ligne). */
    private static void danger(TrapGeometry g, TrapKind kind, float t, float time, FxDraw d) {
        int warn = argb(WARN, 0.25f + 0.45f * t);
        switch (kind.shape()) {
            case ZONE -> {
                float r = (float) Math.max(g.sizeX, g.sizeZ) / 2f + 0.2f;
                d.groundCircle(g.coreX, g.coreY, g.coreZ, r, time * 0.02f, FxDraw.CIRCLE_ENGINEER, kind.ordinal() % 4,
                        t, argb(kind.mainColor(), 0.85f));
                FxMesh.flatRing(d, g.coreX, g.coreY + 0.04, g.coreZ, r * t, 0.08f, warn, 0.4f);
                plate(g, warn, d);
            }
            case LINE -> {
                plate(g, warn, d);
                double lit = g.start + (g.end() - g.start) * t;
                double y = g.coreY + 0.05;
                d.streak(g.lineX(g.start, 0), y, g.lineZ(g.start, 0), g.lineX(lit, 0), y, g.lineZ(lit, 0), 0.25f,
                        argb(WARN, 0.5f * t + 0.2f), 0.3f);
            }
            case POINT -> {
                d.groundCircle(g.coreX, g.coreY, g.coreZ, 1.4f, time * 0.04f, FxDraw.CIRCLE_MAGE, 2, t,
                        argb(kind.mainColor(), 0.9f));
                FxMesh.flatRing(d, g.coreX, g.coreY + 0.04, g.coreZ, (float) g.radius, 0.05f, argb(WARN, 0.18f * t), 0.2f);
            }
        }
    }

    /** Annonce propre au piège pendant le télégraphe. */
    private static void telegraph(TrapCoreEntity trap, TrapGeometry g, TrapKind kind, float t, float age, float time,
                                  FxDraw d) {
        int main = kind.mainColor();
        switch (kind) {
            case CHAIN_SNARE -> {
                double hx = g.sizeX / 2.0 - 0.3;
                double hz = g.sizeZ / 2.0 - 0.3;
                for (int c = 0; c < 4; c++) {
                    double x = g.coreX + (c % 2 == 0 ? -hx : hx);
                    double z = g.coreZ + (c < 2 ? -hz : hz);
                    d.groundCircle(x, g.coreY + 0.01, z, 0.55f * t + 0.1f, -time * 0.08f, FxDraw.CIRCLE_MAGE, c, 1,
                            argb(main, 0.9f));
                    d.halo(x, g.coreY + 0.1, z, 0.6f * t, argb(main, 0.7f));
                }
                FxMesh.converge(d, g.coreX, g.coreY + 0.6, g.coreZ, 2.2f, age, t, 8, trap.getId(), argb(main, 0.6f));
            }
            case PENDULUM -> {
                double c = g.start + g.length / 2.0;
                d.halo(g.lineX(c, 0), g.coreY + 3.5, g.lineZ(c, 0), 0.8f * t, argb(kind.accentColor(), 0.6f));
            }
            case PISTON_WALL -> FxMesh.ring(d, g.lineX(0.75, 0), g.coreY + 1.0, g.lineZ(0.75, 0), g.fx, 0, g.fz,
                    0.55f, 0.06f, time * 0.1f, 0, t, argb(main, 0.8f), 0.4f);
            case COLLAPSE_RIFT -> d.ground(g.coreX, g.coreY + 0.02, g.coreZ, (float) Math.max(g.sizeX, g.sizeZ) * 0.55f * t,
                    0.3f, FxAtlas.CRACKS, argb(main, 0.5f + 0.5f * t));
            case STEAM_VENTS -> {
                for (int v = 0; v < g.length; v++) {
                    float heat = FxEmit.clamp(t * g.length * 1.2f - v);
                    double s = g.vent(v);
                    d.halo(g.lineX(s, 0), g.coreY + 0.06, g.lineZ(s, 0), 0.7f * heat, argb(0xFF7A3D, 0.7f * heat));
                }
            }
            case TESLA_COILS -> {
                double b = g.coilB();
                for (int k = 0; k < 2; k++) {
                    double x = k == 0 ? g.coreX : g.lineX(b, 0);
                    double z = k == 0 ? g.coreZ : g.lineZ(b, 0);
                    d.halo(x, g.coreY + 1.35, z, 0.5f + t, argb(main, 0.5f + 0.4f * t));
                    if (((int) age) % 3 != 0) {
                        d.lightning(x, g.coreY + 1.35, z, x + FxDraw.signed((long) age, k) * 0.6, g.coreY + 0.6,
                                z + FxDraw.signed((long) age, k + 2) * 0.6, (long) age * 7 + k, 5, 0.15f, 0.05f,
                                argb(0xE8F6FF, 0.8f));
                    }
                }
            }
            case GEAR_GRINDER -> d.ground(g.coreX, g.coreY + 0.02, g.coreZ, (float) Math.max(g.sizeX, g.sizeZ) * 0.5f,
                    time * 0.05f, FxAtlas.GEAR, argb(main, 0.45f * t));
            case BOLT_RAIN -> {
                float r = (float) Math.max(g.sizeX, g.sizeZ) / 2f;
                d.circle(g.coreX, g.coreY + 4.4, g.coreZ, 0, -1, 0, r * (0.4f + 0.6f * t), -time * 0.03f,
                        FxDraw.CIRCLE_MAGE, 3, t, argb(main, 0.9f));
                d.disc(g.coreX, g.coreY + 4.38, g.coreZ, 0, -1, 0, r * 0.8f * t, time * 0.05f, FxAtlas.CRACKS,
                        argb(0xA05CFF, 0.6f), 0.2f);
                FxMesh.pillar(d, g.coreX, g.coreY + 0.6, g.coreZ, 0.06f, 3.8f, age, argb(main, 0.3f * t));
            }
            case CRYSTAL_TURRET -> FxMesh.converge(d, g.coreX, g.coreY + 0.9, g.coreZ, 1.6f, age, t, 6, trap.getId(),
                    argb(main, 0.6f));
            case SAW_RAIL -> {
                double lit = g.start + (g.end() - g.start) * t;
                double y = g.coreY + 0.1;
                d.beam(g.lineX(g.start, 0.18), y, g.lineZ(g.start, 0.18), g.lineX(lit, 0.18), y, g.lineZ(lit, 0.18),
                        0.05f, argb(main, 0.8f));
                d.beam(g.lineX(g.start, -0.18), y, g.lineZ(g.start, -0.18), g.lineX(lit, -0.18), y, g.lineZ(lit, -0.18),
                        0.05f, argb(main, 0.8f));
            }
        }
    }

    /** Effet lumineux du coup. */
    private static void strike(TrapCoreEntity trap, TrapGeometry g, TrapKind kind, float age, float time, FxDraw d) {
        int main = kind.mainColor();
        switch (kind) {
            case CHAIN_SNARE -> {
                float r = (float) Math.max(g.sizeX, g.sizeZ) / 2f;
                float fade = 1 - FxEmit.clamp((age - 50) / 10f);
                d.groundCircle(g.coreX, g.coreY, g.coreZ, r + 0.2f, time * 0.02f, FxDraw.CIRCLE_ENGINEER, 0, 1,
                        argb(main, 0.8f * fade));
                if (age < 8) {
                    FxMesh.wall(d, g.coreX, g.coreY, g.coreZ, r * (0.5f + age / 8f), 1.4f, argb(main, 0.6f * (1 - age / 8)), 0.5f);
                }
            }
            case PENDULUM -> {
                double s0 = g.pendulum(Math.max(0, age - 2));
                double s1 = g.pendulum(age);
                double y = g.coreY + 0.55;
                d.streak(g.lineX(s0, 0), y, g.lineZ(s0, 0), g.lineX(s1, 0), y, g.lineZ(s1, 0), 0.35f,
                        argb(kind.accentColor(), 0.45f), 0.5f);
            }
            case PISTON_WALL -> {
                if (age >= 3 && age < 10) {
                    float k = (age - 3) / 7f;
                    double s = 1 + k * (g.length - 0.5);
                    FxMesh.ring(d, g.lineX(s, 0), g.coreY + 1, g.lineZ(s, 0), g.fx, 0, g.fz, 1.3f, 0.12f, 0, 0, 1,
                            argb(0xFFE0C0, 0.7f * (1 - k)), 0.5f);
                }
            }
            case COLLAPSE_RIFT -> {
                float open = FxEmit.clamp((age - 6) / 10f) * (1 - FxEmit.clamp((age - 50) / 10f));
                float r = (float) Math.max(g.sizeX, g.sizeZ) * 0.5f;
                d.groundCore(g.coreX, g.coreY - 0.9, g.coreZ, r * open * 1.1f, time * 0.03f, FxAtlas.RUNES,
                        argb(main, 0.9f * open), 0.4f);
                d.ground(g.coreX, g.coreY - 0.92, g.coreZ, r * open * 1.4f, -time * 0.02f, FxAtlas.CRACKS,
                        argb(0xE0B0FF, 0.6f * open));
                FxMesh.pillar(d, g.coreX, g.coreY - 0.9, g.coreZ, r * 0.45f * open, 2.4f, age, argb(main, 0.35f * open));
            }
            case STEAM_VENTS -> {
                for (int v = 0; v < g.length; v++) {
                    if (TrapGeometry.ventActive(v, age)) {
                        float local = age - v * TrapKind.VENT_STEP;
                        float k = FxEmit.clamp(local / 3f) * (1 - FxEmit.clamp((local - 7) / 3f));
                        double s = g.vent(v);
                        d.column(g.lineX(s, 0), g.coreY, g.lineZ(s, 0), 0.7f * k, 2.4f * k, FxDraw.FLAME, v,
                                argb(0xFFE2B0, 0.55f * k));
                        d.halo(g.lineX(s, 0), g.coreY + 0.1, g.lineZ(s, 0), 1.0f * k, argb(0xFF7A3D, 0.6f * k));
                    }
                }
            }
            case TESLA_COILS -> {
                if (age >= 4) {
                    double b = g.coilB();
                    double y = g.coreY + 1.35;
                    long seed = (long) (age / 2);
                    d.lightning(g.coreX, y, g.coreZ, g.lineX(b, 0), y, g.lineZ(b, 0), seed * 13, 12, 0.35f, 0.12f,
                            argb(main, 1), 2);
                    d.lightning(g.coreX, y, g.coreZ, g.lineX(b, 0), y, g.lineZ(b, 0), seed * 29 + 5, 10, 0.25f, 0.06f,
                            argb(0xFFFFFF, 0.9f), 0);
                    d.halo(g.coreX, y, g.coreZ, 1.3f, argb(main, 0.8f));
                    d.halo(g.lineX(b, 0), y, g.lineZ(b, 0), 1.3f, argb(main, 0.8f));
                }
            }
            case GEAR_GRINDER -> {
                float r = (float) Math.max(g.sizeX, g.sizeZ) / 2f;
                d.ground(g.coreX, g.coreY + 0.03, g.coreZ, r * 1.05f, time * 0.2f, FxAtlas.GEAR, argb(main, 0.55f));
                d.halo(g.coreX, g.coreY + 0.2, g.coreZ, r * 1.2f, argb(0xFF8A3D, 0.25f));
            }
            case BOLT_RAIN -> {
                float r = (float) Math.max(g.sizeX, g.sizeZ) / 2f;
                float fade = 1 - FxEmit.clamp((age - 36) / 4f);
                d.circle(g.coreX, g.coreY + 4.4, g.coreZ, 0, -1, 0, r, -time * 0.05f, FxDraw.CIRCLE_MAGE, 3, 1,
                        argb(main, 0.9f * fade));
                d.disc(g.coreX, g.coreY + 4.38, g.coreZ, 0, -1, 0, r * 0.85f, time * 0.08f, FxAtlas.CRACKS,
                        argb(0xA05CFF, 0.7f * fade), 0.3f);
            }
            case CRYSTAL_TURRET -> turret(trap, g, age, d);
            case SAW_RAIL -> {
                double s = g.saw(age);
                d.halo(g.lineX(s, 0), g.coreY + 0.55, g.lineZ(s, 0), 1.1f, argb(main, 0.5f));
                double s0 = g.saw(Math.max(0, age - 3));
                d.streak(g.lineX(s0, 0), g.coreY + 0.1, g.lineZ(s0, 0), g.lineX(s, 0), g.coreY + 0.1, g.lineZ(s, 0),
                        0.2f, argb(0xFF8A3D, 0.7f), 0.6f);
            }
        }
    }

    /** Tourelle : visée (trait fin rouge) puis tir (faisceau épais et éclat au point visé). */
    private static void turret(TrapCoreEntity trap, TrapGeometry g, float age, FxDraw d) {
        int period = TrapKind.TURRET_PERIOD;
        float local = age % period;
        int shot = (int) (age / period);
        Vector3f aim = trap.aimPoint();
        double ex = g.coreX;
        double ey = g.coreY + 1.15;
        double ez = g.coreZ;
        if (shot < TrapKind.TURRET_SHOTS && local >= period - 10) {
            float k = (local - (period - 10)) / 10f;
            d.beam(ex, ey, ez, aim.x, aim.y, aim.z, 0.03f + 0.03f * k, argb(0xFF3040, 0.5f + 0.4f * k));
            d.halo(aim.x, aim.y, aim.z, 0.4f + 0.4f * k, argb(0xFF3040, 0.6f));
        } else if (shot >= 1 && local < 4) {
            float k = 1 - local / 4f;
            d.beam(ex, ey, ez, aim.x, aim.y, aim.z, 0.25f * k, argb(trap.kind().mainColor(), k));
            d.halo(aim.x, aim.y, aim.z, 1.4f * k, argb(0xFFFFFF, k));
            d.halo(ex, ey, ez, 1.0f * k, argb(trap.kind().mainColor(), k));
        }
    }

    private static int argb(int rgb, float alpha) {
        int a = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        return a << 24 | rgb & 0xFFFFFF;
    }
}
