package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.entity.enemy.BoltEntity;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.HazardEntity;
import com.arcadia.dungeon.entity.enemy.PeaksChampionEntity;
import com.arcadia.dungeon.entity.enemy.PeaksEntity;
import com.arcadia.dungeon.entity.enemy.RegentEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Effets des ennemis du mod, lus depuis leurs entités (aucun message réseau) : alertes au sol des zones (disque qui
 * se remplit jusqu'au bord à l'instant du coup, bande qui avance vers sa pointe, ligne de visée qui s'allume), éclat
 * du coup, braises des zones qui brûlent, traits (halo, traînée, impact), effondrement des ennemis (étincelles et
 * éclats de cuivre) et aura du régent en phase 2. Listes tenues à l'arrivée et au départ des entités du niveau client.
 */
public final class EnemyFx {

    static final String IMPACT = ArcadiaDungeon.MOD_ID + ":enemy_impact";
    static final int ARCANE = 0xFFB47CFF;
    static final int FLAME = 0xFFFF8A3A;
    static final int COPPER = 0xFFE3A25E;
    static final int AIM = 0xFFFFC04A;
    private static final int MAX = 256;

    private static final List<HazardEntity> HAZARDS = new ArrayList<>();
    private static final List<BoltEntity> BOLTS = new ArrayList<>();
    private static final List<EnemyEntity> ENEMIES = new ArrayList<>();
    private static ClientLevel level;
    private static long salt;

    private EnemyFx() {}

    public static void register() {
        FxEngine.register(IMPACT, new Impact());
        FxEngine.ambient(new Layer());
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (event.getLevel().isClientSide()) {
                joined(event.getEntity());
            }
        });
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (event.getLevel().isClientSide()) {
                left(event.getEntity());
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clear());
    }

    static void clear() {
        HAZARDS.clear();
        BOLTS.clear();
        ENEMIES.clear();
        level = null;
    }

    private static void joined(Entity entity) {
        if (entity.level() != level && entity.level() instanceof ClientLevel client) {
            clear();
            level = client;
        }
        if (entity instanceof HazardEntity hazard && HAZARDS.size() < MAX) {
            HAZARDS.add(hazard);
        } else if (entity instanceof BoltEntity bolt && BOLTS.size() < MAX) {
            BOLTS.add(bolt);
        } else if (entity instanceof EnemyEntity enemy && ENEMIES.size() < MAX) {
            ENEMIES.add(enemy);
        }
    }

    private static void left(Entity entity) {
        if (entity instanceof HazardEntity hazard) {
            HAZARDS.remove(hazard);
        } else if (entity instanceof BoltEntity bolt) {
            if (BOLTS.remove(bolt) && bolt.tickCount < BoltEntity.MAX_AGE) {
                burst(bolt.getX(), bolt.getY(), bolt.getZ(), 0.7F, bolt.style() == BoltEntity.FLAME ? FLAME : COPPER);
            }
        } else if (entity instanceof EnemyEntity enemy) {
            ENEMIES.remove(enemy);
        }
    }

    /** Éclat ponctuel : {@code yaw} porte le rayon, la graine porte la couleur (effet local, jamais envoyé). */
    static void burst(double x, double y, double z, float radius, int argb) {
        FxEngine.spawnLocal(IMPACT, x, y, z, radius, (++salt << 32) | (argb & 0xFFFFFFFFL), null);
    }

    static int color(int style) {
        return switch (style) {
            case HazardEntity.ARCANE -> ARCANE;
            case HazardEntity.FLAME -> FLAME;
            case HazardEntity.SUMMON -> COPPER;
            case HazardEntity.AIM -> AIM;
            case HazardEntity.MEND -> FxColors.HEAL;
            case HazardEntity.ROCK, HazardEntity.RISE, HazardEntity.WARD -> PeaksFx.color(style);
            default -> FxColors.DANGER;
        };
    }

    public static int tracked() {
        return HAZARDS.size() + BOLTS.size() + ENEMIES.size();
    }

    // ---------------------------------------------------------------- dessin permanent

    private static final class Layer implements FxEngine.Ambient {
        @Override
        public boolean active() {
            return !HAZARDS.isEmpty() || !BOLTS.isEmpty() || !ENEMIES.isEmpty();
        }

        @Override
        public void tick(long gameTime) {
            ClientLevel current = Minecraft.getInstance().level;
            if (current != level) {
                clear();
                level = current;
                return;
            }
            for (int i = 0; i < HAZARDS.size(); i++) {
                tickHazard(HAZARDS.get(i));
            }
            for (int i = 0; i < BOLTS.size(); i++) {
                BoltEntity bolt = BOLTS.get(i);
                int color = bolt.style() == BoltEntity.FLAME ? FLAME : COPPER;
                Vec3 m = bolt.getDeltaMovement();
                FxParticles.spawn(bolt.style() == BoltEntity.FLAME ? FxParticles.EMBER : FxParticles.SPARK, bolt.getX(),
                        bolt.getY(), bolt.getZ(), (float) -m.x * 0.05F, 0.01F, (float) -m.z * 0.05F, 10, 0.12F, color,
                        0.9F, 0, Double.NaN);
            }
            for (int i = 0; i < ENEMIES.size(); i++) {
                EnemyEntity enemy = ENEMIES.get(i);
                if (enemy.deathTime == 1) {
                    dying(enemy);
                }
                if (enemy instanceof PeaksChampionEntity champion) {
                    PeaksFx.tickEnemy(champion, gameTime);
                    if (champion.deathTime > 0) {
                        PeaksFx.dyingTick(champion);
                    }
                }
            }
        }

        @Override
        public void render(long gameTime, float partial, FxDraw draw) {
            for (int i = 0; i < HAZARDS.size(); i++) {
                HazardFx.render(HAZARDS.get(i), partial, draw);
            }
            for (int i = 0; i < BOLTS.size(); i++) {
                bolt(BOLTS.get(i), partial, draw);
            }
            for (int i = 0; i < ENEMIES.size(); i++) {
                EnemyEntity enemy = ENEMIES.get(i);
                if (enemy instanceof RegentEntity regent && regent.inPhaseTwo() && regent.isAlive()) {
                    aura(regent, gameTime, partial, draw);
                } else if (enemy instanceof PeaksEntity) {
                    PeaksFx.enemy(enemy, gameTime, partial, draw);
                }
            }
        }
    }

    private static void tickHazard(HazardEntity hazard) {
        if (PeaksFx.handles(hazard.style()) && hazard.shape() == HazardEntity.CIRCLE) {
            PeaksFx.tickHazard(hazard);
            return;
        }
        int age = hazard.tickCount;
        int warn = hazard.warn();
        int color = color(hazard.style());
        if (age == warn && hazard.style() != HazardEntity.AIM) {
            float r = hazard.shape() == HazardEntity.CIRCLE ? hazard.radius() : hazard.radius() * 1.5F;
            if (hazard.shape() == HazardEntity.CIRCLE) {
                burst(hazard.getX(), hazard.getY(), hazard.getZ(), r, color);
            } else {
                double step = Math.max(1.5, hazard.length() / 4);
                float yaw = hazard.getYRot() * Mth.DEG_TO_RAD;
                for (double d = step / 2; d < hazard.length(); d += step) {
                    burst(hazard.getX() - Mth.sin(yaw) * d, hazard.getY(), hazard.getZ() + Mth.cos(yaw) * d, r, color);
                }
            }
            if (r >= 3 && hazard.style() != HazardEntity.MEND && hazard.style() != HazardEntity.SUMMON) {
                Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                ScreenFx.shake(0.25F + 0.05F * r, (float) camera.distanceTo(hazard.position()));
            }
        }
        if (age < warn && age % 3 == 0 && hazard.shape() == HazardEntity.CIRCLE && hazard.style() != HazardEntity.AIM) {
            SkillFxHandlers.ringOut(FxParticles.EMBER, hazard.getId() * 31L + age, 1, 4, hazard.getX(), hazard.getY(),
                    hazard.getZ(), hazard.radius(), -0.06F, 10, 0.14F, color);
        }
        if (hazard.burning() && age > warn && age % 3 == 0) {
            SkillFxHandlers.rise(FxParticles.EMBER, hazard.getId() * 17L + age, 2, 3, hazard.getX(), hazard.getY(),
                    hazard.getZ(), hazard.radius(), 0.06F, 18, 0.18F, color);
        }
        if (hazard.style() == HazardEntity.MEND && age % 2 == 0) {
            SkillFxHandlers.rise(FxParticles.GLYPH, hazard.getId() * 13L + age, 3, 2, hazard.getX(), hazard.getY(),
                    hazard.getZ(), hazard.radius(), 0.05F, 20, 0.2F, color);
        }
    }

    private static void bolt(BoltEntity bolt, float partial, FxDraw draw) {
        double x = Mth.lerp(partial, bolt.xo, bolt.getX());
        double y = Mth.lerp(partial, bolt.yo, bolt.getY());
        double z = Mth.lerp(partial, bolt.zo, bolt.getZ());
        Vec3 m = bolt.getDeltaMovement();
        boolean flame = bolt.style() == BoltEntity.FLAME;
        boolean arcane = bolt.style() == BoltEntity.ARCANE;
        int color = flame ? FLAME : arcane ? ARCANE : COPPER;
        float size = flame ? 0.55F : arcane ? 0.45F + 0.06F * Mth.sin((bolt.tickCount + partial) * 0.6F) : 0.35F;
        if (arcane) {
            draw.halo(x, y, z, size * 3.2F, FxColors.withAlpha(color, 0.25F));
        }
        draw.halo(x, y, z, size * 1.8F, FxColors.withAlpha(color, 0.55F));
        draw.flare(x, y, z, size, bolt.tickCount * 0.3F, FxColors.WHITE);
        // Projectile en volume : sphère fresnel au cœur du halo.
        FxVolume.sphere(draw, x, y, z, size * 0.4F, FxColors.withAlpha(color, 0.85F),
                FxColors.withAlpha(FxColors.WHITE, 0.35F));
        draw.streak(x - m.x * 3, y - m.y * 3, z - m.z * 3, x, y, z, size * 0.5F, FxColors.withAlpha(color, 0.9F), 0.6F);
        if (flame) {
            draw.band(x - m.x * 2, y - m.y * 2, z - m.z * 2, x, y, z, size, FxDraw.FLAME, (int) (bolt.getId() & 63),
                    FxColors.withAlpha(color, 0.8F));
        }
    }

    private static void dying(EnemyEntity enemy) {
        if (enemy instanceof PeaksEntity peaks) {
            PeaksFx.dying(peaks);
            return;
        }
        long seed = enemy.getId() * 7919L;
        double y = enemy.getY() + enemy.getBbHeight() * 0.55;
        int color = enemy instanceof RegentEntity ? FLAME : COPPER;
        SkillFxHandlers.sparks(seed, 1, enemy instanceof RegentEntity ? 120 : 36, enemy.getX(), y, enemy.getZ(), 0.12F,
                0.5F, 0.5F, 20, 0.12F, color, 0.04F, enemy.getY() + 0.05);
        SkillFxHandlers.rise(FxParticles.SHARD, seed, 2, 10, enemy.getX(), enemy.getY() + 0.3, enemy.getZ(),
                enemy.getBbWidth(), 0.08F, 24, 0.22F, COPPER);
        burst(enemy.getX(), enemy.getY(), enemy.getZ(), enemy.getBbWidth() + 0.6F, color);
    }

    /** Régent en phase 2 : flammes qui lèchent le sol autour de lui, cercle de braises. */
    private static void aura(RegentEntity regent, long gameTime, float partial, FxDraw draw) {
        double x = Mth.lerp(partial, regent.xo, regent.getX());
        double y = Mth.lerp(partial, regent.yo, regent.getY());
        double z = Mth.lerp(partial, regent.zo, regent.getZ());
        float t = gameTime + partial;
        float pulse = FxCurves.pulse(t, 30, 0.5F);
        draw.groundCircle(x, y, z, 2.6F, t * 0.02F, FxDraw.CIRCLE_GUARDIAN, 2, 1, FxColors.withAlpha(FLAME, 0.5F * pulse));
        draw.ground(x, y + 0.02, z, 3.2F, -t * 0.01F, FxAtlas.CRACKS, FxColors.withAlpha(FxColors.DANGER, 0.45F));
        for (int i = 0; i < 3; i++) {
            float a = t * 0.05F + i * 2.094F;
            draw.column(x + Mth.cos(a) * 1.4, y, z + Mth.sin(a) * 1.4, 0.5F, 1.2F + 0.4F * pulse, FxDraw.FLAME,
                    regent.getId() + i, FxColors.withAlpha(FLAME, 0.55F));
        }
    }

    // ---------------------------------------------------------------- éclat ponctuel

    private static final class Impact implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return 12;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.lod = SkillFxHandlers.lod(distance);
            fx.color = (int) fx.seed | 0xFF000000;
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (age == 0) {
                float r = Math.max(0.4F, fx.yaw);
                SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, Math.round(10 + r * 10)), fx.x, fx.y + 0.2,
                        fx.z, 0.1F, 0.25F + 0.08F * r, 0.6F, 14, 0.12F, fx.color, 0.04F, fx.y + 0.05);
                if (r >= 1.5F) {
                    SkillFxHandlers.debris(fx.seed, Math.round(4 + r * 3), fx.x, fx.y, fx.z, 0.25F);
                }
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            float r = Math.max(0.4F, fx.yaw);
            float t = FxCurves.window(age, 0, 12);
            float fade = 1 - t;
            draw.shockRing(fx.x, fx.y, fx.z, r * (0.6F + 0.7F * FxCurves.easeOutExpo(t)),
                    FxColors.withAlpha(fx.color, fade * 0.9F), fx.seed);
            draw.ground(fx.x, fx.y + 0.03, fx.z, r * 1.1F, 0, FxAtlas.HALO, FxColors.withAlpha(fx.color, fade * 0.6F));
            if (age < 5) {
                float c = 1 - age / 5;
                draw.column(fx.x, fx.y, fx.z, r * 0.9F * c + 0.1F, (0.8F + r * 0.6F) * FxCurves.easeOutExpo(age / 2),
                        FxDraw.FLAME, fx.seed, FxColors.withAlpha(fx.color, c));
                draw.halo(fx.x, fx.y + 0.4, fx.z, r * 1.4F, FxColors.withAlpha(FxColors.WHITE, 0.5F * c));
            }
        }
    }
}
