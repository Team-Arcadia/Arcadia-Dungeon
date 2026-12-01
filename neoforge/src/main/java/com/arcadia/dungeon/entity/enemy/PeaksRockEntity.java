package com.arcadia.dungeon.entity.enemy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

/**
 * Image d'un rocher en vol : l'entité reste posée sur son point de chute et porte au client le point de départ, la
 * durée du vol et la taille ; le client dessine le rocher sur sa trajectoire (cloche pour un lancer, chute droite pour
 * un éboulement). Aucun dégât (ils viennent de la zone annoncée), aucun déplacement, donc aucun paquet de mouvement ;
 * jamais sauvegardée ni invocable.
 */
public final class PeaksRockEntity extends Entity {

    private static final EntityDataAccessor<Vector3f> FROM =
            SynchedEntityData.defineId(PeaksRockEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> FLIGHT =
            SynchedEntityData.defineId(PeaksRockEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE =
            SynchedEntityData.defineId(PeaksRockEntity.class, EntityDataSerializers.FLOAT);
    /** Ticks d'attente avant la chute (le rocher n'est pas dessiné ; l'ombre au sol grandit déjà). */
    private static final EntityDataAccessor<Integer> HOLD =
            SynchedEntityData.defineId(PeaksRockEntity.class, EntityDataSerializers.INT);
    /** Vrai : une ombre au sol grandit sous le point de chute jusqu'à l'impact (éboulements). */
    private static final EntityDataAccessor<Boolean> SHADOW =
            SynchedEntityData.defineId(PeaksRockEntity.class, EntityDataSerializers.BOOLEAN);

    /** Le rocher disparaît ce délai après l'impact. */
    public static final int REST = 3;

    public PeaksRockEntity(EntityType<? extends PeaksRockEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(FROM, new Vector3f());
        builder.define(FLIGHT, 20);
        builder.define(SIZE, 1F);
        builder.define(HOLD, 0);
        builder.define(SHADOW, false);
    }

    void setup(double fx, double fy, double fz, double x, double y, double z, int flight, float size) {
        moveTo(x, y, z, 0, 0);
        this.entityData.set(FROM, new Vector3f((float) (fx - x), (float) (fy - y), (float) (fz - z)));
        this.entityData.set(FLIGHT, Mth.clamp(flight, 1, HazardEntity.MAX_LIFE));
        this.entityData.set(SIZE, Mth.clamp(size, 0.3F, 4F));
    }

    /** Chute retardée de {@code hold} ticks, avec ombre au sol ({@link PeaksRocks}). */
    void delay(int hold, boolean shadow) {
        this.entityData.set(HOLD, Mth.clamp(hold, 0, HazardEntity.MAX_LIFE));
        this.entityData.set(SHADOW, shadow);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && this.tickCount >= hold() + flight() + REST) {
            discard();
        }
    }

    /** Point de départ, relatif au point de chute. */
    public Vector3f from() {
        return this.entityData.get(FROM);
    }

    public int flight() {
        return this.entityData.get(FLIGHT);
    }

    public int hold() {
        return this.entityData.get(HOLD);
    }

    public boolean shadow() {
        return this.entityData.get(SHADOW);
    }

    public float size() {
        return this.entityData.get(SIZE);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean isPushable() {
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
