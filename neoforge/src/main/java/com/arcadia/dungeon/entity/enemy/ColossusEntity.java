package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Colosse à vapeur, lent. Quatre gestes, chacun annoncé au sol avant de toucher :
 * <ul>
 *   <li>charge (de loin) : il se ramasse, trace sa ligne et fonce ; contre un mur il reste sonné (la reprise) ;</li>
 *   <li>onde (de loin, charge pas prête) : poings au sol, une file de cercles qui éclatent l'un après l'autre vers la
 *   cible ;</li>
 *   <li>coup au sol (de près) : les deux poings levés, disque autour de lui ;</li>
 *   <li>saisie (de près, coup au sol en recharge) : bras tendus sur une bande courte ; qui y reste est saisi, serré,
 *   puis projeté au loin.</li>
 * </ul>
 */
public final class ColossusEntity extends EnemyEntity {

    public static final int CHARGE = 1;
    public static final int STOMP = 2;
    public static final int WAVE = 3;
    public static final int GRAB = 4;
    /** Onde : cercles le long de la ligne, écart entre deux, délai entre deux éclats. */
    public static final int WAVE_RINGS = 5;
    public static final double WAVE_GAP = 2.2;
    public static final int WAVE_DELAY = 3;
    /** Saisie : durée de la prise avant la projection. */
    public static final int GRAB_HOLD = 12;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:sanctum_colossus",
            70, 9, 10, 0.18, 0.9, 24, List.of(
            new EnemyAttack("charge", 26, 36, 80, 14, 1.1, 1.4),
            new EnemyAttack("stomp", 22, 16, 30, 3.0, 3.2, 1.0),
            new EnemyAttack("wave", 24, 22, 90, 12, 1.4, 0.9),
            new EnemyAttack("grab", 18, 26, 140, 2.8, 1.0, 1.1)));

    private final EnemyCharge charge = new EnemyCharge(this, 0.75);
    private Player held;

    public ColossusEntity(EntityType<? extends ColossusEntity> type, Level level) {
        super(type, level, DEFAULTS, "charge", "stomp", "wave", "grab");
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (ready(STOMP, distance)) {
            return STOMP;
        }
        if (ready(GRAB, distance)) {
            return GRAB;
        }
        if (distance < 4 || !getSensing().hasLineOfSight(target)) {
            return 0;
        }
        if (ready(CHARGE, distance)) {
            return CHARGE;
        }
        return ready(WAVE, distance) ? WAVE : 0;
    }

    @Override
    protected boolean movesDuring(int slot) {
        return slot == CHARGE;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        if (slot == CHARGE) {
            float length = (float) Math.min(attack.range(), aimDistance() + 3);
            this.charge.aim(getYRot(), length);
            hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.DANGER, (float) attack.radius(), length,
                    getYRot(), attack.windupTicks(), attack.windupTicks() + 6, 0, false);
            sound(ModSounds.COLOSSUS_CHARGE.get(), 1.0F, 1.0F);
            sound(SoundEvents.PISTON_CONTRACT, 1.0F, 0.6F);
        } else if (slot == WAVE) {
            float yaw = getYRot() * Mth.DEG_TO_RAD;
            for (int i = 0; i < WAVE_RINGS; i++) {
                double d = WAVE_GAP * (i + 1);
                int warn = attack.windupTicks() + i * WAVE_DELAY;
                hazard(getX() - Mth.sin(yaw) * d, getY(), getZ() + Mth.cos(yaw) * d, HazardEntity.CIRCLE,
                        HazardEntity.DANGER, (float) attack.radius(), 0, getYRot(), warn, warn + 4, damage(attack), false);
            }
            sound(ModSounds.TELEGRAPH.get(), 0.8F, 0.6F);
            sound(SoundEvents.PISTON_CONTRACT, 1.0F, 0.4F);
        } else if (slot == GRAB) {
            hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.DANGER, (float) attack.radius(),
                    (float) attack.range(), getYRot(), attack.windupTicks(), attack.windupTicks() + 4, 0, false);
            sound(ModSounds.TELEGRAPH.get(), 0.8F, 0.8F);
            sound(SoundEvents.CHAIN_PLACE, 1.0F, 0.5F);
        } else {
            hazard(getX(), getY(), getZ(), HazardEntity.CIRCLE, HazardEntity.DANGER, (float) attack.radius(), 0,
                    getYRot(), attack.windupTicks(), attack.windupTicks() + 4, 0, false);
            sound(ModSounds.TELEGRAPH.get(), 0.8F, 0.7F);
            sound(SoundEvents.PISTON_EXTEND, 0.8F, 0.5F);
        }
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        if (slot == CHARGE) {
            this.charge.start(damage(attack), attack.radius(), 1.4);
            sound(ModSounds.COLOSSUS_STEP.get(), 1.5F, 1.0F);
        } else if (slot == WAVE) {
            sound(ModSounds.COLOSSUS_STEP.get(), 1.5F, 0.6F);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 0.5F, 1.2F);
        } else if (slot == GRAB) {
            this.held = seize(attack);
            if (this.held != null) {
                hurt(this.held, damage(attack) * 0.3F, 0, 0, 0);
                sound(SoundEvents.CHAIN_BREAK, 1.0F, 0.6F);
            }
            sound(SoundEvents.PISTON_EXTEND, 1.0F, 0.6F);
        } else {
            hitCircle(getX(), getY(), getZ(), attack.radius(), damage(attack), 1.0);
            sound(ModSounds.COLOSSUS_STEP.get(), 1.2F, 0.8F);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 0.4F, 1.4F);
        }
    }

    @Override
    protected void follow(int slot, EnemyAttack attack, int after) {
        if (slot == CHARGE && this.charge.step() == EnemyCharge.WALL) {
            sound(SoundEvents.ANVIL_LAND, 1.0F, 0.6F);
            sound(SoundEvents.IRON_GOLEM_DAMAGE, 1.0F, 0.6F);
        } else if (slot == WAVE && after % WAVE_DELAY == 0 && after < WAVE_RINGS * WAVE_DELAY) {
            sound(SoundEvents.GENERIC_EXPLODE.value(), 0.3F, 1.5F);
        } else if (slot == GRAB && this.held != null) {
            hold(attack, after);
        }
    }

    /** Saisie : le joueur tenu devant ses poings, puis projeté droit devant. */
    private void hold(EnemyAttack attack, int after) {
        Player player = this.held;
        if (!player.isAlive() || !canHit(player)) {
            this.held = null;
            return;
        }
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw);
        double fz = Mth.cos(yaw);
        if (after < GRAB_HOLD) {
            player.teleportTo(getX() + fx * 1.7, getY() + 1.2, getZ() + fz * 1.7);
            player.setDeltaMovement(0, 0, 0);
            player.hurtMarked = true;
            return;
        }
        this.held = null;
        if (player.hurt(damageSources().mobAttack(this), damage(attack))) {
            player.setDeltaMovement(fx * 1.8, 0.75, fz * 1.8);
            player.hurtMarked = true;
        }
        sound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.6F);
        sound(SoundEvents.PISTON_EXTEND, 1.2F, 0.4F);
    }

    /** Premier joueur que le colosse peut frapper dans la bande de saisie. */
    private Player seize(EnemyAttack attack) {
        double fx = -Mth.sin(getYRot() * Mth.DEG_TO_RAD);
        double fz = Mth.cos(getYRot() * Mth.DEG_TO_RAD);
        double reach = attack.range() + attack.radius();
        Player best = null;
        double bestAlong = Double.MAX_VALUE;
        for (Player player : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(reach, 1, reach))) {
            double dx = player.getX() - getX();
            double dz = player.getZ() - getZ();
            double along = dx * fx + dz * fz;
            double side = Math.abs(dx * fz - dz * fx);
            if (along >= -0.5 && along <= attack.range() + player.getBbWidth() / 2
                    && side <= attack.radius() + player.getBbWidth() / 2 && along < bestAlong && canHit(player)) {
                best = player;
                bestAlong = along;
            }
        }
        return best;
    }

    /** Joueur tenu par la saisie en cours, ou {@code null} (tests). */
    public Player held() {
        return this.held;
    }

    @Override
    protected void finish(int slot) {
        this.charge.stop();
        this.held = null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_DAMAGE;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.6F + (this.random.nextFloat() - 0.5F) * 0.1F;
    }

    @Override
    protected SoundEvent stepSound() {
        return SoundEvents.IRON_GOLEM_STEP;
    }

    @Override
    protected float stepVolume() {
        return 1.0F;
    }

    @Override
    protected int deathTicks() {
        return 28;
    }
}
