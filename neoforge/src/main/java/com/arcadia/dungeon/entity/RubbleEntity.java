package com.arcadia.dungeon.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Prise des gravats d'un éboulement {@code collapse} : une boîte invisible qui enveloppe le tas (un peu plus grande que
 * lui), que les joueurs frappent pour le dégager, même en mode aventure où les blocs ne se cassent pas ; toute attaque
 * ou compétence qui la touche compte. Elle porte aux clients la progression du dégagement (jauge d'ambre au-dessus du
 * tas). Posée et retirée par le mécanisme, jamais sauvegardée ni invocable, sans collision.
 */
public final class RubbleEntity extends Entity {

    /** Gravats en place ; dégagement en cours (les couches tombent). */
    public static final int BLOCKED = 0;
    public static final int CLEARING = 1;

    private static final EntityDataAccessor<Float> SIZE_X =
            SynchedEntityData.defineId(RubbleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SIZE_Z =
            SynchedEntityData.defineId(RubbleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT =
            SynchedEntityData.defineId(RubbleEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> HITS =
            SynchedEntityData.defineId(RubbleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> NEEDED =
            SynchedEntityData.defineId(RubbleEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STATE =
            SynchedEntityData.defineId(RubbleEntity.class, EntityDataSerializers.INT);

    /** Reçoit les coups des joueurs (serveur). */
    @FunctionalInterface
    public interface Owner {
        void struck(ServerPlayer player);
    }

    private Owner owner;

    public RubbleEntity(EntityType<? extends RubbleEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SIZE_X, 1F);
        builder.define(SIZE_Z, 1F);
        builder.define(HEIGHT, 1F);
        builder.define(HITS, 0);
        builder.define(NEEDED, 1);
        builder.define(STATE, BLOCKED);
    }

    /** Avant l'ajout au monde : boîte de {@code sizeX} x {@code height} x {@code sizeZ} centrée sur (x, z), posée en y. */
    public void setup(double x, double y, double z, float sizeX, float sizeZ, float height, int needed, Owner owner) {
        this.owner = owner;
        this.entityData.set(SIZE_X, Mth.clamp(sizeX, 0.5F, 32F));
        this.entityData.set(SIZE_Z, Mth.clamp(sizeZ, 0.5F, 32F));
        this.entityData.set(HEIGHT, Mth.clamp(height, 0.5F, 8F));
        this.entityData.set(NEEDED, Math.max(1, needed));
        moveTo(x, y, z, 0, 0);
        setBoundingBox(makeBoundingBox());
    }

    public void progress(int hits, int state) {
        this.entityData.set(HITS, hits);
        this.entityData.set(STATE, state);
    }

    public int hits() {
        return this.entityData.get(HITS);
    }

    public int needed() {
        return this.entityData.get(NEEDED);
    }

    public int state() {
        return this.entityData.get(STATE);
    }

    public float sizeX() {
        return this.entityData.get(SIZE_X);
    }

    public float sizeZ() {
        return this.entityData.get(SIZE_Z);
    }

    public float height() {
        return this.entityData.get(HEIGHT);
    }

    @Override
    protected AABB makeBoundingBox() {
        if (this.entityData == null) {
            return super.makeBoundingBox();
        }
        // Un peu plus grande que le tas : un clic sur un bloc de gravats touche la prise avant le bloc.
        double hx = sizeX() / 2.0 + 0.06;
        double hz = sizeZ() / 2.0 + 0.06;
        return new AABB(getX() - hx, getY() - 0.02, getZ() - hz, getX() + hx, getY() + height() + 0.06, getZ() + hz);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIZE_X.equals(key) || SIZE_Z.equals(key) || HEIGHT.equals(key)) {
            setBoundingBox(makeBoundingBox());
        }
    }

    @Override
    public void setPos(double x, double y, double z) {
        super.setPos(x, y, z);
        if (this.entityData != null) {
            setBoundingBox(makeBoundingBox());
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || isInvulnerableTo(source)) {
            return false;
        }
        if (this.owner != null && source.getEntity() instanceof ServerPlayer player) {
            this.owner.struck(player);
            return true;
        }
        return false;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved() && state() == BLOCKED;
    }

    @Override
    public boolean isAttackable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
