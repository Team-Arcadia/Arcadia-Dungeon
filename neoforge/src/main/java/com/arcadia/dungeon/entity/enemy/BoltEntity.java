package com.arcadia.dungeon.entity.enemy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Trait d'un ennemi (carreau du tireur, braise du boss, orbe guidé de l'arcaniste) : vol sans gravité, droit ou
 * infléchi vers sa cible d'un angle borné par tick (on le sème en se déplaçant), touche le premier joueur que son
 * lanceur peut frapper, s'éteint contre un bloc ou au bout de {@value #MAX_AGE} ticks ({@value #SEEKER_AGE} pour l'orbe
 * guidé). Jamais sauvegardé ni invocable ; le client le dessine avec le moteur d'effets.
 */
public final class BoltEntity extends Projectile {

    public static final int COPPER = 0;
    public static final int FLAME = 1;
    public static final int ARCANE = 2;
    public static final int MAX_AGE = 60;
    public static final int SEEKER_AGE = 80;

    private static final EntityDataAccessor<Byte> STYLE =
            SynchedEntityData.defineId(BoltEntity.class, EntityDataSerializers.BYTE);

    private float damage;
    private Entity seek;
    private double turn;

    public BoltEntity(EntityType<? extends BoltEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STYLE, (byte) COPPER);
    }

    void setup(EnemyEntity owner, double x, double y, double z, double tx, double ty, double tz, double speed,
               float damage, int style) {
        setOwner(owner);
        this.damage = damage;
        this.entityData.set(STYLE, (byte) (style == FLAME || style == ARCANE ? style : COPPER));
        setPos(x, y, z);
        Vec3 direction = new Vec3(tx - x, ty - y, tz - z);
        if (direction.lengthSqr() < 1e-6) {
            direction = Vec3.directionFromRotation(0, owner.getYRot());
        }
        setDeltaMovement(direction.normalize().scale(speed));
        Vec3 m = getDeltaMovement();
        setYRot((float) (Math.atan2(m.x, m.z) * 57.29577951308232));
        setXRot((float) (Math.atan2(m.y, m.horizontalDistance()) * 57.29577951308232));
        this.yRotO = getYRot();
        this.xRotO = getXRot();
    }

    /** Infléchit le vol vers {@code target} de {@code turn} au plus par tick (part de la vitesse). */
    void seek(Entity target, double turn) {
        this.seek = target;
        this.turn = turn;
    }

    public int style() {
        return this.entityData.get(STYLE);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) {
                onHit(hit);
                if (isRemoved()) {
                    return;
                }
            }
            if (this.tickCount > (this.seek != null ? SEEKER_AGE : MAX_AGE)) {
                discard();
                return;
            }
            steer();
        }
        Vec3 m = getDeltaMovement();
        setPos(getX() + m.x, getY() + m.y, getZ() + m.z);
    }

    private void steer() {
        if (this.seek == null) {
            return;
        }
        if (!this.seek.isAlive() || this.seek.level() != level()) {
            this.seek = null;
            return;
        }
        Vec3 m = getDeltaMovement();
        double speed = m.length();
        double tx = this.seek.getX() - getX();
        double ty = this.seek.getY() + this.seek.getBbHeight() * 0.55 - getY();
        double tz = this.seek.getZ() - getZ();
        double length = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (length < 1e-3 || speed < 1e-4) {
            return;
        }
        double k = this.turn * speed / length;
        Vec3 next = new Vec3(m.x + tx * k, m.y + ty * k, m.z + tz * k).normalize().scale(speed);
        setDeltaMovement(next);
        this.hurtMarked = true;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return target instanceof Player player && super.canHitEntity(target)
                && (getOwner() instanceof EnemyEntity owner ? owner.canHit(player)
                : player.isAlive() && !player.isSpectator() && !player.isCreative());
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity owner = getOwner();
        result.getEntity().hurt(damageSources().mobProjectile(this,
                owner instanceof EnemyEntity enemy ? enemy : null), this.damage);
        playSound(SoundEvents.CHAIN_BREAK, 0.6F, 1.4F);
        discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        playSound(SoundEvents.COPPER_HIT, 0.8F, 0.8F);
        discard();
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
