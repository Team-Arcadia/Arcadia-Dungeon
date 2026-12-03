package com.arcadia.dungeon.entity;

import com.arcadia.dungeon.core.trap.TrapGeometry;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.core.trap.TrapTrigger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

/**
 * Noyau d'un piège {@code trap} : porte le modèle du mécanisme et l'état du piège (repos, télégraphe, coup,
 * recharge, désarmé) synchronisé vers les clients, qui en tirent tout le dessin. Le serveur seul le pose et
 * le retire (fin de partie, fin d'essai) ; jamais sauvegardé, jamais invocable. Frappé par un joueur, il prévient
 * son piège (désarmement). Ne pousse ni ne bloque personne.
 */
public final class TrapCoreEntity extends Entity implements com.arcadia.dungeon.model.ClipHost {

    public static final int ARMING = 0;
    public static final int IDLE = 1;
    public static final int TELEGRAPH = 2;
    public static final int ACTIVE = 3;
    public static final int COOLDOWN = 4;
    public static final int SPENT = 5;
    public static final int DISARMED = 6;

    /** Type, déclencheur, direction, longueur et taille de zone, figés à la pose. */
    private static final EntityDataAccessor<Integer> INFO =
            SynchedEntityData.defineId(TrapCoreEntity.class, EntityDataSerializers.INT);
    /** État (3 bits) et coups de désarmement reçus (2 bits). */
    private static final EntityDataAccessor<Integer> STATE =
            SynchedEntityData.defineId(TrapCoreEntity.class, EntityDataSerializers.INT);
    /** Tick du monde où l'état a commencé, et durée prévue de l'état (télégraphe, coup). */
    private static final EntityDataAccessor<Integer> SINCE =
            SynchedEntityData.defineId(TrapCoreEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SPAN =
            SynchedEntityData.defineId(TrapCoreEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(TrapCoreEntity.class, EntityDataSerializers.FLOAT);
    /** Point visé (tourelle), mis à jour à chaque visée. */
    private static final EntityDataAccessor<Vector3f> AIM =
            SynchedEntityData.defineId(TrapCoreEntity.class, EntityDataSerializers.VECTOR3);
    /** État de clip forcé (mannequin de l'Atelier, commande d'essai) ; vide : aucun. */
    private static final EntityDataAccessor<String> CLIP =
            SynchedEntityData.defineId(TrapCoreEntity.class, EntityDataSerializers.STRING);

    @Override
    public String clipState() {
        return this.entityData.get(CLIP);
    }

    @Override
    public void playState(String state) {
        this.entityData.set(CLIP, state == null ? "" : state);
    }

    /** Prévenu quand un joueur frappe le noyau (serveur). */
    @FunctionalInterface
    public interface Owner {
        void struck(ServerPlayer player);
    }

    private Owner owner;
    private TrapGeometry geometry;
    private int geometryInfo = -1;
    private float geometryRadius;
    /** Drapeau libre du client (déjà suivi par le dessin des pièges). */
    public boolean tracked;

    public TrapCoreEntity(EntityType<? extends TrapCoreEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** Pose côté serveur. {@code facing} : 0 nord, 1 est, 2 sud, 3 ouest. */
    public void setup(TrapKind kind, TrapTrigger trigger, int facing, int length, int sizeX, int sizeZ, float radius,
                      Owner owner) {
        int info = kind.ordinal() & 15 | (trigger.ordinal() & 7) << 4 | (facing & 3) << 7 | (clamp(length) << 9)
                | clamp(sizeX) << 14 | clamp(sizeZ) << 19;
        this.entityData.set(INFO, info);
        this.entityData.set(RADIUS, radius);
        this.owner = owner;
    }

    private static int clamp(int v) {
        return Math.max(1, Math.min(31, v));
    }

    /** Change l'état (serveur) ; {@code span} : durée prévue en ticks (0 si sans fin). */
    public void state(int state, int span) {
        this.entityData.set(STATE, state & 7 | hits() << 3);
        this.entityData.set(SINCE, (int) level().getGameTime());
        this.entityData.set(SPAN, span);
    }

    public void hits(int hits) {
        this.entityData.set(STATE, state() | Math.min(3, hits) << 3);
    }

    public void aim(double x, double y, double z) {
        this.entityData.set(AIM, new Vector3f((float) x, (float) y, (float) z));
    }

    // ---------------------------------------------------------------- lecture (client et serveur)

    public TrapKind kind() {
        return TrapKind.byIndex(info() & 15);
    }

    public TrapTrigger trigger() {
        return TrapTrigger.byIndex(info() >> 4 & 7);
    }

    /** 0 nord, 1 est, 2 sud, 3 ouest. */
    public int facing() {
        return info() >> 7 & 3;
    }

    public int length() {
        return info() >> 9 & 31;
    }

    public int state() {
        return this.entityData.get(STATE) & 7;
    }

    public int hits() {
        return this.entityData.get(STATE) >> 3 & 3;
    }

    /** Ticks depuis le début de l'état, avec la fraction d'image. */
    public float stateAge(float partial) {
        return (float) (level().getGameTime() - (this.entityData.get(SINCE) & 0xFFFFFFFFL)) + partial;
    }

    public int stateSpan() {
        return this.entityData.get(SPAN);
    }

    public Vector3f aimPoint() {
        return this.entityData.get(AIM);
    }

    /** Géométrie relue des données (mise en cache tant qu'elles ne changent pas). */
    public TrapGeometry geometry() {
        int info = info();
        float radius = this.entityData.get(RADIUS);
        if (geometry == null || info != geometryInfo || radius != geometryRadius) {
            int facing = facing();
            int fx = facing == 1 ? 1 : facing == 3 ? -1 : 0;
            int fz = facing == 0 ? -1 : facing == 2 ? 1 : 0;
            geometry = new TrapGeometry(kind(), fx, fz, getX(), getY(), getZ(), info >> 14 & 31, info >> 19 & 31,
                    length(), radius);
            geometryInfo = info;
            geometryRadius = radius;
        }
        return geometry;
    }

    private int info() {
        return this.entityData.get(INFO);
    }

    // ---------------------------------------------------------------- entité

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(INFO, 0);
        builder.define(STATE, IDLE);
        builder.define(SINCE, 0);
        builder.define(SPAN, 0);
        builder.define(RADIUS, 4F);
        builder.define(AIM, new Vector3f());
        builder.define(CLIP, "");
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || isInvulnerableTo(source)) {
            return false;
        }
        if (owner != null && source.getEntity() instanceof ServerPlayer player) {
            owner.struck(player);
            return true;
        }
        return false;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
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
    public AABB getBoundingBoxForCulling() {
        // La ligne, la zone ou la portée du piège dépassent largement le noyau.
        return getBoundingBox().inflate(Math.max(3, Math.max(length(), this.entityData.get(RADIUS))) + 1, 4,
                Math.max(3, Math.max(length(), this.entityData.get(RADIUS))) + 1);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
