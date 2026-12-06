package com.arcadia.dungeon.sanctuary;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Personnage du lieu central : immobile, invulnérable (sauf {@code /kill}), jamais poussé ni emmené, gardé avec le
 * monde. Il suit du regard les joueurs proches ; un clic droit passe par {@link SanctuaryService#interact}, qui ouvre
 * l'écran de son rôle chez le joueur. Le salut (événement d'entité) ne sert qu'à l'animation.
 */
public final class SanctuaryNpc extends PathfinderMob implements com.arcadia.dungeon.model.ClipHost {

    /** Événement d'entité : le personnage salue (animation cliente). */
    public static final byte GREET = 64;
    /** Couleurs des noms : or des donjons, patine des classes, laiton du marchand. */
    private static final int[] COLORS = {0xF2B544, 0x7FD8C8, 0xE3A25E};

    private static final net.minecraft.network.syncher.EntityDataAccessor<String> MODEL =
            net.minecraft.network.syncher.SynchedEntityData.defineId(SanctuaryNpc.class,
                    net.minecraft.network.syncher.EntityDataSerializers.STRING);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Float> BOX_W =
            net.minecraft.network.syncher.SynchedEntityData.defineId(SanctuaryNpc.class,
                    net.minecraft.network.syncher.EntityDataSerializers.FLOAT);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Float> BOX_H =
            net.minecraft.network.syncher.SynchedEntityData.defineId(SanctuaryNpc.class,
                    net.minecraft.network.syncher.EntityDataSerializers.FLOAT);
    /** État de clip forcé (mannequin de l'Atelier, commande d'essai) ; vide : aucun. */
    private static final net.minecraft.network.syncher.EntityDataAccessor<String> CLIP =
            net.minecraft.network.syncher.SynchedEntityData.defineId(SanctuaryNpc.class,
                    net.minecraft.network.syncher.EntityDataSerializers.STRING);
    /** Compteur de relance de l'état de clip forcé : il monte à chaque {@link #playState}. */
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> CLIP_SEQ =
            net.minecraft.network.syncher.SynchedEntityData.defineId(SanctuaryNpc.class,
                    net.minecraft.network.syncher.EntityDataSerializers.INT);
    /** Révision des allures appliquée à ce personnage (serveur). */
    private int looksSeen;
    /** Mannequin de l'Atelier : jamais sauvegardé, sans dialogue ni allure du rôle. Champ transitoire. */
    private boolean dummy;

    public void dummy(boolean value) {
        this.dummy = value;
    }

    public boolean isDummy() {
        return this.dummy;
    }

    /** Habille le personnage d'un autre modèle (vide : celui de son rôle) ; un mannequin le garde. */
    public void dress(String model) {
        this.entityData.set(MODEL, model == null ? "" : model);
    }

    @Override
    public String clipState() {
        return this.entityData.get(CLIP);
    }

    @Override
    public void playState(String state) {
        this.entityData.set(CLIP, state == null ? "" : state);
        this.entityData.set(CLIP_SEQ, this.entityData.get(CLIP_SEQ) + 1);
    }

    @Override
    public String clipModel() {
        return modelId();
    }

    @Override
    public int clipSeq() {
        return this.entityData.get(CLIP_SEQ);
    }

