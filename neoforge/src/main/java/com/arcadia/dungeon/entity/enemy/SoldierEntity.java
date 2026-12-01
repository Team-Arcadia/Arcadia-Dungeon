package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Soldat d'airain, au contact. Cinq gestes, chacun annoncé au sol avant de frapper :
 * <ul>
 *   <li>estoc : bande courte devant lui ;</li>
 *   <li>moulinet (après deux estocs) : disque autour de lui, plus lent à venir ;</li>
 *   <li>enchaînement : trois coups, chacun annoncé par sa propre bande, le dernier plus large et plus lourd ;</li>
 *   <li>charge au bouclier (cible entre 3,5 et 7 blocs) : ligne tracée, course courte, sonné contre un mur ;</li>
 *   <li>parade (juste après avoir été frappé) : bouclier levé, les coups de face sont amortis, puis riposte devant
 *   lui, plus forte si une parade a réussi.</li>
 * </ul>
 */
public final class SoldierEntity extends EnemyEntity {

    public static final int STRIKE = 1;
    public static final int SWEEP = 2;
    public static final int COMBO = 3;
    public static final int BASH = 4;
    public static final int PARRY = 5;

    /** Enchaînement : un coup toutes les {@value} ticks après le premier. */
    public static final int COMBO_STEP = 12;
    /** Chaque coup suivant de l'enchaînement est annoncé ce délai avant de tomber. */
    public static final int COMBO_WARN = 11;
    public static final int COMBO_HITS = 3;
    /** Part des dégâts de face gardée pendant la parade. */
    public static final float PARRY_KEEP = 0.2F;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:sanctum_soldier",
            26, 5, 6, 0.26, 0.2, 24, List.of(
            new EnemyAttack("strike", 12, 12, 16, 2.8, 0.9, 1.0),
            new EnemyAttack("sweep", 18, 14, 40, 2.6, 2.6, 1.3),
            new EnemyAttack("combo", 12, 34, 90, 2.6, 0.9, 0.7),
            new EnemyAttack("bash", 16, 18, 140, 7, 0.8, 1.1),
            new EnemyAttack("parry", 24, 12, 160, 3.2, 1.1, 1.0)));

    private final EnemyCharge charge = new EnemyCharge(this, 0.55);
    private int strikes;
    private boolean parried;

    public SoldierEntity(EntityType<? extends SoldierEntity> type, Level level) {
        super(type, level, DEFAULTS, "strike", "sweep", "combo", "bash", "parry");
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (hurtWithin(30) && ready(PARRY, distance)) {
            return PARRY;
        }
        if (distance >= 3.5 && ready(BASH, distance) && getSensing().hasLineOfSight(target)) {
            return BASH;
        }
        if (this.strikes >= 2 && ready(SWEEP, distance)) {
            return SWEEP;
        }
        if (this.strikes >= 1 && ready(COMBO, distance)) {
            return COMBO;
        }
        return ready(STRIKE, distance) ? STRIKE : 0;
    }

    @Override
    protected boolean movesDuring(int slot) {
        return slot == BASH;
    }

    /** Vrai pendant la garde de la parade (anticipation). */
    public boolean guarding() {
        return move() == PARRY && moveAge(0) < moveWindup();
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        switch (slot) {
            case STRIKE -> {
                this.strikes++;
                line(attack.range(), attack.radius(), attack.windupTicks());
                sound(ModSounds.TELEGRAPH.get(), 0.6F, 1.1F);
            }
            case SWEEP -> {
                this.strikes = 0;
                hazard(getX(), getY(), getZ(), HazardEntity.CIRCLE, HazardEntity.DANGER, (float) attack.radius(), 0,
                        getYRot(), attack.windupTicks(), attack.windupTicks() + 4, 0, false);
                sound(ModSounds.TELEGRAPH.get(), 0.6F, 0.9F);
                sound(SoundEvents.GRINDSTONE_USE, 0.5F, 1.6F);
            }
            case COMBO -> {
                this.strikes++;
                line(attack.range(), attack.radius(), attack.windupTicks());
                sound(ModSounds.TELEGRAPH.get(), 0.6F, 1.2F);
                sound(SoundEvents.CHAIN_PLACE, 0.6F, 1.4F);
            }
            case BASH -> {
                float length = (float) Math.min(attack.range(), aimDistance() + 1.5);
                this.charge.aim(getYRot(), length);
                hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.DANGER, (float) attack.radius(), length,
                        getYRot(), attack.windupTicks(), attack.windupTicks() + 6, 0, false);
                sound(ModSounds.TELEGRAPH.get(), 0.7F, 0.8F);
                sound(SoundEvents.SHIELD_BLOCK, 0.7F, 0.6F);
            }
            case PARRY -> {
                this.parried = false;
                line(2.5, attack.radius(), attack.windupTicks());
                sound(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.9F, 0.8F);
                sound(ModSounds.TELEGRAPH.get(), 0.5F, 0.7F);
            }
            default -> {
            }
        }
    }

    private void line(double length, double halfWidth, int warn) {
        hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.DANGER, (float) halfWidth, (float) length,
                getYRot(), warn, warn + 4, 0, false);
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        switch (slot) {
            case STRIKE, COMBO -> {
                hitAhead(attack.range(), attack.radius(), damage(attack), 0.4);
                sound(ModSounds.SWORD_SWING.get(), 1.0F, 0.9F);
            }
            case SWEEP -> {
                hitCircle(getX(), getY(), getZ(), attack.radius(), damage(attack), 0.8);
                sound(ModSounds.SWORD_SWING.get(), 1.1F, 0.8F);
            }
            case BASH -> {
                this.charge.start(damage(attack), attack.radius(), 1.2);
                sound(SoundEvents.SHIELD_BLOCK, 1.0F, 0.5F);
                sound(SoundEvents.CHAIN_STEP, 1.0F, 0.6F);
            }
            case PARRY -> {
                float amount = damage(attack) * (this.parried ? 1.5F : 1.0F);
                hitAhead(2.5, attack.radius(), amount, this.parried ? 1.0 : 0.6);
                sound(SoundEvents.SHIELD_BLOCK, 1.0F, 0.7F);
                sound(ModSounds.SWORD_SWING.get(), 1.0F, 0.7F);
            }
            default -> {
            }
        }
    }

    @Override
    protected void follow(int slot, EnemyAttack attack, int after) {
        if (slot == BASH) {
            if (this.charge.step() == EnemyCharge.WALL) {
                sound(SoundEvents.ANVIL_LAND, 0.7F, 0.9F);
            }
            return;
        }
        if (slot != COMBO) {
            return;
        }
        for (int hit = 1; hit < COMBO_HITS; hit++) {
            int at = hit * COMBO_STEP;
            boolean last = hit == COMBO_HITS - 1;
            double halfWidth = last ? attack.radius() * 1.5 : attack.radius();
            if (after == at - COMBO_WARN) {
                line(attack.range(), halfWidth, COMBO_WARN);
                sound(ModSounds.TELEGRAPH.get(), 0.5F, 1.2F + hit * 0.1F);
            } else if (after == at) {
                hitAhead(attack.range(), halfWidth, damage(attack) * (last ? 1.4F : 1.0F), last ? 0.8 : 0.3);
                sound(ModSounds.SWORD_SWING.get(), 1.0F, 0.9F + hit * 0.1F);
            }
        }
    }

    @Override
    protected void finish(int slot) {
        this.charge.stop();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && guarding() && fromFront(source)) {
            this.parried = true;
            sound(SoundEvents.SHIELD_BLOCK, 1.0F, 1.1F);
            sound(SoundEvents.ANVIL_PLACE, 0.4F, 1.8F);
            return super.hurt(source, amount * PARRY_KEEP);
        }
        return super.hurt(source, amount);
    }

    /** Vrai si le coup vient de devant (demi-plan face au soldat). */
    private boolean fromFront(DamageSource source) {
        Entity from = source.getDirectEntity() != null ? source.getDirectEntity() : source.getEntity();
        if (from == null) {
            return false;
        }
        double fx = -Mth.sin(getYRot() * Mth.DEG_TO_RAD);
        double fz = Mth.cos(getYRot() * Mth.DEG_TO_RAD);
        return (from.getX() - getX()) * fx + (from.getZ() - getZ()) * fz > 0;
    }

    /** Vrai si la parade en cours a amorti un coup (tests). */
    public boolean parried() {
        return this.parried;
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
