package com.arcadia.dungeon.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Familier du Chasseur : bête d'horlogerie qui suit son maître en donjon et mord sa cible. Aucune intelligence
 * propre (hors flottaison) : le serveur la mène depuis {@code skill.Familiars} (suivi, chasse, rappel, bond). Jamais
 * sauvegardée, jamais invocable par commande, sans butin ni expérience ; les joueurs ne la blessent pas.
 * Le client lit l'instant de la dernière morsure et du dernier bond pour les animations.
 */
public final class FamiliarEntity extends PathfinderMob implements com.arcadia.dungeon.model.ClipHost {

    /** Durée de l'animation de morsure et de bond, en ticks. */
    public static final int BITE_TICKS = 8;
    public static final int POUNCE_TICKS = 10;

    private static final EntityDataAccessor<Long> BITE_AT =
            SynchedEntityData.defineId(FamiliarEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> POUNCE_AT =
            SynchedEntityData.defineId(FamiliarEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> RECALLED =
            SynchedEntityData.defineId(FamiliarEntity.class, EntityDataSerializers.BOOLEAN);
    /** État de clip forcé (mannequin de l'Atelier, commande d'essai) ; vide : aucun. */
    private static final EntityDataAccessor<String> CLIP =
            SynchedEntityData.defineId(FamiliarEntity.class, EntityDataSerializers.STRING);

    @Override
    public String clipState() {
        return this.entityData.get(CLIP);
    }

    @Override
    public void playState(String state) {
        this.entityData.set(CLIP, state == null ? "" : state);
    }

    /** Jamais sauvegardé (le type ne s'écrit pas non plus). */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    public FamiliarEntity(EntityType<? extends FamiliarEntity> type, Level level) {
        super(type, level);
        this.xpReward = 0;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 24)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BITE_AT, 0L);
        builder.define(POUNCE_AT, 0L);
        builder.define(RECALLED, false);
        builder.define(CLIP, "");
    }

    // ---------------------------------------------------------------- serveur

    public void bit() {
        this.entityData.set(BITE_AT, level().getGameTime());
        swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    public void pounced() {
        this.entityData.set(POUNCE_AT, level().getGameTime());
    }

    public void recalled(boolean value) {
        this.entityData.set(RECALLED, value);
    }

    public boolean isRecalled() {
        return this.entityData.get(RECALLED);
    }

    // ---------------------------------------------------------------- client (animations)

    /** Âge de la dernière morsure en ticks (grand si aucune). */
    public float biteAge(float partial) {
        long at = this.entityData.get(BITE_AT);
        return at == 0L ? 1000F : level().getGameTime() - at + partial;
    }

    public float pounceAge(float partial) {
        long at = this.entityData.get(POUNCE_AT);
        return at == 0L ? 1000F : level().getGameTime() - at + partial;
    }

    // ---------------------------------------------------------------- allié, éphémère

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Ni le maître ni ses alliés ne blessent le familier ; ni un autre familier.
        if (source.getEntity() instanceof Player || source.getEntity() instanceof FamiliarEntity) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }
}
