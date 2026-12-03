package com.arcadia.dungeon.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Tourelle de l'Ingénieur : entité non vivante, immobile, sans collision, invulnérable, jamais sauvegardée
 * ni téléportée. Le serveur ({@code skill.Turrets}) la pose, choisit ses cibles et tire ; l'entité ne fait que
 * porter l'état visible : visée (lacet, tangage), compteur de tirs, instant de pose et de repli.
 * Sans propriétaire (créée hors de la compétence, âge maximal dépassé), elle se retire d'elle-même.
 * Les champs « client » ne servent qu'au rendu ; aucune classe client n'est référencée ici.
 */
public final class TurretEntity extends Entity implements com.arcadia.dungeon.model.ClipHost {

    /** Déploiement à l'apparition et repli final, en ticks. */
    public static final int DEPLOY_TICKS = 10;
    public static final int FOLD_TICKS = 10;
    /** Hauteur de l'axe de visée au-dessus des pieds (égale à {@code TurretGeometry.PIVOT_HEIGHT}). */
    public static final float PIVOT_HEIGHT = 1.0F;

    private static final EntityDataAccessor<Float> AIM_YAW =
            SynchedEntityData.defineId(TurretEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> AIM_PITCH =
            SynchedEntityData.defineId(TurretEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> SHOTS =
            SynchedEntityData.defineId(TurretEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> BORN =
            SynchedEntityData.defineId(TurretEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> FOLD_AT =
            SynchedEntityData.defineId(TurretEntity.class, EntityDataSerializers.LONG);
    /** État de clip forcé (mannequin de l'Atelier, commande d'essai) ; vide : aucun. */
    private static final EntityDataAccessor<String> CLIP =
            SynchedEntityData.defineId(TurretEntity.class, EntityDataSerializers.STRING);

    @Override
    public String clipState() {
        return this.entityData.get(CLIP);
    }

    @Override
    public void playState(String state) {
        this.entityData.set(CLIP, state == null ? "" : state);
    }

    /** Serveur : âge au-delà duquel l'entité se retire ; 0 = aucun propriétaire. */
    private int maxAge;

    // Client : tête lissée vers la visée reçue, instant du dernier tir.
    private float headYaw;
    private float headYawO;
    private float headPitch;
    private float headPitchO;
    private long shotAt = Long.MIN_VALUE / 2;
    private boolean aimed;

    public TurretEntity(EntityType<? extends TurretEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(AIM_YAW, 0F);
        builder.define(AIM_PITCH, 0F);
        builder.define(SHOTS, 0);
        builder.define(BORN, 0L);
        builder.define(FOLD_AT, 0L);
        builder.define(CLIP, "");
    }

    // ---------------------------------------------------------------- serveur

    /** Avant l'ajout au monde : orientation, instant de pose, âge maximal. */
    public void setup(float yaw, long gameTime, int maxAge) {
        setYRot(yaw);
        this.yRotO = yaw;
        this.entityData.set(AIM_YAW, yaw);
        this.entityData.set(BORN, gameTime);
        this.maxAge = Math.max(1, maxAge);
        this.headYaw = this.headYawO = yaw;
    }

    /** Oriente la tête vers un point. Sans allocation. */
    public void aimAt(double x, double y, double z) {
        double dx = x - getX();
        double dy = y - (getY() + PIVOT_HEIGHT);
        double dz = z - getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 1.0E-4 && Math.abs(dy) < 1.0E-4) {
            return;
        }
        this.entityData.set(AIM_YAW, (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90F);
        this.entityData.set(AIM_PITCH, Mth.clamp((float) (-(Mth.atan2(dy, flat) * Mth.RAD_TO_DEG)), -60F, 60F));
    }

    /** Un tir : recul et éclat de bouche chez les clients. */
    public void fired() {
        this.entityData.set(SHOTS, this.entityData.get(SHOTS) + 1);
    }

    /** Début du repli (fin de durée). */
    public void fold(long gameTime) {
        if (this.entityData.get(FOLD_AT) == 0L) {
            this.entityData.set(FOLD_AT, Math.max(1L, gameTime));
        }
    }

    public boolean folding() {
        return this.entityData.get(FOLD_AT) != 0L;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (this.maxAge <= 0 || this.tickCount > this.maxAge) {
                discard();
            }
            return;
        }
        if (!this.aimed) {
            // Première image : la tête part de la visée reçue, pas d'un balayage depuis 0.
            this.aimed = true;
            this.headYaw = this.entityData.get(AIM_YAW);
            this.headPitch = this.entityData.get(AIM_PITCH);
        }
        this.headYawO = this.headYaw;
        this.headPitchO = this.headPitch;
        this.headYaw = Mth.approachDegrees(this.headYaw, this.entityData.get(AIM_YAW), 20F);
        this.headPitch = Mth.approach(this.headPitch, this.entityData.get(AIM_PITCH), 12F);
    }

    // ---------------------------------------------------------------- client (rendu)

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == SHOTS && level().isClientSide && level().getGameTime() - this.shotAt > 3) {
            this.shotAt = level().getGameTime();
        }
    }

    /** Effet de tir reçu : le recul part avec l'éclair (le compteur synchronisé arrive un tick plus tard). */
    public void markShot() {
        this.shotAt = level().getGameTime();
    }

    public float headYaw(float partial) {
        return Mth.rotLerp(partial, this.headYawO, this.headYaw);
    }

    public float headPitch(float partial) {
        return Mth.lerp(partial, this.headPitchO, this.headPitch);
    }

    /** Ticks depuis le dernier tir. */
    public float shotAge(float partial) {
        return level().getGameTime() - this.shotAt + partial;
    }

    /** Déploiement, de 0 à 1. */
    public float deploy(float partial) {
        long born = this.entityData.get(BORN);
        float age = born == 0L ? this.tickCount + partial : level().getGameTime() - born + partial;
        return Mth.clamp(age / DEPLOY_TICKS, 0F, 1F);
    }

    /** Repli, de 0 (déployée) à 1 (repliée). */
    public float folded(float partial) {
        long at = this.entityData.get(FOLD_AT);
        return at == 0L ? 0F : Mth.clamp((level().getGameTime() - at + partial) / FOLD_TICKS, 0F, 1F);
    }

    // ---------------------------------------------------------------- inerte et éphémère

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        return true;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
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
