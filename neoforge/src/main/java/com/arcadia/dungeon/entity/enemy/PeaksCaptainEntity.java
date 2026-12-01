package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Capitaine à la bannière, mini-boss des Cimes. Il porte une bannière dans le dos et la plante dès que le combat
 * s'engage : tant qu'elle est debout, elle renforce tous les ennemis autour d'elle ({@link PeaksBannerEntity}).
 * L'abattre est l'objectif secondaire : le capitaine chancelle alors ({@code stagger}, longue fenêtre), ses alliés
 * perdent leur élan, et il lui faut longtemps pour en replanter une. Cinq gestes :
 * <ul>
 *   <li>taille : large bande devant lui ;</li>
 *   <li>charge (cible à plus de 5 blocs) : ligne tracée, course droite ;</li>
 *   <li>ralliement : cercles au sol d'où sortent deux écuyers (tant qu'il a peu d'alliés) ;</li>
 *   <li>bannière : cercle ambré devant lui, puis la bannière s'y plante ;</li>
 *   <li>chancellement : jamais choisi par l'IA, joué quand sa bannière tombe.</li>
 * </ul>
 */
public final class PeaksCaptainEntity extends PeaksEntity {

    public static final int CLEAVE = 1;
    public static final int CHARGE = 2;
    public static final int RALLY = 3;
    public static final int PLANT = 4;
    public static final int STAGGER = 5;

