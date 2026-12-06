package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Porte-pavois : il protège. Son pavois amortit les coups de face tant qu'il n'est pas en reprise (on le contourne ou
 * on frappe après son geste). Trois gestes :
 * <ul>
 *   <li>poussée : bande devant lui, fort recul ;</li>
 *   <li>fracas : disque autour de lui ;</li>
 *   <li>rempart : il plante son pavois, un cercle ambré marque la zone, et les alliés qui s'y trouvent encaissent
 *   mieux pendant quelques secondes (résistance). L'abattre ou sortir ses alliés du cercle y met fin.</li>
 * </ul>
 */
public final class PeaksBulwarkEntity extends PeaksEntity {

    public static final int SHOVE = 1;
    public static final int QUAKE = 2;
    public static final int WARD = 3;

    /** Part des dégâts de face gardée derrière le pavois. */
    public static final float SHIELD_KEEP = 0.4F;
    /** Durée de la protection donnée par le rempart, en ticks. */
    public static final int WARD_TICKS = 100;
    static final int MAX_WARDED = 8;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:peaks_bulwark",
            40, 5, 10, 0.2, 0.6, 24, List.of(
            new EnemyAttack("shove", 14, 14, 30, 2.6, 1.2, 0.9),
            new EnemyAttack("quake", 20, 16, 90, 3.0, 3.0, 1.2),
            new EnemyAttack("ward", 16, 20, 240, 12, 5.0, 0)));

    public PeaksBulwarkEntity(EntityType<? extends PeaksBulwarkEntity> type, Level level) {
        super(type, level, DEFAULTS, EnemyAttackNames.PEAKS_BULWARK);
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (ready(WARD, distance) && (hurtWithin(60) || distance > 4)) {
            return WARD;
        }
        if (ready(SHOVE, distance)) {
            return SHOVE;
        }
        return ready(QUAKE, distance) ? QUAKE : 0;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        switch (slot) {
            case SHOVE -> {
                warnLine(attack.range(), attack.radius(), attack.windupTicks());
                alert(0.9F);
            }
            case QUAKE -> {
                warnCircle(getX(), getY(), getZ(), attack.radius(), attack.windupTicks(), HazardEntity.DANGER);
                alert(0.7F);
            }
            case WARD -> {
                hazard(getX(), getY(), getZ(), HazardEntity.CIRCLE, HazardEntity.WARD, (float) attack.radius(), 0, 0,
                        attack.windupTicks(), attack.windupTicks() + WARD_TICKS, 0, false);
                sound(ModSounds.PEAKS_SHIELD_WARD.get(), 0.9F, 1.0F);
            }
            default -> {
            }
        }
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        switch (slot) {
            case SHOVE -> {
                hitAhead(attack.range(), attack.radius(), damage(attack), 1.6);
                sound(SoundEvents.SHIELD_BLOCK, 1.0F, 0.6F);
            }
            case QUAKE -> {
                hitCircle(getX(), getY(), getZ(), attack.radius(), damage(attack), 1.0);
                sound(ModSounds.PEAKS_ROCK_IMPACT.get(), 0.9F, 1.1F);
            }
            case WARD -> ward(attack.radius());
            default -> {
            }
        }
    }

    /** Une seule recherche, au moment du geste : les alliés du cercle (et lui) encaissent mieux. */
    private void ward(double radius) {
        List<EnemyEntity> allies = level().getEntitiesOfClass(EnemyEntity.class, getBoundingBox().inflate(radius, 2,
                radius));
        int warded = 0;
        for (int i = 0; i < allies.size() && warded < MAX_WARDED; i++) {
            EnemyEntity ally = allies.get(i);
            if (ally.isAlive() && ally.distanceToSqr(this) <= radius * radius) {
                ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, WARD_TICKS, 1, false, false));
                warded++;
            }
        }
        sound(ModSounds.PEAKS_BANNER_PULSE.get(), 0.8F, 1.2F);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && shielded() && fromFront(source)) {
            sound(SoundEvents.SHIELD_BLOCK, 0.8F, 0.8F);
            return super.hurt(source, amount * SHIELD_KEEP);
        }
        return super.hurt(source, amount);
    }

    /** Vrai tant que le pavois couvre sa face : toujours, sauf pendant la reprise d'un geste. */
    public boolean shielded() {
        int move = move();
        return isAlive() && (move == 0 || moveAge(0) < moveWindup());
    }
}
