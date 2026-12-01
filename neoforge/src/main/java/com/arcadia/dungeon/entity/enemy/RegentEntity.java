package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;

/**
 * Régent du sanctuaire, boss du kit sanctum. Quatre attaques apprenables, chacune annoncée au sol :
 * <ul>
 *   <li>fracas (de près) : les deux bras levés, puis un disque autour de lui ; en phase 2, un anneau de braises suit ;</li>
 *   <li>charge (de loin) : ligne tracée, course droite, sonné s'il heurte un mur ;</li>
 *   <li>salve : lignes de visée en éventail, puis autant de braises (5, puis 7 en phase 2) ;</li>
 *   <li>appel : cercles de cuivre au sol, d'où sortent des soldats (et un arcaniste en phase 2) ;</li>
 *   <li>phase 2 seulement : bond sur la cible (cercle d'atterrissage annoncé) et croix des rouages (deux croix de
 *   braises décalées), voir {@link RegentMoves}.</li>
 * </ul>
 * Phase 2 (seuil du donjon en partie, moitié de sa vie hors partie) : onde de choc, cœur ouvert, et l'arène change :
 * des éruptions annoncées brûlent régulièrement sous les joueurs et ailleurs dans la salle.
 */
public final class RegentEntity extends EnemyEntity implements ArcadiaBoss {

    public static final int SLAM = 1;
    public static final int CHARGE = 2;
    public static final int VOLLEY = 3;
    public static final int SUMMON = 4;
    /** Éruptions de phase 2 : paramètres seulement, jamais lancées comme une attaque. */
    public static final int ERUPTION = 5;
    public static final int LEAP = 6;
    public static final int CROSS = 7;

