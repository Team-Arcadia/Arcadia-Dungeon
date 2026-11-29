package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.client.entity.TurretGeometry;
import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.entity.TurretEntity;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ingénieur : électrique vert, mécanique, hexagones et arcs. Tourelle (entité {@code arcadia_dungeon:turret},
 * dessinée par {@code client.entity.TurretRenderer}) = grille hexagonale qui se déploie, arcs ramifiés qui
 * montent vers le cristal, mise sous tension (gerbe d'étincelles de soudure qui rebondissent), puis
 * engrenage au sol et arcs périodiques ; chaque tir est un éclair ramifié parti de la bouche du canon ; à sa
 * disparition, la tourelle se désintègre en étincelles vertes. Bombe = cible hexagonale tracée à
 * l'avance, projectile crépitant, explosion (dôme hexagonal, arcs radiaux, deux cents étincelles, débris) et
 * champ d'entrave qui pulse et crépite.
 */
final class EngineerFx {

    private static final int VOLT = FxColors.ENGINEER;
    private static final int BRIGHT = 0xFFC8FFE8;
    private static final int DEEP = 0xFF1FCB8A;
    /** Hauteur du cristal de la tourelle (émetteur). */
    private static final float HEAD = TurretGeometry.CRYSTAL_HEIGHT;
    /** Dernière tourelle posée par lanceur (origine des tirs). Écrit à l'arrivée des messages seulement. */
    private static final Map<UUID, double[]> TURRETS = new HashMap<>();
    private static final int MAX_TURRETS = 16;
    private static final float FIELD_RADIUS = 4.2f;

    private EngineerFx() {}

    static void register() {
        FxEngine.register(SkillFxHandlers.id("turret"), new Turret());
        FxEngine.register(SkillFxHandlers.id("slow_bomb"), new Bomb());
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (event.getLevel().isClientSide() && event.getEntity() instanceof TurretEntity turret) {
                disintegrate(turret);
            }
        });
    }

    /** Fin de la tourelle (repli achevé, poseur parti, fin de partie) : gerbe d'étincelles et d'hexagones. */
    private static void disintegrate(TurretEntity turret) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level != turret.level()
                || minecraft.player.distanceToSqr(turret) > 48 * 48) {
            return;
        }
        // Sortie de portée de suivi (vers 128 blocs) : rien ; ici la tourelle a bien disparu.
        long seed = turret.getUUID().getLeastSignificantBits();
        double x = turret.getX();
        double y = turret.getY();
        double z = turret.getZ();
        FxSounds.play(x, y, z, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.1f, 2f);
        FxSounds.play(x, y, z, SoundEvents.PISTON_CONTRACT, 0.5f, 1.4f);
        SkillFxHandlers.sparks(seed, 8, 70, x, y + 0.8, z, 0.05f, 0.32f, 0.35f, 20, 0.09f, BRIGHT, 0.05f, y + 0.05);
        SkillFxHandlers.sparks(seed, 9, 30, x, y + HEAD, z, 0.03f, 0.18f, 0.6f, 16, 0.07f, VOLT, 0.03f, y + 0.05);
        SkillFxHandlers.rise(FxParticles.HEXBIT, seed, 10, 14, x, y + 0.3, z, 0.6f, 0.05f, 22, 0.25f, VOLT);
    }

    static void clear() {
        TURRETS.clear();
    }

    // ---------------------------------------------------------------- Tourelle

    private static final class Turret implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration("turret", fx.phase);
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = VOLT;
            fx.lod = SkillFxHandlers.lod(distance);
            if (fx.phase == SkillFx.CAST) {
                if (fx.casterId != null && (TURRETS.size() < MAX_TURRETS || TURRETS.containsKey(fx.casterId))) {
                    TURRETS.put(fx.casterId, new double[]{fx.x, fx.y, fx.z});
                }
                return;
            }
            double[] at = fx.casterId == null ? null : TURRETS.get(fx.casterId);
            if (at != null && distanceSqr(at, fx) < 20 * 20) {
                TurretEntity turret = nearest(at);
                if (turret != null) {
                    muzzle(turret, fx);
                    turret.markShot();
                } else {
                    fx.ox = at[0];
                    fx.oy = at[1] + TurretEntity.PIVOT_HEIGHT;
                    fx.oz = at[2];
                }
            } else {
                fx.oy = fx.y + 1.5;
            }
        }

        /** Tourelle la plus proche du point de pose (à l'arrivée d'un tir seulement). */
        private static TurretEntity nearest(double[] at) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null) {
                return null;
            }
            List<TurretEntity> found = level.getEntitiesOfClass(TurretEntity.class,
                    new AABB(at[0] - 1.5, at[1] - 1.5, at[2] - 1.5, at[0] + 1.5, at[1] + 2.5, at[2] + 1.5));
            TurretEntity best = null;
            double bestDistance = Double.MAX_VALUE;
            for (TurretEntity turret : found) {
                double distance = turret.distanceToSqr(at[0], at[1], at[2]);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = turret;
                }
            }
            return best;
        }

        /** Origine de l'éclair : bouche du canon, sur l'axe de visée vers la cible (la tête s'y tourne). */
        private static void muzzle(TurretEntity turret, FxInstance fx) {
            double px = turret.getX();
            double py = turret.getY() + TurretGeometry.PIVOT_HEIGHT;
            double pz = turret.getZ();
            double dx = fx.x - px;
            double dy = fx.y - py;
            double dz = fx.z - pz;
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double k = length < 1.0E-3 ? 0 : TurretGeometry.MUZZLE_LENGTH / length;
            fx.ox = px + dx * k;
            fx.oy = py + dy * k;
            fx.oz = pz + dz * k;
        }

        private static double distanceSqr(double[] at, FxInstance fx) {
            double dx = at[0] - fx.x;
            double dy = at[1] - fx.y;
            double dz = at[2] - fx.z;
            return dx * dx + dy * dy + dz * dz;
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (fx.phase != SkillFx.CAST) {
                if (FxSounds.cue(fx, 1, age, 0)) {
                    FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.12f, 2f);
                    FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.DISPENSER_LAUNCH, 0.3f, 1.9f);
                    SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, 30), fx.x, fx.y, fx.z, 0.1f, 0.4f, 0.3f,
                            12, 0.1f, BRIGHT, 0.04f, Double.NaN);
                    SkillFxHandlers.sparks(fx.seed, 2, SkillFxHandlers.count(fx, 8), fx.ox, fx.oy, fx.oz, 0.05f, 0.2f, 0.2f,
                            8, 0.08f, VOLT, 0.03f, Double.NaN);
                    FxParticles.spawn(FxParticles.HEXBIT, fx.x, fx.y, fx.z, 0, 0.03f, 0, 12, 0.5f, VOLT, 0.9f, 0, Double.NaN);
                }
                return;
            }
            double floor = fx.y + 0.05;
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.PISTON_EXTEND, 0.7f, 1.3f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.IRON_GOLEM_REPAIR, 0.6f, 1.5f);
            }
            if (FxSounds.cue(fx, 2, age, 3)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.18f, 1.9f);
            }
            if (FxSounds.cue(fx, 3, age, SkillTimelines.TURRET_DEPLOY)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BEACON_POWER_SELECT, 0.5f, 1.9f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.DISPENSER_DISPENSE, 0.6f, 0.8f);
                SkillFxHandlers.sparks(fx.seed, 3, SkillFxHandlers.count(fx, 110), fx.x, fx.y + HEAD, fx.z, 0.1f, 0.45f,
                        0.5f, 26, 0.11f, BRIGHT, 0.05f, floor);
                SkillFxHandlers.rise(FxParticles.HEXBIT, fx.seed, 4, SkillFxHandlers.count(fx, 12), fx.x, fx.y, fx.z,
                        1.6f, 0.05f, 24, 0.3f, VOLT);
            }
            // Disparition de la tourelle (fin anticipée, poseur parti) : l'effet s'éteint.
            if (fx.aux < 0 && age > SkillTimelines.TURRET_SPAWN && age % 10 == 0 && !turretPresent(fx)) {
                fx.aux = age;
            }
            if (fx.aux < 0 && age > SkillTimelines.TURRET_SPAWN && age % 40 == 17) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.06f, 2f);
                SkillFxHandlers.sparks(fx.seed + age, 5, SkillFxHandlers.count(fx, 10), fx.x, fx.y + HEAD, fx.z, 0.05f,
                        0.2f, 0.4f, 14, 0.08f, BRIGHT, 0.05f, floor);
            }
        }

        private static boolean turretPresent(FxInstance fx) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null) {
                return false;
            }
            List<TurretEntity> turrets = level.getEntitiesOfClass(TurretEntity.class,
                    new AABB(fx.x - 1, fx.y - 1, fx.z - 1, fx.x + 1, fx.y + 2.5, fx.z + 1));
            for (TurretEntity turret : turrets) {
                if (!turret.folding()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase == SkillFx.CAST) {
                renderTurret(fx, age, draw);
            } else {
                renderShot(fx, age, draw);
            }
        }

        private void renderTurret(FxInstance fx, float age, FxDraw draw) {
            float deploy = FxCurves.window(age, 0, SkillTimelines.TURRET_DEPLOY);
            float gone = fx.aux < 0 ? 1 : 1 - FxCurves.window(age, fx.aux, fx.aux + 10);
            float alpha = FxCurves.envelope(age, SkillTimelines.TURRET, 1, 20) * gone;
            if (alpha <= 0) {
                return;
            }
            double hy = fx.y + HEAD;
            draw.groundCircle(fx.x, fx.y, fx.z, 1.9f, age * 0.02f, FxDraw.CIRCLE_ENGINEER, 0, deploy,
                    FxColors.withAlpha(VOLT, alpha * (0.6f + 0.25f * FxCurves.pulse(age, 30, 0))));
            draw.groundCore(fx.x, fx.y + 0.05, fx.z, 1.3f, -age * 0.04f, FxAtlas.GEAR, FxColors.withAlpha(DEEP, alpha * 0.6f),
                    0.2f);
            // Arcs du déploiement : des sommets de l'hexagone vers le canon.
            float arcs = FxCurves.during(age, 2, SkillTimelines.TURRET_SPAWN, 2);
            if (arcs > 0) {
                for (int i = 0; i < 3; i++) {
                    float a = i * 2.0943952f + 0.5f;
                    draw.lightning(fx.x + Math.cos(a) * 1.2, fx.y + 0.05, fx.z + Math.sin(a) * 1.2, fx.x, hy, fx.z,
                            fx.seed + i * 31 + (long) (age * 2), 6, 0.18f, 0.08f, FxColors.withAlpha(VOLT, arcs * alpha), 1);
                }
            }
            if (age >= SkillTimelines.TURRET_DEPLOY && age < SkillTimelines.TURRET_DEPLOY + 10) {
                float t = (age - SkillTimelines.TURRET_DEPLOY) / 10;
                draw.shockRing(fx.x, fx.y, fx.z, 3f * FxCurves.easeOutExpo(t), FxColors.withAlpha(BRIGHT, 1 - t), fx.seed);
                draw.flare(fx.x, hy, fx.z, 2.4f * (1 - t), 0, FxColors.withAlpha(BRIGHT, 1 - t));
            }
            // Présence : émetteur qui pulse, arc périodique de la base au canon.
            draw.halo(fx.x, hy, fx.z, 0.9f + 0.2f * FxCurves.pulse(age, 14, 0), FxColors.withAlpha(VOLT, 0.6f * alpha));
            draw.sprite(fx.x, hy, fx.z, 0.55f, age * 0.08f, FxAtlas.HEX, FxColors.withAlpha(BRIGHT, 0.5f * alpha), 0.3f);
            float cycle = age % 40;
            if (age > SkillTimelines.TURRET_SPAWN && cycle >= 17 && cycle < 21) {
                float a = FxDraw.unit(fx.seed, (int) (age / 40)) * 6.28f;
                draw.lightning(fx.x + Math.cos(a) * 1.7, fx.y + 0.05, fx.z + Math.sin(a) * 1.7, fx.x, hy, fx.z,
                        fx.seed + (long) (age / 40), 6, 0.2f, 0.07f, FxColors.withAlpha(VOLT, alpha * (1 - (cycle - 17) / 4)), 1);
            }
        }

        private void renderShot(FxInstance fx, float age, FxDraw draw) {
            float zap = 1 - FxCurves.window(age, 0, SkillTimelines.TURRET_ZAP + 1);
            float rest = 1 - FxCurves.window(age, 0, SkillTimelines.TURRET_SHOT);
            float alpha = Math.max(zap, rest * 0.35f);
            draw.lightning(fx.ox, fx.oy, fx.oz, fx.x, fx.y, fx.z, fx.seed + (age < 2 ? 0 : 1), 9, 0.28f, 0.11f,
                    FxColors.withAlpha(VOLT, alpha), 2);
            draw.flare(fx.ox, fx.oy, fx.oz, 1.3f * zap, 0, FxColors.withAlpha(BRIGHT, zap));
            draw.flare(fx.x, fx.y, fx.z, 1.6f * zap, 0.6f, FxColors.withAlpha(BRIGHT, zap));
            draw.halo(fx.x, fx.y, fx.z, 1.4f, FxColors.withAlpha(VOLT, rest));
            draw.sprite(fx.x, fx.y, fx.z, 0.6f + 1.2f * FxCurves.easeOutExpo(1 - rest), age * 0.2f, FxAtlas.HEX,
                    FxColors.withAlpha(VOLT, rest), 0.3f);
        }
    }

    // ---------------------------------------------------------------- Bombe entravante

    private static final class Bomb implements FxHandler {
        private final double[] pos = new double[3];

        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration("slow_bomb", fx.phase);
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = VOLT;
            fx.lod = SkillFxHandlers.lod(distance);
            FxOrigin.fromHeldTip(fx);
        }

        /** Position du projectile sur sa parabole (t de 0 à 1). */
        private void at(FxInstance fx, float t) {
            float arc = 4 * t * (1 - t) * 2.5f;
            pos[0] = fx.ox + (fx.x - fx.ox) * t;
            pos[1] = fx.oy + (fx.y - fx.oy) * t + arc;
            pos[2] = fx.oz + (fx.z - fx.oz) * t;
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (fx.phase == SkillFx.CAST) {
                if (FxSounds.cue(fx, 1, age, 0)) {
                    FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.CROSSBOW_SHOOT, 0.7f, 1.4f);
                    FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.DISPENSER_LAUNCH, 0.5f, 1.2f);
                    SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, 14), fx.ox, fx.oy, fx.oz, 0.04f, 0.15f,
                            0.3f, 10, 0.08f, BRIGHT, 0.03f, Double.NaN);
                }
                return;
            }
            int flight = SkillTimelines.BOMB_FLIGHT;
            if (age < flight) {
                at(fx, (age + 1f) / flight);
                SkillFxHandlers.sparks(fx.seed + age, 2, SkillFxHandlers.count(fx, 6), pos[0], pos[1], pos[2], 0.03f, 0.12f,
                        0, 10, 0.08f, BRIGHT, 0.04f, Double.NaN);
                if (age % 3 == 0) {
                    FxSounds.play(pos[0], pos[1], pos[2], SoundEvents.LIGHTNING_BOLT_IMPACT, 0.04f, 2f);
                }
            }
            if (FxSounds.cue(fx, 2, age, flight)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.GENERIC_EXPLODE, 0.6f, 1.2f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1f, 0.7f);
                float distance = GuardianFx.distanceToPlayer(fx);
                ScreenFx.shake(0.4f, distance);
                ScreenFx.kick(0, -2f, distance);
                if (FxOrigin.isLocal(fx)) {
                    ScreenFx.kickFov(0.06f);
                    ScreenFx.impactFrame(2, false, BRIGHT);
                }
                if (distance < 8) {
                    ScreenFx.flash(VOLT & 0xFFFFFF, 0.25f, 4);
                }
                if (distance < 28) {
                    ScreenFx.shockwave(fx.x, fx.y + 0.5, fx.z, 6, 12, 1f);
                }
                double floor = fx.y + 0.05;
                SkillFxHandlers.sparks(fx.seed, 3, SkillFxHandlers.count(fx, 200), fx.x, fx.y + 0.4, fx.z, 0.2f, 0.85f,
                        0.4f, 22, 0.12f, BRIGHT, 0.05f, floor);
                SkillFxHandlers.sparks(fx.seed, 4, SkillFxHandlers.count(fx, 50), fx.x, fx.y + 0.4, fx.z, 0.1f, 0.4f,
                        0.3f, 26, 0.16f, VOLT, 0.04f, floor);
                SkillFxHandlers.sparks(fx.seed, 5, SkillFxHandlers.count(fx, 24), fx.x, fx.y + 0.4, fx.z, 0.05f, 0.25f,
                        0.6f, 30, 0.35f, VOLT, 0.0f, Double.NaN);
                for (int i = 0; i < SkillFxHandlers.count(fx, 30); i++) {
                    FxParticles.spawn(FxParticles.HEXBIT, fx.x, fx.y + 0.5, fx.z, FxDraw.signed(fx.seed, 80 + i) * 0.3f,
                            0.08f + FxDraw.unit(fx.seed, 81 + i) * 0.15f, FxDraw.signed(fx.seed, 82 + i) * 0.3f, 26,
                            0.32f, VOLT, 0.88f, 0.01f, floor);
                }
                SkillFxHandlers.debris(fx.seed, 24, fx.x, fx.y, fx.z, 0.3f);
            }
            if (FxSounds.cue(fx, 3, age, flight + 2)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.35f, 1.4f);
            }
            if (FxSounds.cue(fx, 4, age, flight + 5)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.CHAIN_BREAK, 0.8f, 0.6f);
            }
            int field = age - flight - SkillTimelines.BOMB_BLAST;
            if (field >= 0 && field < SkillTimelines.BOMB_RING - SkillTimelines.BOMB_BLAST - 10) {
                if (field % 12 == 0) {
                    FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.05f, 2f);
                }
                if (field % 4 == 0) {
                    SkillFxHandlers.rise(FxParticles.HEXBIT, fx.seed + age, 6, SkillFxHandlers.count(fx, 2), fx.x, fx.y,
                            fx.z, FIELD_RADIUS, 0.02f, 30, 0.22f, VOLT);
                    SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 7, SkillFxHandlers.count(fx, 4), fx.x, fx.y,
                            fx.z, FIELD_RADIUS, 0.015f, 30, 0.13f, BRIGHT);
                }
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase == SkillFx.CAST) {
                float t = FxCurves.window(age, 0, SkillTimelines.BOMB_CAST);
                draw.flare(fx.ox, fx.oy, fx.oz, 1.2f * (1 - t), age * 0.3f, FxColors.withAlpha(BRIGHT, 1 - t));
                draw.sprite(fx.ox, fx.oy, fx.oz, 0.5f + t, age * 0.3f, FxAtlas.HEX, FxColors.withAlpha(VOLT, 1 - t), 0.3f);
                return;
            }
            int flight = SkillTimelines.BOMB_FLIGHT;
            // Anticipation pour tous : la cible hexagonale se trace pendant le vol.
            float field = FxCurves.envelope(age, flight + SkillTimelines.BOMB_RING, 1, 20);
            float drawn = FxCurves.window(age, 0, flight);
            draw.groundCircle(fx.x, fx.y, fx.z, FIELD_RADIUS, age * 0.015f, FxDraw.CIRCLE_ENGINEER, 1, drawn,
                    FxColors.withAlpha(VOLT, field * (age < flight ? 0.6f : 0.55f + 0.3f * FxCurves.pulse(age, 20, 0))));
            if (age < flight) {
                renderFlight(fx, age, draw);
                return;
            }
            float after = age - flight;
            float t = FxCurves.window(after, 0, SkillTimelines.BOMB_BLAST);
            if (t < 1) {
                float fade = 1 - t;
                draw.halo(fx.x, fx.y + 0.5, fx.z, 1.5f + 6 * FxCurves.easeOutExpo(t), FxColors.withAlpha(BRIGHT, fade));
                draw.shockSphere(fx.x, fx.y + 0.5, fx.z, 0.5f + 4.5f * FxCurves.easeOutExpo(t),
                        FxColors.withAlpha(VOLT, fade), fx.seed);
                draw.shockRing(fx.x, fx.y, fx.z, 0.5f + 5f * FxCurves.easeOutExpo(t), FxColors.withAlpha(BRIGHT, fade), fx.seed);
                draw.shield(fx.x, fx.y + 0.5, fx.z, 4.5f * FxCurves.easeOutBack(FxCurves.window(after, 0, 6)), true, t,
                        FxColors.withAlpha(VOLT, fade * 0.8f));
                draw.sprite(fx.x, fx.y + 0.6, fx.z, 6 * FxCurves.easeOutExpo(t), after * 0.04f, FxAtlas.RAYS,
                        FxColors.withAlpha(VOLT, fade * 0.7f), 0.5f);
                for (int i = 0; i < 6; i++) {
                    float a = i * 1.0471976f + FxDraw.signed(fx.seed, i) * 0.4f;
                    double r = FIELD_RADIUS * (0.6 + 0.4 * FxDraw.unit(fx.seed, i + 10));
                    draw.lightning(fx.x, fx.y + 0.5, fx.z, fx.x + Math.cos(a) * r, fx.y + 0.05, fx.z + Math.sin(a) * r,
                            fx.seed + i * 13, 7, 0.3f, 0.1f, FxColors.withAlpha(VOLT, fade), 1);
                }
            }
            // Rémanence : champ d'entrave, onde qui pulse, arcs qui crépitent d'un bord à l'autre.
            if (after >= SkillTimelines.BOMB_BLAST) {
                float cycle = (after % 20) / 20;
                draw.shockRing(fx.x, fx.y, fx.z, FIELD_RADIUS * FxCurves.easeOutCubic(cycle),
                        FxColors.withAlpha(VOLT, field * 0.5f * (1 - cycle)), fx.seed + (long) (after / 20));
                draw.ground(fx.x, fx.y + 0.02, fx.z, FIELD_RADIUS, 0, FxAtlas.HALO, FxColors.withAlpha(DEEP, field * 0.25f));
                float crackle = after % 12;
                if (crackle < 3) {
                    int n = (int) (after / 12);
                    float a = FxDraw.unit(fx.seed, 40 + n) * 6.28f;
                    float b = a + 2.2f + FxDraw.unit(fx.seed, 41 + n) * 1.8f;
                    draw.lightning(fx.x + Math.cos(a) * FIELD_RADIUS, fx.y + 0.08, fx.z + Math.sin(a) * FIELD_RADIUS,
                            fx.x + Math.cos(b) * FIELD_RADIUS, fx.y + 0.08, fx.z + Math.sin(b) * FIELD_RADIUS,
                            fx.seed + n, 10, 0.35f, 0.08f, FxColors.withAlpha(VOLT, field * (1 - crackle / 3)), 2);
                }
            }
        }

        private void renderFlight(FxInstance fx, float age, FxDraw draw) {
            float t = age / SkillTimelines.BOMB_FLIGHT;
            int n = 10;
            for (int i = 0; i < n; i++) {
                at(fx, Math.max(0, t - i * 0.04f));
                SkillFxHandlers.TRAIL[i * 3] = pos[0];
                SkillFxHandlers.TRAIL[i * 3 + 1] = pos[1];
                SkillFxHandlers.TRAIL[i * 3 + 2] = pos[2];
            }
            draw.ribbon(SkillFxHandlers.TRAIL, n, 0.45f, 0.05f, VOLT, FxColors.withAlpha(DEEP, 0), FxDraw.BEAM, fx.seed);
            at(fx, t);
            draw.halo(pos[0], pos[1], pos[2], 1.1f, VOLT);
            draw.sprite(pos[0], pos[1], pos[2], 0.65f, age * 0.5f, FxAtlas.HEX, BRIGHT, 0.4f);
            draw.halo(pos[0], pos[1], pos[2], 0.4f, FxColors.WHITE);
            // Crépitement autour du projectile.
            long step = (long) (age * 3);
            for (int i = 0; i < 2; i++) {
                draw.lightning(pos[0], pos[1], pos[2], pos[0] + FxDraw.signed(fx.seed + step, i) * 0.7,
                        pos[1] + FxDraw.signed(fx.seed + step, i + 5) * 0.7, pos[2] + FxDraw.signed(fx.seed + step, i + 9) * 0.7,
                        fx.seed + step + i, 3, 0.12f, 0.05f, FxColors.withAlpha(BRIGHT, 0.8f), 0);
            }
        }
    }
}
