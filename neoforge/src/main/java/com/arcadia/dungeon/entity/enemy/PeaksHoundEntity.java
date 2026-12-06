package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Molosse de pierre : rapide, il harcèle. Trois gestes :
 * <ul>
 *   <li>morsure : bande très courte, anticipation brève ;</li>
 *   <li>bond (cible entre 4 et 9 blocs) : cercle d'atterrissage annoncé là où se tenait la cible, saut en cloche,
 *   coup à l'atterrissage ;</li>
 *   <li>traversée (après une morsure) : ligne tracée à travers la cible, course rapide qui l'emmène de l'autre
 *   côté : il ne reste jamais au contact.</li>
 * </ul>
 */
public final class PeaksHoundEntity extends PeaksEntity {

    public static final int BITE = 1;
    public static final int POUNCE = 2;
    public static final int DART = 3;

    /** Bond : durée du vol après l'anticipation, hauteur de la cloche. */
    public static final int POUNCE_AIR = 8;
    static final double POUNCE_HEIGHT = 1.6;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:peaks_hound",
            16, 4, 2, 0.36, 0, 28, List.of(
            new EnemyAttack("bite", 8, 10, 14, 2.2, 0.8, 1.0),
            new EnemyAttack("pounce", 12, 18, 100, 9, 1.8, 1.3),
            new EnemyAttack("dart", 9, 14, 70, 4, 0.7, 0.7)));

    private final EnemyCharge charge = new EnemyCharge(this, 0.9);
    private int bites;
    private double fromX;
    private double fromY;
    private double fromZ;

    public PeaksHoundEntity(EntityType<? extends PeaksHoundEntity> type, Level level) {
        super(type, level, DEFAULTS, EnemyAttackNames.PEAKS_HOUND);
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (distance >= 4 && ready(POUNCE, distance) && getSensing().hasLineOfSight(target)) {
            return POUNCE;
        }
        if (this.bites >= 1 && ready(DART, distance)) {
            return DART;
        }
        return ready(BITE, distance) ? BITE : 0;
    }

    @Override
    protected boolean movesDuring(int slot) {
        return slot != BITE;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        switch (slot) {
            case BITE -> {
                this.bites++;
                warnLine(attack.range(), attack.radius(), attack.windupTicks());
                sound(ModSounds.PEAKS_HOUND_GROWL.get(), 0.6F, 1.2F);
            }
            case POUNCE -> {
                int warn = attack.windupTicks() + POUNCE_AIR;
                hazard(this.aimX, this.aimY, this.aimZ, HazardEntity.CIRCLE, HazardEntity.DANGER,
                        (float) attack.radius(), 0, getYRot(), warn, warn + 4, 0, false);
                sound(ModSounds.PEAKS_HOUND_GROWL.get(), 0.9F, 0.9F);
            }
            case DART -> {
                this.bites = 0;
                float length = (float) (aimDistance() + 3.5);
                this.charge.aim(getYRot(), length);
                warnLine(length, attack.radius(), attack.windupTicks());
                sound(ModSounds.PEAKS_HOUND_GROWL.get(), 0.7F, 1.4F);
            }
            default -> {
            }
        }
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        switch (slot) {
            case BITE -> {
                hitAhead(attack.range(), attack.radius(), damage(attack), 0.2);
                sound(ModSounds.PEAKS_HOUND_BITE.get(), 0.9F, 1.0F);
            }
            case POUNCE -> {
                this.fromX = getX();
                this.fromY = getY();
                this.fromZ = getZ();
            }
            case DART -> this.charge.start(damage(attack), attack.radius(), 0.3);
            default -> {
            }
        }
    }

    @Override
    protected void follow(int slot, EnemyAttack attack, int after) {
        if (slot == DART) {
            this.charge.step();
        } else if (slot == POUNCE && after <= POUNCE_AIR) {
            float f = after / (float) POUNCE_AIR;
            double h = Math.sin(Math.PI * f) * POUNCE_HEIGHT;
            setDeltaMovement(0, 0, 0);
            setPos(Mth.lerp(f, this.fromX, this.aimX), Mth.lerp(f, this.fromY, this.aimY) + h,
                    Mth.lerp(f, this.fromZ, this.aimZ));
            if (after == POUNCE_AIR) {
                // Retombé dans un mur : on recule sur la trajectoire jusqu'à un point libre.
                for (int i = 1; i <= 8 && !level().noCollision(this); i++) {
                    double g = 1 - i / 8.0;
                    setPos(Mth.lerp(g, this.fromX, this.aimX), Mth.lerp(g, this.fromY, this.aimY),
                            Mth.lerp(g, this.fromZ, this.aimZ));
                }
                hitCircle(this.aimX, this.aimY, this.aimZ, attack.radius(), damage(attack), 0.6);
                sound(ModSounds.PEAKS_HOUND_BITE.get(), 1.0F, 0.8F);
            }
        }
    }

    @Override
    protected void finish(int slot) {
        this.charge.stop();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.PEAKS_HOUND_GROWL.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 240;
    }

    @Override
    protected float stepVolume() {
        return 0.3F;
    }
}