    @Override
    public boolean shouldBeSaved() {
        return !this.dummy && super.shouldBeSaved();
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MODEL, "");
        builder.define(BOX_W, 0F);
        builder.define(BOX_H, 0F);
        builder.define(CLIP, "");
        builder.define(CLIP_SEQ, 0);
    }

    /** Modèle de l'Atelier qui l'habille ; vide : celui de son rôle. Lu par le rendu du client. */
    public String modelId() {
        return this.entityData.get(MODEL);
    }

    /** Boîte de collision réglée (blocs) ; 0 : celle du type. Synchronisée : client et serveur ont la même. */
    public float boxWidth() {
        return this.entityData.get(BOX_W);
    }

    public float boxHeight() {
        return this.entityData.get(BOX_H);
    }

    /** Corps réglé avec un modèle personnalisé : échelle (attribut du jeu) et boîte de collision. */
    public void shape(com.arcadia.dungeon.core.model.BodyShape body) {
        this.entityData.set(BOX_W, (float) body.width());
        this.entityData.set(BOX_H, (float) body.height());
        net.minecraft.world.entity.ai.attributes.AttributeInstance scale =
                getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
        if (scale != null && scale.getBaseValue() != body.scale()) {
            scale.setBaseValue(body.scale());
        }
        refreshDimensions();
    }

    @Override
    protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        net.minecraft.world.entity.EntityDimensions own = super.getDefaultDimensions(pose);
        float w = boxWidth(), h = boxHeight();
        if (w <= 0 && h <= 0) {
            return own;
        }
        float width = w > 0 ? w : own.width(), height = h > 0 ? h : own.height();
        return net.minecraft.world.entity.EntityDimensions.scalable(width, height)
                .withEyeHeight(own.eyeHeight() * height / own.height());
    }

    @Override
    public void onSyncedDataUpdated(net.minecraft.network.syncher.EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (BOX_W.equals(key) || BOX_H.equals(key)) {
            refreshDimensions();
        }
    }

    private final NpcRole role;
    /** Pose du lieu central qui l'a mis là ; 0 : posé à la main (jamais retiré d'office). */
    private long stamp;
    /** Âge du dernier salut (client), très ancien sinon. */
    private int greetedAt = -10_000;

    public SanctuaryNpc(EntityType<? extends SanctuaryNpc> type, Level level, NpcRole role) {
        super(type, level);
        this.role = role;
        setInvulnerable(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.FOLLOW_RANGE, 12);
    }

    public NpcRole role() {
        return role;
    }

    /** Pose qui l'a mis là, 0 s'il a été posé à la main. */
    public long stamp() {
        return stamp;
    }

    void placedBy(long value) {
        stamp = value;
    }

    /** Un personnage d'une pose remplacée se retire (vérifié une fois par seconde, serveur). */
    @Override
    public void aiStep() {
        super.aiStep();
        // Allure réglée par le staff : appliquée quand le registre a changé (une comparaison d'entiers sinon).
        if (!level().isClientSide && !dummy && looksSeen != NpcLooks.revision()) {
            looksSeen = NpcLooks.revision();
            com.arcadia.dungeon.core.sanctuary.NpcLook look = NpcLooks.get(role);
            this.entityData.set(MODEL, look.model());
            shape(look.body());
        }
        if (!level().isClientSide && tickCount % 20 == 0
                && getPersistentData().getBoolean(com.arcadia.dungeon.entity.enemy.EnemyBook.TEST_TAG)) {
            // Marque des entités d'essai : toujours un mannequin (même recréé par un changement de dimension, qui
            // perd le champ transitoire), et retiré s'il n'est plus suivi par l'Atelier.
            dummy = true;
            if (!com.arcadia.dungeon.model.ModelSetup.dummies().isDummy(getUUID())) {
                discard();
                return;
            }
        }
        if (stamp != 0 && !level().isClientSide && tickCount % 20 == 0 && getServer() != null
                && SanctuaryStore.get(getServer()).stamp() != stamp) {
            discard();
        }
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("sanctuary_stamp", stamp);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        stamp = tag.getLong("sanctuary_stamp");
        if (getPersistentData().getBoolean(com.arcadia.dungeon.entity.enemy.EnemyBook.TEST_TAG)) {
            // Mannequin relu (copie d'un changement de dimension) : jamais un vrai personnage sauvegardé.
            dummy = true;
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8F, 1F));
        goalSelector.addGoal(2, new RandomLookAroundGoal(this));
    }

    /** Le corps garde l'orientation de sa place ; seule la tête suit. */
    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {}
        };
    }

    @Override
    public int getMaxHeadYRot() {
        return 60;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || dummy) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide && player instanceof ServerPlayer server
                && ArcadiaDungeon.sanctuary().interact(server, this)) {
            level().broadcastEntityEvent(this, GREET);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == GREET) {
            greetedAt = tickCount;
        } else {
            super.handleEntityEvent(id);
        }
    }

    /** Ticks depuis le dernier salut (client). */
    public float greetAge(float partial) {
        return tickCount - greetedAt + partial;
    }

    @Override
    public Component getDisplayName() {
        return super.getDisplayName().copy().withColor(COLORS[role.ordinal()]);
    }

    @Override
    public boolean shouldShowName() {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurt(source, amount);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {}

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }
}
