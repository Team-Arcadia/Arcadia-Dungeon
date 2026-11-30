package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Arcaniste : reste en retrait, trace un glyphe sous la cible qui éclate un temps après (on le voit se remplir), et
 * soigne un allié blessé à portée (glyphe vert sur lui, puis soin et garde). Le soutien ne vise que les ennemis du mod.
 */
public final class ArcanistEntity extends EnemyEntity {

    public static final int GLYPH = 1;
    public static final int MEND = 2;
    /** Le glyphe éclate ce délai après la fin du geste : le temps de sortir du cercle. */
    static final int GLYPH_LEAD = 8;
    private static final float WOUNDED = 0.7F;
    private static final int SCAN = 20;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:sanctum_arcanist",
            20, 6, 1, 0.23, 0.0, 26, List.of(
            new EnemyAttack("glyph", 26, 14, 50, 14, 2.4, 1.2),
            new EnemyAttack("mend", 20, 10, 140, 10, 1.0, 0.25)));

    private EnemyEntity patient;
    private int scan;

    public ArcanistEntity(EntityType<? extends ArcanistEntity> type, Level level) {
        super(type, level, DEFAULTS, "glyph", "mend");
    }

    @Override
    protected double preferredDistance() {
        return 8;
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (cooled(MEND) && --this.scan <= 0) {
            this.scan = SCAN;
            this.patient = wounded(attack(MEND).range());
            if (this.patient != null) {
                return MEND;
            }
        }
        return ready(GLYPH, distance) && getSensing().hasLineOfSight(target) ? GLYPH : 0;
    }

    /** Soigne cet allié tout de suite s'il est blessé et que le soin est prêt (tests, auto-test). */
    public boolean mend(EnemyEntity ally) {
        if (!canStart() || !cooled(MEND) || ally == null || ally == this || !ally.isAlive()) {
            return false;
        }
        this.patient = ally;
        beginAt(MEND, null, ally.getX(), ally.getY(), ally.getZ());
        return true;
    }

    private EnemyEntity wounded(double range) {
        EnemyEntity best = null;
        for (EnemyEntity ally : level().getEntitiesOfClass(EnemyEntity.class, getBoundingBox().inflate(range))) {
            if (ally != this && ally.isAlive() && ally.getHealth() < ally.getMaxHealth() * WOUNDED
                    && (best == null || ally.getHealth() / ally.getMaxHealth() < best.getHealth() / best.getMaxHealth())) {
                best = ally;
            }
        }
        return best;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        if (slot == GLYPH) {
            int warn = attack.windupTicks() + GLYPH_LEAD;
            hazard(this.aimX, this.aimY, this.aimZ, HazardEntity.CIRCLE, HazardEntity.ARCANE, (float) attack.radius(), 0,
                    getYRot(), warn, warn + 10, damage(attack), false);
            sound(ModSounds.TELEGRAPH.get(), 0.7F, 1.3F);
        } else if (this.patient != null) {
            this.aimX = this.patient.getX();
            this.aimY = this.patient.getY();
            this.aimZ = this.patient.getZ();
            hazard(this.aimX, this.aimY, this.aimZ, HazardEntity.CIRCLE, HazardEntity.MEND, (float) attack.radius(), 0,
                    getYRot(), attack.windupTicks(), attack.windupTicks() + 12, 0, false);
            sound(SoundEvents.EVOKER_PREPARE_WOLOLO, 0.7F, 1.5F);
        }
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        if (slot == GLYPH) {
            sound(ModSounds.CASTER_CAST.get(), 1.0F, 1.0F);
            return;
        }
        EnemyEntity ally = this.patient;
        this.patient = null;
        if (ally != null && ally.isAlive() && ally.distanceToSqr(this) <= attack.range() * attack.range() * 1.5) {
            ally.heal((float) (ally.getMaxHealth() * attack.damage()));
            ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0));
            sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.8F);
            ally.playSound(SoundEvents.BEACON_POWER_SELECT, 0.6F, 1.6F);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.AMETHYST_BLOCK_RESONATE;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.AMETHYST_BLOCK_BREAK;
    }

    @Override
    protected SoundEvent stepSound() {
        return SoundEvents.WOOL_STEP;
    }
}
