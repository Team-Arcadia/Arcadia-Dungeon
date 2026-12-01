package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Base des ennemis des Cimes (chevaliers et bêtes de roche) : sons de pierre, alertes au sol communes, rochers
 * (zone annoncée {@link HazardEntity#ROCK} qui porte les dégâts, plus un {@link PeaksRockEntity} qui n'est que
 * l'image du rocher en vol), recherche d'un sol libre. Aucune classe client n'est référencée ici.
 */
public abstract class PeaksEntity extends EnemyEntity {

    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

    protected PeaksEntity(EntityType<? extends PeaksEntity> type, Level level, EnemyDefinition defaults,
                          String... attackNames) {
        super(type, level, defaults, attackNames);
    }

    /** Côté client, le corps suit la direction du geste en cours : la pose pointe là où l'alerte est tracée. */
    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && move() != 0) {
            this.yBodyRot = getYRot();
            this.yHeadRot = getYRot();
        }
    }

    /** Bande d'alerte devant l'ennemi (le coup vient de lui). */
    protected final void warnLine(double length, double halfWidth, int warn) {
        hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.DANGER, (float) halfWidth, (float) length,
                getYRot(), warn, warn + 4, 0, false);
    }

    /** Disque d'alerte (le coup vient de l'ennemi). */
    protected final void warnCircle(double x, double y, double z, double radius, int warn, int style) {
        hazard(x, y, z, HazardEntity.CIRCLE, style, (float) radius, 0, getYRot(), warn, warn + 4, 0, false);
    }

    /**
     * Rocher qui part de ({@code fx}, {@code fy}, {@code fz}) et s'écrase sur le disque annoncé {@code warn} ticks
     * plus tard ; {@code linger} &gt; 0 : des gravats gardent la zone dangereuse autant de ticks.
     */
    protected final HazardEntity rock(double fx, double fy, double fz, double x, double y, double z, double radius,
                                      int warn, float damage, int linger) {
        HazardEntity zone = hazard(x, y, z, HazardEntity.CIRCLE, HazardEntity.ROCK, (float) radius, 0, 0, warn,
                warn + Math.max(4, linger), damage, linger > 0);
        if (zone != null && level() instanceof ServerLevel server) {
            PeaksRockEntity rock = ModEnemies.PEAKS_ROCK.get().create(server);
            if (rock != null) {
                rock.setup(fx, fy, fz, x, y, z, warn, (float) Math.max(0.5, radius * 0.6));
                server.addFreshEntity(rock);
            }
        }
        return zone;
    }

    /** Rocher tombé du plafond ou du ciel. */
    protected final HazardEntity rockfall(double x, double y, double z, double radius, int warn, float damage,
                                          int linger) {
        return rock(x, y + 14, z, x, y, z, radius, warn, damage, linger);
    }

    /** Hauteur d'un sol libre près de {@code y} (bloc plein, deux blocs d'air au-dessus), NaN si aucun. */
    protected final double floor(double x, double y, double z) {
        Level level = level();
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int top = Mth.floor(y) + 3;
        for (int by = top; by >= top - 8; by--) {
            this.probe.set(bx, by - 1, bz);
            if (!level.getBlockState(this.probe).isFaceSturdy(level, this.probe, Direction.UP)) {
                continue;
            }
            this.probe.set(bx, by, bz);
            boolean free = level.getBlockState(this.probe).getCollisionShape(level, this.probe).isEmpty();
            this.probe.set(bx, by + 1, bz);
            free &= level.getBlockState(this.probe).getCollisionShape(level, this.probe).isEmpty();
            if (free) {
                return by;
            }
        }
        return Double.NaN;
    }

    /** Vrai si le coup vient de devant (demi-plan face à l'ennemi). */
    protected final boolean fromFront(DamageSource source) {
        Entity from = source.getDirectEntity() != null ? source.getDirectEntity() : source.getEntity();
        if (from == null) {
            return false;
        }
        double fx = -Mth.sin(getYRot() * Mth.DEG_TO_RAD);
        double fz = Mth.cos(getYRot() * Mth.DEG_TO_RAD);
        return (from.getX() - getX()) * fx + (from.getZ() - getZ()) * fz > 0;
    }

    /** Vrai pendant la reprise de l'attaque {@code slot} (l'ennemi est ouvert). */
    protected final boolean recovering(int slot) {
        return move() == slot && moveAge(0) >= moveWindup();
    }

    protected final void swing(float volume, float pitch) {
        sound(ModSounds.SWORD_SWING.get(), volume, pitch);
    }

    protected final void alert(float pitch) {
        sound(ModSounds.TELEGRAPH.get(), 0.6F, pitch);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.DEEPSLATE_BREAK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.PEAKS_ROCK_IMPACT.get();
    }

    @Override
    protected SoundEvent stepSound() {
        return ModSounds.PEAKS_STEP.get();
    }

    @Override
    protected float getSoundVolume() {
        return 0.7F;
    }
}