    public static final String SQUIRE = "arcadia_dungeon:peaks_squire";
    static final int MAX_ALLIES = 4;
    /** Délai avant de pouvoir replanter une bannière abattue, en ticks. */
    public static final int REPLANT_TICKS = 400;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:peaks_captain",
            160, 7, 8, 0.25, 0.8, 32, List.of(
            new EnemyAttack("cleave", 14, 16, 20, 3.4, 1.4, 1.1),
            new EnemyAttack("charge", 18, 24, 140, 16, 1.0, 1.3),
            new EnemyAttack("rally", 30, 14, 360, 32, 1.2, 0),
            new EnemyAttack("plant", 24, 14, 60, 32, 2.0, 0),
            new EnemyAttack("stagger", 6, 60, 0, 32, 1.0, 0)));

    private static final EntityDataAccessor<Boolean> BANNER_UP =
            SynchedEntityData.defineId(PeaksCaptainEntity.class, EntityDataSerializers.BOOLEAN);

    private final EnemyCharge charge = new EnemyCharge(this, 0.8);
    private final double[] spots = new double[6];
    private int spotCount;
    private PeaksBannerEntity banner;
    private double plantX;
    private double plantY;
    private double plantZ;
    private int alliesCount;
    private int alliesCountedAt = Integer.MIN_VALUE / 2;

    public PeaksCaptainEntity(EntityType<? extends PeaksCaptainEntity> type, Level level) {
        super(type, level, DEFAULTS, "cleave", "charge", "rally", "plant", "stagger");
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BANNER_UP, false);
    }

    /** Vrai tant que sa bannière est plantée (il ne la porte plus dans le dos). */
    public boolean bannerUp() {
        return this.entityData.get(BANNER_UP);
    }

    /** La bannière plantée, {@code null} si aucune (tests). */
    public PeaksBannerEntity banner() {
        return this.banner != null && this.banner.isAlive() ? this.banner : null;
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (!bannerUp() && cooled(PLANT)) {
            return PLANT;
        }
        if (ready(CLEAVE, distance)) {
            return CLEAVE;
        }
        if (cooled(RALLY) && allies() < MAX_ALLIES - 1) {
            return RALLY;
        }
        return distance >= 5 && ready(CHARGE, distance) && getSensing().hasLineOfSight(target) ? CHARGE : 0;
    }

    @Override
    protected boolean movesDuring(int slot) {
        return slot == CHARGE;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        switch (slot) {
            case CLEAVE -> {
                warnLine(attack.range(), attack.radius(), attack.windupTicks());
                alert(1.0F);
            }
            case CHARGE -> {
                float length = (float) Math.min(attack.range(), aimDistance() + 3);
                this.charge.aim(getYRot(), length);
                warnLine(length, attack.radius(), attack.windupTicks());
                alert(0.8F);
            }
            case RALLY -> {
                pickSpots();
                for (int i = 0; i < this.spotCount; i++) {
                    hazard(this.spots[i * 3], this.spots[i * 3 + 1], this.spots[i * 3 + 2], HazardEntity.CIRCLE,
                            HazardEntity.RISE, (float) attack.radius(), 0, 0, attack.windupTicks(),
                            attack.windupTicks() + 8, 0, false);
                }
                sound(ModSounds.PEAKS_CAPTAIN_RALLY.get(), 1.0F, 1.0F);
            }
            case PLANT -> {
                float yaw = getYRot() * Mth.DEG_TO_RAD;
                this.plantX = getX() - Mth.sin(yaw) * 1.6;
                this.plantZ = getZ() + Mth.cos(yaw) * 1.6;
                double y = floor(this.plantX, getY(), this.plantZ);
                if (Double.isNaN(y)) {
                    this.plantX = getX();
                    this.plantZ = getZ();
                    y = getY();
                }
                this.plantY = y;
                warnCircle(this.plantX, this.plantY, this.plantZ, attack.radius(), attack.windupTicks(),
                        HazardEntity.WARD);
                sound(SoundEvents.ARMOR_EQUIP_CHAIN.value(), 1.0F, 0.7F);
            }
            case STAGGER -> sound(SoundEvents.ANVIL_LAND, 0.7F, 0.7F);
            default -> {
            }
        }
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        switch (slot) {
            case CLEAVE -> {
                hitAhead(attack.range(), attack.radius(), damage(attack), 0.8);
                swing(1.1F, 0.75F);
            }
            case CHARGE -> {
                this.charge.start(damage(attack), attack.radius(), 1.4);
                sound(ModSounds.PEAKS_STEP.get(), 1.4F, 0.7F);
            }
            case RALLY -> rally();
            case PLANT -> plant();
            default -> {
            }
        }
    }

    @Override
    protected void follow(int slot, EnemyAttack attack, int after) {
        if (slot == CHARGE && this.charge.step() == EnemyCharge.WALL) {
            sound(SoundEvents.ANVIL_LAND, 1.0F, 0.7F);
        }
    }

    @Override
    protected void finish(int slot) {
        this.charge.stop();
    }

    // ---------------------------------------------------------------- bannière

    private void plant() {
        if (!(level() instanceof ServerLevel server) || banner() != null) {
            return;
        }
        PeaksBannerEntity planted = ModEnemies.PEAKS_BANNER.get().create(server);
        if (planted == null) {
            return;
        }
        planted.moveTo(this.plantX, this.plantY, this.plantZ, getYRot(), 0);
        planted.finalizeSpawn(server, server.getCurrentDifficultyAt(planted.blockPosition()),
                MobSpawnType.MOB_SUMMONED, null);
        planted.captain(this);
        if (server.addFreshEntity(planted)) {
            this.banner = planted;
            this.entityData.set(BANNER_UP, true);
            sound(ModSounds.PEAKS_BANNER_PLANT.get(), 1.2F, 1.0F);
        } else {
            planted.discard();
        }
    }

    /** Sa bannière vient d'être abattue : il chancelle, ses alliés perdent leur élan. */
    void bannerDown(PeaksBannerEntity fallen) {
        if (fallen != this.banner) {
            return;
        }
        this.banner = null;
        this.entityData.set(BANNER_UP, false);
        double radius = fallen.attack(PeaksBannerEntity.PULSE).radius();
        for (EnemyEntity ally : level().getEntitiesOfClass(EnemyEntity.class,
                fallen.getBoundingBox().inflate(radius, 3, radius))) {
            ally.removeEffect(MobEffects.DAMAGE_BOOST);
            ally.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        }
        if (isAlive()) {
            begin(STAGGER, null);
            cooldown(PLANT, REPLANT_TICKS);
        }
    }

    /** Vrai pendant le chancellement (fenêtre de contre-attaque). */
    public boolean staggered() {
        return move() == STAGGER;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && this.banner != null) {
            this.banner.fall();
            this.banner = null;
        }
        super.remove(reason);
    }

    // ---------------------------------------------------------------- ralliement

    private void pickSpots() {
        this.spotCount = 0;
        for (int i = 0; i < 6 && this.spotCount < 2; i++) {
            double a = (getYRot() + 60 + i * 137.5) * Mth.DEG_TO_RAD;
            double x = getX() + Math.cos(a) * 3;
            double z = getZ() + Math.sin(a) * 3;
            double y = floor(x, getY(), z);
            if (!Double.isNaN(y)) {
                this.spots[this.spotCount * 3] = x;
                this.spots[this.spotCount * 3 + 1] = y;
                this.spots[this.spotCount * 3 + 2] = z;
                this.spotCount++;
            }
        }
    }

    private void rally() {
        if (this.spotCount == 0 || !(level() instanceof ServerLevel server)) {
            return;
        }
        List<BlockPos> at = new ArrayList<>(this.spotCount);
        for (int i = 0; i < this.spotCount; i++) {
            at.add(BlockPos.containing(this.spots[i * 3], this.spots[i * 3 + 1], this.spots[i * 3 + 2]));
        }
        if (ArcadiaDungeon.combat().summon(this, SQUIRE, at, at.size()) < 0) {
            // Hors partie (commande, auto-test) : renforts non suivis, plafonnés.
            for (int i = 0; i < at.size() && allies() + i < MAX_ALLIES; i++) {
                PeaksSquireEntity squire = ModEnemies.PEAKS_SQUIRE.get().create(server);
                if (squire != null) {
                    BlockPos pos = at.get(i);
                    squire.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, getYRot(), 0);
                    squire.finalizeSpawn(server, server.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null);
                    if (!server.addFreshEntity(squire)) {
                        squire.discard();
                    }
                }
            }
        }
        this.alliesCountedAt = Integer.MIN_VALUE / 2;
    }

    /** Alliés comptés au plus une fois par seconde (requête de zone large). */
    private int allies() {
        if (this.tickCount - this.alliesCountedAt < 20) {
            return this.alliesCount;
        }
        int count = 0;
        for (EnemyEntity enemy : level().getEntitiesOfClass(EnemyEntity.class, getBoundingBox().inflate(24))) {
            if (enemy != this && enemy.isAlive() && !(enemy instanceof PeaksBannerEntity)) {
                count++;
            }
        }
        this.alliesCount = count;
        this.alliesCountedAt = this.tickCount;
        return count;
    }

    @Override
    public float getVoicePitch() {
        return 0.8F;
    }

    @Override
    protected int deathTicks() {
        return 40;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }
}