    public static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";
    public static final String ARCANIST = "arcadia_dungeon:sanctum_arcanist";
    /** Renforts vivants au plus autour de lui, hors partie (en partie, le combat les suit). */
    static final int MAX_ADDS = 5;
    static final float VOLLEY_SPREAD = 50F;
    /** Hauteur de l'orbe de la main gauche, au-dessus des pieds (taille 1). */
    public static final float ORB_HEIGHT = 2.4F;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:sanctum_regent",
            300, 9, 8, 0.24, 1.0, 48, List.of(
            new EnemyAttack("slam", 26, 18, 20, 4.5, 4.5, 1.2),
            new EnemyAttack("charge", 30, 34, 120, 22, 1.5, 1.5),
            new EnemyAttack("volley", 24, 14, 60, 24, 0.4, 0.7),
            new EnemyAttack("summon", 40, 16, 400, 48, 1.4, 0),
            new EnemyAttack("eruption", 30, 80, 100, 48, 2.5, 0.5),
            new EnemyAttack("leap", 22, 30, 160, 18, 3.5, 1.3),
            new EnemyAttack("cross", 20, 30, 140, 7, 0.9, 0.9)));

    private static final EntityDataAccessor<Boolean> PHASE_TWO =
            SynchedEntityData.defineId(RegentEntity.class, EntityDataSerializers.BOOLEAN);

    private final EnemyCharge charge = new EnemyCharge(this, 0.95);
    private final RegentArena arena = new RegentArena(this);
    private final RegentMoves moves = new RegentMoves(this);
    private final double[] spots = new double[9];
    private int spotCount;
    private int rotation;

    public RegentEntity(EntityType<? extends RegentEntity> type, Level level) {
        super(type, level, DEFAULTS, "slam", "charge", "volley", "summon", "eruption", "leap", "cross");
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PHASE_TWO, false);
    }

    // ---------------------------------------------------------------- partie

    @Override
    public void arena(BoundingBox box) {
        this.arena.set(box);
    }

    @Override
    public boolean inPhaseTwo() {
        return this.entityData.get(PHASE_TWO);
    }

    @Override
    public void enterPhaseTwo() {
        if (inPhaseTwo() || level().isClientSide) {
            return;
        }
        this.entityData.set(PHASE_TWO, true);
        EnemyAttack slam = attack(SLAM);
        hitCircle(getX(), getY(), getZ(), slam.radius() + 2, damage(slam) * 0.4F, 1.6);
        this.arena.arm(40);
        sound(SoundEvents.ENDER_DRAGON_GROWL, 1.4F, 0.7F);
        sound(SoundEvents.BELL_RESONATE, 1.5F, 0.6F);
        sound(SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 0.7F);
    }

    // ---------------------------------------------------------------- choix

    @Override
    protected int choose(LivingEntity target, double distance) {
        boolean sees = getSensing().hasLineOfSight(target);
        if (ready(SLAM, distance)) {
            return SLAM;
        }
        if (inPhaseTwo() && ready(CROSS, distance)) {
            return CROSS;
        }
        if (inPhaseTwo() && sees && distance >= 6 && ready(LEAP, distance)) {
            return LEAP;
        }
        if (cooled(SUMMON) && adds() < MAX_ADDS - 2) {
            return SUMMON;
        }
        // Charge et salve en alternance, pour que le combat se lise.
        boolean chargeFirst = (this.rotation & 1) == 0;
        int first = chargeFirst ? CHARGE : VOLLEY;
        int second = chargeFirst ? VOLLEY : CHARGE;
        if (sees && usable(first, distance)) {
            this.rotation++;
            return first;
        }
        if (sees && usable(second, distance)) {
            this.rotation++;
            return second;
        }
        return 0;
    }

    private boolean usable(int slot, double distance) {
        return ready(slot, distance) && (slot != CHARGE || distance >= 6);
    }

    @Override
    protected boolean movesDuring(int slot) {
        return slot == CHARGE || slot == LEAP;
    }

    @Override
    protected void serverTick() {
        this.arena.rememberHome();
        if (!inPhaseTwo() && MobSpawner.tokenOf(this) == null && getHealth() < getMaxHealth() * 0.5F) {
            enterPhaseTwo();
        }
        if (inPhaseTwo() && getTarget() != null && attack(ERUPTION).enabled()) {
            this.arena.tick(attack(ERUPTION));
        }
    }

    /** Ordre direct d'éruptions (tests, auto-test). */
    public void eruptNow() {
        this.arena.arm(0);
        this.arena.tick(attack(ERUPTION));
    }

    // ---------------------------------------------------------------- attaques

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        switch (slot) {
            case SLAM -> {
                hazard(getX(), getY(), getZ(), HazardEntity.CIRCLE, HazardEntity.FLAME, (float) attack.radius(), 0,
                        getYRot(), attack.windupTicks(), attack.windupTicks() + 4, 0, false);
                sound(SoundEvents.RAVAGER_ROAR, 1.2F, 0.6F);
                sound(SoundEvents.CHAIN_PLACE, 1.0F, 0.5F);
            }
            case CHARGE -> {
                float length = (float) Math.min(attack.range(), aimDistance() + 4);
                this.charge.aim(getYRot(), length);
                hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.FLAME, (float) attack.radius(), length,
                        getYRot(), attack.windupTicks(), attack.windupTicks() + 6, 0, false);
                sound(SoundEvents.RAVAGER_ROAR, 1.2F, 0.9F);
                sound(SoundEvents.PISTON_CONTRACT, 1.2F, 0.5F);
            }
            case VOLLEY -> {
                int count = volleyCount();
                float base = getYRot();
                for (int i = 0; i < count; i++) {
                    float yaw = base + fan(i, count);
                    hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.AIM, (float) attack.radius(),
                            (float) Math.min(16, attack.range()), yaw, attack.windupTicks(), attack.windupTicks() + 2, 0,
                            false);
                }
                sound(SoundEvents.BLAZE_AMBIENT, 1.2F, 0.6F);
                sound(SoundEvents.BEACON_ACTIVATE, 0.8F, 1.5F);
            }
            case LEAP -> this.moves.leapWindup(attack, this.aimX, this.aimY, this.aimZ, getYRot());
            case CROSS -> this.moves.crossWindup(attack, getYRot());
            case SUMMON -> {
                pickSpots(attack);
                for (int i = 0; i < this.spotCount; i++) {
                    hazard(this.spots[i * 3], this.spots[i * 3 + 1], this.spots[i * 3 + 2], HazardEntity.CIRCLE,
                            HazardEntity.SUMMON, (float) attack.radius(), 0, 0, attack.windupTicks(),
                            attack.windupTicks() + 8, 0, false);
                }
                sound(SoundEvents.EVOKER_PREPARE_SUMMON, 1.2F, 0.7F);
                sound(SoundEvents.BELL_BLOCK, 1.0F, 0.5F);
            }
            default -> {
            }
        }
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        switch (slot) {
            case SLAM -> {
                hitCircle(getX(), getY(), getZ(), attack.radius(), damage(attack), 1.2);
                sound(SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 0.6F);
                sound(SoundEvents.ANVIL_LAND, 1.0F, 0.4F);
                if (inPhaseTwo()) {
                    ring(attack);
                }
            }
            case CHARGE -> {
                this.charge.start(damage(attack), attack.radius(), 1.8);
                sound(SoundEvents.IRON_GOLEM_STEP, 2.0F, 0.4F);
            }
            case VOLLEY -> {
                int count = volleyCount();
                float scale = getScale();
                double y = getY() + ORB_HEIGHT * scale;
                for (int i = 0; i < count; i++) {
                    float yaw = (getYRot() + fan(i, count)) * Mth.DEG_TO_RAD;
                    double tx = getX() - Mth.sin(yaw) * 16;
                    double tz = getZ() + Mth.cos(yaw) * 16;
                    bolt(getX() - Mth.sin(yaw) * scale, y, getZ() + Mth.cos(yaw) * scale, tx, getY() + 1.0, tz, 0.9,
                            damage(attack), BoltEntity.FLAME);
                }
                sound(SoundEvents.BLAZE_SHOOT, 1.2F, 0.7F);
            }
            case SUMMON -> summon();
            case LEAP -> this.moves.leapStart();
            case CROSS -> this.moves.crossStrike(attack, getYRot());
            default -> {
            }
        }
    }

    @Override
    protected void follow(int slot, EnemyAttack attack, int after) {
        if (slot == CHARGE && this.charge.step() == EnemyCharge.WALL) {
            sound(SoundEvents.ANVIL_LAND, 1.4F, 0.5F);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 1.2F);
        } else if (slot == LEAP) {
            this.moves.leapStep(attack, after, this.aimX, this.aimY, this.aimZ);
        }
    }

    @Override
    protected void finish(int slot) {
        this.charge.stop();
    }

    private int volleyCount() {
        return inPhaseTwo() ? 7 : 5;
    }

    private static float fan(int i, int count) {
        return count <= 1 ? 0 : -VOLLEY_SPREAD / 2 + VOLLEY_SPREAD * i / (count - 1);
    }

    /** Anneau de braises qui suit le fracas en phase 2. */
    private void ring(EnemyAttack slam) {
        double r = slam.radius() + 2.5;
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + getYRot() * Mth.DEG_TO_RAD;
            double x = getX() + Math.cos(a) * r;
            double z = getZ() + Math.sin(a) * r;
            double y = this.arena.floor(x, getY(), z);
            if (!Double.isNaN(y)) {
                hazard(x, y, z, HazardEntity.CIRCLE, HazardEntity.FLAME, 1.6F, 0, 0, 14, 16, damage(slam) * 0.6F, false);
            }
        }
    }

    private void pickSpots(EnemyAttack attack) {
        int wanted = inPhaseTwo() ? 3 : 2;
        this.spotCount = 0;
        for (int i = 0; i < 8 && this.spotCount < wanted; i++) {
            double a = (getYRot() + 90 + i * 137.5) * Mth.DEG_TO_RAD;
            double x = getX() + Math.cos(a) * 4;
            double z = getZ() + Math.sin(a) * 4;
            double y = this.arena.floor(x, getY(), z);
            if (!Double.isNaN(y) && this.arena.box().isInside(BlockPos.containing(x, y, z))) {
                this.spots[this.spotCount * 3] = x;
                this.spots[this.spotCount * 3 + 1] = y;
                this.spots[this.spotCount * 3 + 2] = z;
                this.spotCount++;
            }
        }
    }

    private void summon() {
        sound(ModSounds.CASTER_CAST.get(), 1.2F, 0.7F);
        if (this.spotCount == 0 || !(level() instanceof ServerLevel server)) {
            return;
        }
        List<BlockPos> at = new ArrayList<>(this.spotCount);
        for (int i = 0; i < this.spotCount; i++) {
            at.add(BlockPos.containing(this.spots[i * 3], this.spots[i * 3 + 1], this.spots[i * 3 + 2]));
        }
        int soldiers = Math.min(2, at.size());
        int tracked = ArcadiaDungeon.combat().summon(this, SOLDIER, at.subList(0, soldiers), soldiers);
        if (tracked < 0) {
            spawnLoose(server, SOLDIER, at.subList(0, soldiers));
        }
        if (at.size() > 2) {
            List<BlockPos> last = at.subList(2, at.size());
            if (ArcadiaDungeon.combat().summon(this, ARCANIST, last, 1) < 0) {
                spawnLoose(server, ARCANIST, last);
            }
        }
    }

    /** Hors partie (commande, auto-test) : renforts non suivis, plafonnés. */
    private void spawnLoose(ServerLevel server, String id, List<BlockPos> at) {
        EntityType<?> type = EntityType.byString(id).orElse(null);
        for (int i = 0; type != null && i < at.size() && adds() < MAX_ADDS; i++) {
            Entity entity = type.create(server);
            if (entity instanceof Mob mob) {
                BlockPos pos = at.get(i);
                mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, getYRot(), 0);
                mob.finalizeSpawn(server, server.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null);
                if (!server.addFreshEntity(mob)) {
                    mob.discard();
                }
            } else if (entity != null) {
                entity.discard();
            }
        }
    }

    /** Renforts comptés au plus une fois par seconde (requête de zone large). */
    private int addsCount;
    private int addsCountedAt = Integer.MIN_VALUE / 2;

    private int adds() {
        if (this.tickCount - this.addsCountedAt < 20) {
            return this.addsCount;
        }
        int count = 0;
        for (EnemyEntity enemy : level().getEntitiesOfClass(EnemyEntity.class, getBoundingBox().inflate(32))) {
            if (enemy != this && enemy.isAlive()) {
                count++;
            }
        }
        this.addsCount = count;
        this.addsCountedAt = this.tickCount;
        return count;
    }

    // ---------------------------------------------------------------- sons, mort

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.BEACON_AMBIENT;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_DAMAGE;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 1.2F;
    }

    @Override
    public float getVoicePitch() {
        return 0.5F;
    }

    @Override
    protected SoundEvent stepSound() {
        return SoundEvents.IRON_GOLEM_STEP;
    }

    @Override
    protected float stepVolume() {
        return 1.2F;
    }

    @Override
    protected int deathTicks() {
        return 50;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }
}
