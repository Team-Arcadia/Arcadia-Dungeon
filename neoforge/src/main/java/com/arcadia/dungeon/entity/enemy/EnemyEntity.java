package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Ennemi du mod : des attaques en trois temps (anticipation annoncée au sol, coup, reprise où il est ouvert), jouées
 * par une machine d'état serveur et portées au client par des données d'entité (attaque en cours, instant de départ,
 * durées) : animations et alertes se lisent de là, sans message réseau. Caractéristiques lues dans
 * {@code dungeon_enemy/<entité>.json}, sinon celles de la classe. Ne frappe que les joueurs que le combat lui permet de
 * viser (ceux de sa partie). Aucune classe client n'est référencée ici.
 */
public abstract class EnemyEntity extends Monster {

    private static final EntityDataAccessor<Byte> MOVE =
            SynchedEntityData.defineId(EnemyEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> MOVE_START =
            SynchedEntityData.defineId(EnemyEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> MOVE_WINDUP =
            SynchedEntityData.defineId(EnemyEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MOVE_LENGTH =
            SynchedEntityData.defineId(EnemyEntity.class, EntityDataSerializers.INT);

    /** Écart minimal entre deux attaques, en ticks. */
    private static final int GAP = 8;

    private final EnemyDefinition defaults;
    /** Réglages de sa partie, figés à son début ; {@code null} hors partie (réglages en vigueur). */
    private EnemyDefinition pinned;
    private boolean resolved;
    private final String[] names;
    private final int[] cooldowns;
    private int gap;
    private int slot;
    private EnemyAttack attack;
    private int elapsed;
    /** Cible et point visé figés au début de l'attaque : on esquive en quittant la zone annoncée. */
    protected LivingEntity victim;
    protected double aimX;
    protected double aimY;
    protected double aimZ;

    protected EnemyEntity(EntityType<? extends EnemyEntity> type, Level level, EnemyDefinition defaults,
                          String... attackNames) {
        super(type, level);
        this.defaults = defaults;
        this.names = attackNames;
        this.cooldowns = new int[attackNames.length];
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes(EnemyDefinition d) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, d.health())
                .add(Attributes.ATTACK_DAMAGE, d.damage())
                .add(Attributes.ARMOR, d.armor())
                .add(Attributes.MOVEMENT_SPEED, d.speed())
                .add(Attributes.KNOCKBACK_RESISTANCE, d.knockback())
                .add(Attributes.FOLLOW_RANGE, d.followRange());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOVE, (byte) 0);
        builder.define(MOVE_START, 0L);
        builder.define(MOVE_WINDUP, 1);
        builder.define(MOVE_LENGTH, 1);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new EnemyCombatGoal(this));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ---------------------------------------------------------------- caractéristiques

    /** Définition figée au début de sa partie ; hors partie, celle en vigueur, sinon celle de la classe. */
    public EnemyDefinition definition() {
        if (!this.resolved) {
            this.resolved = true;
            this.pinned = EnemyBook.pinned(this);
        }
        return this.pinned != null ? this.pinned
                : ArcadiaDungeon.enemies().get(EntityType.getKey(getType())).orElse(this.defaults);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        SpawnGroupData data) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, data);
        EnemyDefinition d = definition();
        base(Attributes.MAX_HEALTH, d.health());
        base(Attributes.ATTACK_DAMAGE, d.damage());
        base(Attributes.ARMOR, d.armor());
        base(Attributes.MOVEMENT_SPEED, d.speed());
        base(Attributes.KNOCKBACK_RESISTANCE, d.knockback());
        base(Attributes.FOLLOW_RANGE, d.followRange());
        setHealth(getMaxHealth());
        this.xpReward = d.xp();
        return result;
    }

    private void base(Holder<Attribute> attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    /** Paramètres de l'attaque {@code slot} (1, 2…). */
    public EnemyAttack attack(int slot) {
        String name = this.names[slot - 1];
        return definition().attack(name).or(() -> this.defaults.attack(name)).orElseThrow();
    }

    // ---------------------------------------------------------------- choix (appelés par EnemyCombatGoal)

    /** Attaque à lancer contre la cible à cette distance, 0 : aucune. */
    protected abstract int choose(LivingEntity target, double distance);

    /** Distance que l'ennemi cherche à garder, 0 : au contact. */
    protected double preferredDistance() {
        return 0;
    }

    /** Vrai si l'attaque déplace elle-même l'ennemi (charge) : le reste du temps, il se plante pour frapper. */
    protected boolean movesDuring(int slot) {
        return false;
    }

    /** Prête, à portée et active (une attaque désactivée ne part jamais). */
    protected final boolean ready(int slot, double distance) {
        EnemyAttack a = attack(slot);
        return this.cooldowns[slot - 1] <= 0 && a.enabled() && distance <= a.range();
    }

    protected final boolean cooled(int slot) {
        return this.cooldowns[slot - 1] <= 0 && attack(slot).enabled();
    }

    /** Ticks avant que l'attaque {@code slot} soit de nouveau prête (tests). */
    public final int cooldownLeft(int slot) {
        return slot < 1 || slot > this.cooldowns.length ? 0 : this.cooldowns[slot - 1];
    }

    /** Met l'attaque {@code slot} en recharge pour {@code ticks} ticks (tests). */
    public final void cooldown(int slot, int ticks) {
        if (slot >= 1 && slot <= this.cooldowns.length) {
            this.cooldowns[slot - 1] = Math.max(0, ticks);
        }
    }

    /** Ce que l'IA lancerait contre cette cible hors attaque en cours, 0 : rien (tests : déclenchement). */
    public final int decide(LivingEntity target) {
        return !busy() && target != null ? choose(target, Math.sqrt(distanceToSqr(target))) : 0;
    }

    /** Vrai si l'ennemi a été frappé par une créature dans les {@code ticks} derniers ticks. */
    protected final boolean hurtWithin(int ticks) {
        return getLastHurtByMob() != null && this.tickCount - getLastHurtByMobTimestamp() < ticks;
    }

    public final boolean busy() {
        return this.attack != null;
    }

    public final boolean canStart() {
        return this.attack == null && this.gap <= 0 && !isNoAi() && !isDeadOrDying();
    }

    /** Lance une attaque contre une cible (ou droit devant) : le point visé est figé. Public pour les tests. */
    public final void begin(int slot, LivingEntity target) {
        Vec3 at = target != null ? target.position()
                : position().add(Vec3.directionFromRotation(0, getYRot()).scale(4));
        beginAt(slot, target, at.x, at.y, at.z);
    }

    public final void beginAt(int slot, LivingEntity target, double x, double y, double z) {
        if (level().isClientSide || slot < 1 || slot > this.names.length || isDeadOrDying()) {
            return;
        }
        stopAttack();
        EnemyAttack a = attack(slot);
        this.slot = slot;
        this.attack = a;
        this.elapsed = 0;
        this.victim = target;
        this.aimX = x;
        this.aimY = y;
        this.aimZ = z;
        this.cooldowns[slot - 1] = a.cooldownTicks() + a.totalTicks();
        this.gap = a.totalTicks() + GAP;
        faceAim();
        getNavigation().stop();
        this.entityData.set(MOVE_START, level().getGameTime());
        this.entityData.set(MOVE_WINDUP, a.windupTicks());
        this.entityData.set(MOVE_LENGTH, Math.max(1, a.totalTicks()));
        this.entityData.set(MOVE, (byte) slot);
        windup(slot, a);
    }

    /** Début de l'anticipation : sons, zone annoncée. */
    protected abstract void windup(int slot, EnemyAttack attack);

    /** Fin de l'anticipation : le coup. */
    protected abstract void strike(int slot, EnemyAttack attack);

    /** Ticks qui suivent le coup ({@code after} ≥ 1), jusqu'à la fin de la reprise. */
    protected void follow(int slot, EnemyAttack attack, int after) {}

    /** Attaque finie ou interrompue (mort, gel). */
    protected void finish(int slot) {}

    protected final void stopAttack() {
        if (this.attack != null) {
            int was = this.slot;
            this.attack = null;
            this.slot = 0;
            this.victim = null;
            this.entityData.set(MOVE, (byte) 0);
            finish(was);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || isDeadOrDying()) {
            return;
        }
        if (isNoAi()) {
            stopAttack();
            return;
        }
        for (int i = 0; i < this.cooldowns.length; i++) {
            if (this.cooldowns[i] > 0) {
                this.cooldowns[i]--;
            }
        }
        if (this.gap > 0) {
            this.gap--;
        }
        serverTick();
        if (this.attack == null) {
            return;
        }
        EnemyAttack a = this.attack;
        int s = this.slot;
        this.elapsed++;
        if (!movesDuring(s) || this.elapsed <= a.windupTicks()) {
            Vec3 motion = getDeltaMovement();
            setDeltaMovement(0, motion.y, 0);
            faceAim();
        }
        if (this.elapsed == a.windupTicks()) {
            strike(s, a);
        } else if (this.elapsed > a.windupTicks()) {
            follow(s, a, this.elapsed - a.windupTicks());
        }
        if (this.attack == a && this.elapsed >= a.totalTicks()) {
            stopAttack();
        }
    }

    /** Un tick serveur avec l'IA active (minuteries propres à l'ennemi). */
    protected void serverTick() {}

    private void faceAim() {
        double dx = this.aimX - getX();
        double dz = this.aimZ - getZ();
        if (dx * dx + dz * dz > 0.01) {
            float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90F;
            setYRot(yaw);
            this.yBodyRot = yaw;
            this.yHeadRot = yaw;
        }
    }

    @Override
    public void die(DamageSource source) {
        stopAttack();
        super.die(source);
    }

    // ---------------------------------------------------------------- coups

    /** Dégâts d'un coup : attaque de l'entité × multiplicateur de l'attaque. */
    protected final float damage(EnemyAttack attack) {
        return (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * attack.damage());
    }

    /** Un joueur que cet ennemi peut frapper : vivant, ni spectateur ni créatif, de sa partie. */
    public final boolean canHit(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative()
                && ArcadiaDungeon.combat().allowsTarget(this, player);
    }

    /** Frappe les joueurs du disque ; renvoie le nombre touché. */
    protected final int hitCircle(double x, double y, double z, double radius, float amount, double knock) {
        List<Player> players = level().getEntitiesOfClass(Player.class,
                new AABB(x - radius, y - 1, z - radius, x + radius, y + 3, z + radius));
        int hits = 0;
        for (Player player : players) {
            double dx = player.getX() - x;
            double dz = player.getZ() - z;
            double reach = radius + player.getBbWidth() / 2;
            if (dx * dx + dz * dz <= reach * reach && canHit(player)) {
                hurt(player, amount, knock, dx, dz);
                hits++;
            }
        }
        return hits;
    }

    /** Frappe les joueurs d'un rectangle devant l'ennemi (longueur, demi-largeur). */
    protected final int hitAhead(double length, double halfWidth, float amount, double knock) {
        double fx = -Mth.sin(getYRot() * Mth.DEG_TO_RAD);
        double fz = Mth.cos(getYRot() * Mth.DEG_TO_RAD);
        double reach = length + halfWidth;
        List<Player> players = level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(reach, 1, reach));
        int hits = 0;
        for (Player player : players) {
            double dx = player.getX() - getX();
            double dz = player.getZ() - getZ();
            double along = dx * fx + dz * fz;
            double side = Math.abs(dx * fz - dz * fx);
            if (along >= -0.5 && along <= length + player.getBbWidth() / 2
                    && side <= halfWidth + player.getBbWidth() / 2 && canHit(player)) {
                hurt(player, amount, knock, fx, fz);
                hits++;
            }
        }
        return hits;
    }

    protected final void hurt(Player player, float amount, double knock, double dx, double dz) {
        if (player.hurt(damageSources().mobAttack(this), amount) && knock > 0) {
            double length = Math.sqrt(dx * dx + dz * dz);
            if (length > 1e-4) {
                player.knockback(knock, -dx / length, -dz / length);
            }
        }
    }

    /** Pose une zone annoncée ; {@code damage} 0 : simple signal (le coup vient de l'ennemi lui-même). */
    protected final HazardEntity hazard(double x, double y, double z, int shape, int style, float radius, float length,
                                        float yaw, int warn, int life, float damage, boolean burning) {
        if (!(level() instanceof ServerLevel server)) {
            return null;
        }
        HazardEntity hazard = ModEnemies.HAZARD.get().create(server);
        if (hazard == null) {
            return null;
        }
        hazard.setup(this, x, y, z, shape, style, radius, length, yaw, warn, life, damage, burning);
        return server.addFreshEntity(hazard) ? hazard : null;
    }

    /** Tire un projectile du point donné vers un point visé. */
    protected final BoltEntity bolt(double x, double y, double z, double tx, double ty, double tz, double speed,
                                    float damage, int style) {
        if (!(level() instanceof ServerLevel server)) {
            return null;
        }
        BoltEntity bolt = ModEnemies.BOLT.get().create(server);
        if (bolt == null) {
            return null;
        }
        bolt.setup(this, x, y, z, tx, ty, tz, speed, damage, style);
        return server.addFreshEntity(bolt) ? bolt : null;
    }

    protected final void sound(SoundEvent sound, float volume, float pitch) {
        playSound(sound, volume, pitch);
    }

    /** Direction de l'ennemi vers le point visé, à plat, en degrés (convention de {@code getYRot}). */
    protected final float aimYaw() {
        return (float) (Mth.atan2(this.aimZ - getZ(), this.aimX - getX()) * Mth.RAD_TO_DEG) - 90F;
    }

    protected final double aimDistance() {
        double dx = this.aimX - getX();
        double dz = this.aimZ - getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    // ---------------------------------------------------------------- mort

    /** Durée de l'effondrement, en ticks (vanilla : 20). */
    protected int deathTicks() {
        return 20;
    }

    @Override
    protected void tickDeath() {
        ++this.deathTime;
        if (this.deathTime >= deathTicks() && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    // ---------------------------------------------------------------- client (lecture des données d'entité)

    /** Attaque en cours (1, 2…), 0 : aucune. */
    public final int move() {
        return this.entityData.get(MOVE);
    }

    /** Ticks depuis le début de l'attaque en cours. */
    public final float moveAge(float partial) {
        return Math.max(0, level().getGameTime() - this.entityData.get(MOVE_START)) + partial;
    }

    public final int moveWindup() {
        return this.entityData.get(MOVE_WINDUP);
    }

    public final int moveLength() {
        return this.entityData.get(MOVE_LENGTH);
    }

    public final int deathLength() {
        return deathTicks();
    }

    // ---------------------------------------------------------------- divers

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    /** Ennemi d'essai du menu d'administration resté dans le monde (serveur relancé) : retiré. */
    @Override
    public void checkDespawn() {
        if (EnemyBook.strayTest(this)) {
            discard();
        } else {
            super.checkDespawn();
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        SoundEvent step = stepSound();
        if (step != null) {
            playSound(step, stepVolume(), 0.9F + this.random.nextFloat() * 0.2F);
        } else {
            super.playStepSound(pos, state);
        }
    }

    protected SoundEvent stepSound() {
        return null;
    }

    protected float stepVolume() {
        return 0.5F;
    }
}
