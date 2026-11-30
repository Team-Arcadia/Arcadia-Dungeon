package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Soldat d'airain, au contact : estoc (bande courte devant lui) et, une fois sur trois, moulinet (disque autour de lui,
 * plus lent à venir). Lame levée haut pendant l'anticipation : on a le temps de reculer.
 */
public final class SoldierEntity extends EnemyEntity {

    public static final int STRIKE = 1;
    public static final int SWEEP = 2;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:sanctum_soldier",
            26, 5, 6, 0.26, 0.2, 24, List.of(
            new EnemyAttack("strike", 12, 12, 16, 2.8, 0.9, 1.0),
            new EnemyAttack("sweep", 18, 14, 40, 2.6, 2.6, 1.3)));

    private int strikes;

    public SoldierEntity(EntityType<? extends SoldierEntity> type, Level level) {
        super(type, level, DEFAULTS, "strike", "sweep");
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (this.strikes >= 2 && ready(SWEEP, distance)) {
            return SWEEP;
        }
        return ready(STRIKE, distance) ? STRIKE : 0;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        if (slot == STRIKE) {
            this.strikes++;
            hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.DANGER, (float) attack.radius(),
                    (float) attack.range(), getYRot(), attack.windupTicks(), attack.windupTicks() + 4, 0, false);
            sound(ModSounds.TELEGRAPH.get(), 0.6F, 1.1F);
        } else {
            this.strikes = 0;
            hazard(getX(), getY(), getZ(), HazardEntity.CIRCLE, HazardEntity.DANGER, (float) attack.radius(), 0,
                    getYRot(), attack.windupTicks(), attack.windupTicks() + 4, 0, false);
            sound(ModSounds.TELEGRAPH.get(), 0.6F, 0.9F);
            sound(SoundEvents.GRINDSTONE_USE, 0.5F, 1.6F);
        }
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        if (slot == STRIKE) {
            hitAhead(attack.range(), attack.radius(), damage(attack), 0.4);
            sound(ModSounds.SWORD_SWING.get(), 1.0F, 0.9F);
        } else {
            hitCircle(getX(), getY(), getZ(), attack.radius(), damage(attack), 0.8);
            sound(ModSounds.SWORD_SWING.get(), 1.1F, 0.8F);
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 1.5F + (this.random.nextFloat() - 0.5F) * 0.2F;
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F;
    }

    @Override
    protected SoundEvent stepSound() {
        return SoundEvents.CHAIN_STEP;
    }
}
