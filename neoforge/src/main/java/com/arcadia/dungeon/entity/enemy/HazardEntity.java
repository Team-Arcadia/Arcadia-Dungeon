package com.arcadia.dungeon.entity.enemy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Zone annoncée au sol par un ennemi : un disque ou une bande, d'abord une alerte qui se remplit ({@code warn} ticks),
 * puis un coup unique ou une zone qui brûle jusqu'à la fin de sa vie. Entité non vivante, sans collision, jamais
 * sauvegardée ni invocable : elle porte au client la forme, le style et les durées (le client dessine l'alerte avec le
 * moteur d'effets). Sans dégâts, c'est un simple signal : le coup vient alors de l'ennemi lui-même. Ne touche que les
 * joueurs que son lanceur peut frapper.
 */
public final class HazardEntity extends Entity {

    public static final int CIRCLE = 0;
    /** Bande qui part du point vers le lacet, sur {@code length} blocs, demi-largeur {@code radius}. */
    public static final int LINE = 1;

    /** Coup ou zone hostile (rouge). */
    public static final int DANGER = 0;
    /** Glyphe arcanique (violet). */
    public static final int ARCANE = 1;
    /** Brasier du boss (orange). */
    public static final int FLAME = 2;
    /** Cercle d'invocation (cuivre). */
    public static final int SUMMON = 3;
    /** Ligne de visée d'un tireur (fine, ambre). */
    public static final int AIM = 4;
    /** Soin d'un allié (vert). */
    public static final int MEND = 5;
    /** Rocher qui tombe (ombre au sol, poussière ; le rocher lui-même est un {@link PeaksRockEntity}). */
    public static final int ROCK = 6;
    /** Roche qui va surgir du sol (fissures ambrées). */
    public static final int RISE = 7;
    /** Protection ou ralliement (bannière, pavois : ambre, sans danger pour les joueurs). */
    public static final int WARD = 8;
    public static final int STYLES = 9;

    /** Une zone qui brûle frappe tous les {@value} ticks. */
    public static final int PULSE = 10;
    public static final int MAX_LIFE = 400;

    private static final EntityDataAccessor<Byte> SHAPE =
            SynchedEntityData.defineId(HazardEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> STYLE =
            SynchedEntityData.defineId(HazardEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(HazardEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LENGTH =
            SynchedEntityData.defineId(HazardEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> WARN =
            SynchedEntityData.defineId(HazardEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LIFE =
            SynchedEntityData.defineId(HazardEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> BURNING =
            SynchedEntityData.defineId(HazardEntity.class, EntityDataSerializers.BOOLEAN);

    private EnemyEntity owner;
    private float damage;
    private int hits;

    public HazardEntity(EntityType<? extends HazardEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SHAPE, (byte) CIRCLE);
        builder.define(STYLE, (byte) DANGER);
        builder.define(RADIUS, 1F);
        builder.define(LENGTH, 0F);
        builder.define(WARN, 20);
        builder.define(LIFE, 30);
        builder.define(BURNING, false);
    }

    /** Avant l'ajout au monde. */
    void setup(EnemyEntity owner, double x, double y, double z, int shape, int style, float radius, float length,
               float yaw, int warn, int life, float damage, boolean burning) {
        this.owner = owner;
        this.damage = Math.max(0, damage);
        moveTo(x, y, z, yaw, 0);
        int w = Mth.clamp(warn, 1, MAX_LIFE);
        this.entityData.set(SHAPE, (byte) (shape == LINE ? LINE : CIRCLE));
        this.entityData.set(STYLE, (byte) Mth.clamp(style, 0, STYLES - 1));
        this.entityData.set(RADIUS, Mth.clamp(radius, 0.1F, 16F));
        this.entityData.set(LENGTH, Mth.clamp(length, 0F, 48F));
        this.entityData.set(WARN, w);
        this.entityData.set(LIFE, Mth.clamp(life, w, MAX_LIFE));
        this.entityData.set(BURNING, burning);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        int age = this.tickCount;
        int warn = warn();
        if (this.damage > 0 && (age == warn || burning() && age > warn && (age - warn) % PULSE == 0)) {
            strike();
        }
        if (age >= life() || this.owner == null && age > warn + 1 && !burning()) {
            discard();
        }
    }

    private void strike() {
        float r = radius();
        float l = length();
        double reach = shape() == LINE ? l + r : r;
        List<Player> players = level().getEntitiesOfClass(Player.class,
                new AABB(getX() - reach, getY() - 1, getZ() - reach, getX() + reach, getY() + 3, getZ() + reach));
        for (Player player : players) {
            if (!contains(player.getX(), player.getZ(), player.getBbWidth() / 2) || !allowed(player)) {
                continue;
            }
            DamageSource source = this.owner != null && this.owner.isAlive()
                    ? damageSources().indirectMagic(this, this.owner) : damageSources().magic();
            if (player.hurt(source, this.damage)) {
                this.hits++;
            }
        }
    }

    private boolean allowed(Player player) {
        if (this.owner != null) {
            return this.owner.canHit(player);
        }
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    /** Vrai si le point (x, z), d'un rayon {@code margin}, touche la zone. */
    public boolean contains(double x, double z, double margin) {
        double dx = x - getX();
        double dz = z - getZ();
        float r = radius();
        if (shape() == CIRCLE) {
            double reach = r + margin;
            return dx * dx + dz * dz <= reach * reach;
        }
        double fx = -Mth.sin(getYRot() * Mth.DEG_TO_RAD);
        double fz = Mth.cos(getYRot() * Mth.DEG_TO_RAD);
        double along = dx * fx + dz * fz;
        double side = Math.abs(dx * fz - dz * fx);
        return along >= -margin && along <= length() + margin && side <= r + margin;
    }

    /** Joueurs touchés jusqu'ici (tests). */
    public int hits() {
        return this.hits;
    }

    public int shape() {
        return this.entityData.get(SHAPE);
    }

    public int style() {
        return this.entityData.get(STYLE);
    }

    public float radius() {
        return this.entityData.get(RADIUS);
    }

    public float length() {
        return this.entityData.get(LENGTH);
    }

    public int warn() {
        return this.entityData.get(WARN);
    }

    public int life() {
        return this.entityData.get(LIFE);
    }

    public boolean burning() {
        return this.entityData.get(BURNING);
    }

    public boolean harmful() {
        return this.damage > 0;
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
