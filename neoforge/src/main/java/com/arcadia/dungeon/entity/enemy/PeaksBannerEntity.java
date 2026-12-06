package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Bannière plantée par le capitaine : elle ne bouge pas, ne frappe pas, et galvanise. Toutes les
 * {@code pulse.cooldown_ticks}, les ennemis dans son rayon ({@code pulse.radius}) reçoivent force et résistance pour
 * un peu plus longtemps que l'intervalle : tant qu'elle est debout, ils frappent plus fort et encaissent mieux.
 * Objectif secondaire : l'abattre (seuls les joueurs l'entament). Elle tombe aussi quand son capitaine disparaît.
 * Une recherche d'entités par battement, jamais par tick.
 */
public final class PeaksBannerEntity extends PeaksEntity {

    public static final int PULSE = 1;
    static final int MAX_RALLIED = 12;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:peaks_banner",
            30, 0, 0, 0.05, 1.0, 4, List.of(
            new EnemyAttack("pulse", 10, 1, 40, 12, 9.0, 0)));

    private PeaksCaptainEntity captain;
    private int timer = 10;
    private int pulses;

    public PeaksBannerEntity(EntityType<? extends PeaksBannerEntity> type, Level level) {
        super(type, level, DEFAULTS, EnemyAttackNames.PEAKS_BANNER);
        setPersistenceRequired();
    }

    void captain(PeaksCaptainEntity captain) {
        this.captain = captain;
    }

    @Override
    protected void registerGoals() {
        // Ni déplacement ni cible : c'est un objet du combat.
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        return 0;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {}

    @Override
    protected void strike(int slot, EnemyAttack attack) {}

    @Override
    protected void serverTick() {
        if (this.captain != null && (this.captain.isRemoved() || this.captain.isDeadOrDying())) {
            fall();
            return;
        }
        if (--this.timer > 0) {
            return;
        }
        EnemyAttack pulse = attack(PULSE);
        this.timer = Math.max(20, pulse.cooldownTicks());
        if (pulse.enabled()) {
            pulse(pulse.radius(), this.timer + 20);
        }
    }

    private void pulse(double radius, int ticks) {
        List<EnemyEntity> allies = level().getEntitiesOfClass(EnemyEntity.class, getBoundingBox().inflate(radius, 3,
                radius));
        int rallied = 0;
        for (int i = 0; i < allies.size() && rallied < MAX_RALLIED; i++) {
            EnemyEntity ally = allies.get(i);
            if (ally != this && ally.isAlive() && ally.distanceToSqr(this) <= radius * radius) {
                ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ticks, 0, false, false));
                ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ticks, 0, false, false));
                rallied++;
            }
        }
        this.pulses++;
        hazard(getX(), getY(), getZ(), HazardEntity.CIRCLE, HazardEntity.WARD, (float) radius, 0, 0, 10, 14, 0, false);
        sound(ModSounds.PEAKS_BANNER_PULSE.get(), 0.7F, 1.0F);
    }

    /** Battements émis jusqu'ici (tests). */
    public int pulses() {
        return this.pulses;
    }

    /** La bannière tombe sans avoir été abattue (capitaine disparu, fin du combat). */
    void fall() {
        if (!isRemoved()) {
            sound(ModSounds.PEAKS_BANNER_BREAK.get(), 0.8F, 1.0F);
            discard();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Seuls les joueurs l'entament (et les retraits du jeu : vide, /kill).
        if (!(source.getEntity() instanceof Player) && !source.is(DamageTypes.GENERIC_KILL)
                && !source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide && this.captain != null) {
            this.captain.bannerDown(this);
        }
    }

    @Override
    public void travel(Vec3 input) {
        super.travel(Vec3.ZERO);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(net.minecraft.world.entity.Entity other) {}

    @Override
    public void knockback(double strength, double x, double z) {}

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WOOL_BREAK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.PEAKS_BANNER_BREAK.get();
    }

    @Override
    protected int deathTicks() {
        return 24;
    }
}
