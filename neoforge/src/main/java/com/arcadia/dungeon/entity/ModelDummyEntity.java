package com.arcadia.dungeon.entity;

import com.arcadia.dungeon.model.ClipHost;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Mannequin de l'Atelier pour un modèle sans entité propre (les coffres : un bloc posé serait gardé avec le monde).
 * Entité inerte : immobile, sans collision ni dégâts, invulnérable, jamais sauvegardée ni téléportée. Elle ne porte
 * que deux données synchronisées, envoyées à leur changement : l'identifiant du modèle à dessiner et l'état de clip
 * forcé. Sans durée de vie donnée (créée hors de {@code model.ModelDummies}), elle se retire d'elle-même.
 */
public final class ModelDummyEntity extends Entity implements ClipHost {

    private static final EntityDataAccessor<String> MODEL =
            SynchedEntityData.defineId(ModelDummyEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> CLIP =
            SynchedEntityData.defineId(ModelDummyEntity.class, EntityDataSerializers.STRING);

    /** Serveur : âge au-delà duquel l'entité se retire ; 0 = posée hors de l'Atelier. */
    private int maxAge;

    public ModelDummyEntity(EntityType<? extends ModelDummyEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        setInvulnerable(true);
        setSilent(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(MODEL, "");
        builder.define(CLIP, "");
    }

    /** Avant l'ajout au monde : modèle dessiné et âge maximal en ticks. */
    public void setup(String model, int maxAge) {
        this.entityData.set(MODEL, model == null ? "" : model);
        this.maxAge = Math.max(1, maxAge);
    }

    /** Identifiant du modèle dessiné (lu par le rendu du client). */
    public String modelId() {
        return this.entityData.get(MODEL);
    }

    @Override
    public String clipModel() {
        return modelId();
    }

    @Override
    public String clipState() {
        return this.entityData.get(CLIP);
    }

    @Override
    public void playState(String state) {
        this.entityData.set(CLIP, state == null ? "" : state);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && (this.maxAge <= 0 || this.tickCount > this.maxAge)) {
            discard();
        }
    }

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
    public boolean canBeCollidedWith() {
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
