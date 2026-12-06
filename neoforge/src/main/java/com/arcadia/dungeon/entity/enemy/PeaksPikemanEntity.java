package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Piquier : il tient à distance, à quatre ou cinq blocs de sa cible. Trois gestes :
 * <ul>
 *   <li>estoc : longue bande fine devant lui ;</li>
 *   <li>balayage (cible trop près) : disque autour de lui, qui repousse ;</li>
 *   <li>repli (cible au contact) : il bondit en arrière pendant l'anticipation, puis une bande s'annonce depuis
 *   l'endroit où il retombe et la pique part {@value #REPLY_WARN} ticks après.</li>
 * </ul>
 */
public final class PeaksPikemanEntity extends PeaksEntity {

    public static final int THRUST = 1;
    public static final int SWEEP = 2;
    public static final int BACKSTEP = 3;

    /** Repli : délai entre l'annonce de la riposte et son coup. */
    public static final int REPLY_WARN = 10;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:peaks_pikeman",
            20, 6, 3, 0.25, 0.1, 24, List.of(
            new EnemyAttack("thrust", 13, 12, 20, 5.5, 0.5, 1.0),
            new EnemyAttack("sweep", 16, 16, 80, 3.0, 3.2, 0.8),
            new EnemyAttack("backstep", 8, 22, 140, 2.5, 0.6, 1.1)));

    /** Repli : distance du bond en arrière, en blocs. */
    static final double HOP = 3.5;

    private int hopLeft;
    private double hopStep;

    public PeaksPikemanEntity(EntityType<? extends PeaksPikemanEntity> type, Level level) {
        super(type, level, DEFAULTS, EnemyAttackNames.PEAKS_PIKEMAN);
    }

    @Override
    protected double preferredDistance() {
        return 4.5;
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (ready(BACKSTEP, distance)) {
            return BACKSTEP;
        }
        if (ready(SWEEP, distance)) {
            return SWEEP;
        }
        return ready(THRUST, distance) && getSensing().hasLineOfSight(target) ? THRUST : 0;
    }

    @Override
    protected boolean movesDuring(int slot) {
        return slot == BACKSTEP;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        switch (slot) {
            case THRUST -> {
                warnLine(attack.range(), attack.radius(), attack.windupTicks());
                alert(1.3F);
            }
            case SWEEP -> {
                warnCircle(getX(), getY(), getZ(), attack.radius(), attack.windupTicks(), HazardEntity.DANGER);
                alert(1.0F);
            }
            case BACKSTEP -> {
                // Bond en arrière pendant l'anticipation, sans dégât : le coup qui suit a sa propre alerte.
                this.hopLeft = attack.windupTicks();
                this.hopStep = HOP / Math.max(1, attack.windupTicks());
                setDeltaMovement(0, 0.3, 0);
                this.hasImpulse = true;
                sound(SoundEvents.ARMOR_EQUIP_CHAIN.value(), 0.8F, 1.3F);
            }
            default -> {
            }
        }
    }

    /** Le bond : déplacement réel (murs et vide respectés), réparti sur l'anticipation. */
    @Override
    protected void serverTick() {
        if (this.hopLeft > 0) {
            this.hopLeft--;
            if (move() == BACKSTEP) {
                float yaw = getYRot() * Mth.DEG_TO_RAD;
                move(MoverType.SELF, new Vec3(Mth.sin(yaw) * this.hopStep, 0, -Mth.cos(yaw) * this.hopStep));
            } else {
                this.hopLeft = 0;
            }
        }
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        switch (slot) {
            case THRUST -> {
                hitAhead(attack.range(), attack.radius(), damage(attack), 0.5);
                swing(1.0F, 1.4F);
            }
            case SWEEP -> {
                hitCircle(getX(), getY(), getZ(), attack.radius(), damage(attack), 1.4);
                swing(1.1F, 0.8F);
            }
            case BACKSTEP -> {
                setDeltaMovement(0, getDeltaMovement().y, 0);
                EnemyAttack thrust = attack(THRUST);
                hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.DANGER, (float) attack.radius(),
                        (float) Math.min(thrust.range() + 3, Math.max(thrust.range(), aimDistance() + 1)), getYRot(),
                        REPLY_WARN, REPLY_WARN + 4, damage(attack), false);
                alert(1.4F);
            }
            default -> {
            }
        }
    }

    @Override
    protected void follow(int slot, EnemyAttack attack, int after) {
        if (slot == BACKSTEP) {
            setDeltaMovement(0, getDeltaMovement().y, 0);
            if (after == REPLY_WARN) {
                swing(1.0F, 1.5F);
            }
        }
    }
}
