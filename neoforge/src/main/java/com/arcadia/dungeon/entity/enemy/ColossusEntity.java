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
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Colosse à vapeur, lent : de loin, il se ramasse, trace sa ligne de charge et fonce droit dessus ; contre un mur il
 * reste sonné (la reprise). De près, il lève les deux poings et frappe le sol (disque autour de lui).
 */
public final class ColossusEntity extends EnemyEntity {

    public static final int CHARGE = 1;
    public static final int STOMP = 2;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:sanctum_colossus",
            70, 9, 10, 0.18, 0.9, 24, List.of(
            new EnemyAttack("charge", 26, 36, 80, 14, 1.1, 1.4),
            new EnemyAttack("stomp", 22, 16, 30, 3.0, 3.2, 1.0)));

    private final Charge charge = new Charge(this, 0.75);

    public ColossusEntity(EntityType<? extends ColossusEntity> type, Level level) {
        super(type, level, DEFAULTS, "charge", "stomp");
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (ready(STOMP, distance)) {
            return STOMP;
        }
        return distance >= 4 && ready(CHARGE, distance) && getSensing().hasLineOfSight(target) ? CHARGE : 0;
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
        } else {
            hitCircle(getX(), getY(), getZ(), attack.radius(), damage(attack), 1.0);
            sound(ModSounds.COLOSSUS_STEP.get(), 1.2F, 0.8F);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 0.4F, 1.4F);
        }
    }

    @Override
    protected void follow(int slot, EnemyAttack attack, int after) {
        if (slot == CHARGE && this.charge.step() == Charge.WALL) {
            sound(SoundEvents.ANVIL_LAND, 1.0F, 0.6F);
            sound(SoundEvents.IRON_GOLEM_DAMAGE, 1.0F, 0.6F);
        }
    }

    @Override
    protected void finish(int slot) {
        this.charge.stop();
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

    /** Course en ligne droite, partagée avec le boss : touche chaque joueur une fois, s'arrête au mur. */
    static final class Charge {
        static final int RUNNING = 0;
        static final int DONE = 1;
        static final int WALL = 2;

        private final EnemyEntity owner;
        private final double speed;
        private float yaw;
        private double length;
        private double travelled;
        private boolean running;
        private float damage;
        private double halfWidth;
        private double knock;
        private int hitMask;

        Charge(EnemyEntity owner, double speed) {
            this.owner = owner;
            this.speed = speed;
        }

        void aim(float yaw, double length) {
            this.yaw = yaw;
            this.length = length;
        }

        void start(float damage, double halfWidth, double knock) {
            this.running = true;
            this.travelled = 0;
            this.damage = damage;
            this.halfWidth = halfWidth;
            this.knock = knock;
            this.hitMask = 0;
        }

        boolean running() {
            return this.running;
        }

        /** Un tick de course. */
        int step() {
            if (!this.running) {
                return DONE;
            }
            float r = this.yaw * Mth.DEG_TO_RAD;
            double dx = -Mth.sin(r) * this.speed;
            double dz = Mth.cos(r) * this.speed;
            this.owner.setYRot(this.yaw);
            this.owner.yBodyRot = this.yaw;
            this.owner.setDeltaMovement(dx, this.owner.getDeltaMovement().y, dz);
            this.travelled += this.speed;
            var players = this.owner.level().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,
                    this.owner.getBoundingBox().inflate(this.halfWidth * 0.5, 0.2, this.halfWidth * 0.5));
            for (int i = 0; i < players.size(); i++) {
                var player = players.get(i);
                int bit = 1 << (Math.floorMod(player.getId(), 31));
                if ((this.hitMask & bit) == 0 && this.owner.canHit(player)) {
                    this.hitMask |= bit;
                    this.owner.hurt(player, this.damage, this.knock, dx, dz);
                }
            }
            if (this.owner.horizontalCollision && this.travelled > this.speed * 2) {
                stop();
                return WALL;
            }
            if (this.travelled >= this.length) {
                stop();
                return DONE;
            }
            return RUNNING;
        }

        void stop() {
            if (this.running) {
                this.running = false;
                this.owner.setDeltaMovement(0, this.owner.getDeltaMovement().y, 0);
            }
        }
    }
}
