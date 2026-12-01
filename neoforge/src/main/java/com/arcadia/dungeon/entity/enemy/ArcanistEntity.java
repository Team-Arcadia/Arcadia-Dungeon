package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Arcaniste : reste en retrait. Quatre gestes, chacun annoncé avant de toucher :
 * <ul>
 *   <li>glyphe : cercle sous la cible qui éclate un temps après (on le voit se remplir) ;</li>
 *   <li>soin : un allié blessé à portée (glyphe vert sur lui, puis soin et garde) ; ne vise que les ennemis du mod ;</li>
 *   <li>orbe guidé : ligne violette vers la cible, puis un orbe lent qui s'infléchit vers elle (angle borné : on le
 *   sème en courant de côté) ;</li>
 *   <li>saut de phase (cible à moins de 3,5 blocs) : cercle de décharge sous lui et marque d'arrivée à 6 blocs ; il
 *   disparaît dans un éclat, la décharge frappe qui est resté dans le cercle.</li>
 * </ul>
 */
public final class ArcanistEntity extends EnemyEntity {

    public static final int GLYPH = 1;
    public static final int MEND = 2;
    public static final int SEEKER = 3;
    public static final int BLINK = 4;
    /** Distance du saut de phase. */
    public static final double BLINK_DISTANCE = 6;
    /** Inflexion de l'orbe guidé par tick (part de sa vitesse). */
    static final double SEEKER_TURN = 0.09;
    /** Le glyphe éclate ce délai après la fin du geste : le temps de sortir du cercle. */
    static final int GLYPH_LEAD = 8;
    private static final float WOUNDED = 0.7F;
    private static final int SCAN = 20;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:sanctum_arcanist",
            20, 6, 1, 0.23, 0.0, 26, List.of(
            new EnemyAttack("glyph", 26, 14, 50, 14, 2.4, 1.2),
            new EnemyAttack("mend", 20, 10, 140, 10, 1.0, 0.25),
            new EnemyAttack("seeker", 20, 12, 70, 16, 0.4, 0.9),
            new EnemyAttack("blink", 14, 10, 120, 3.5, 2.0, 0.6)));

    private EnemyEntity patient;
    private boolean blinkFound;
    private double blinkX;
    private double blinkY;
    private double blinkZ;
    private int scan;

    public ArcanistEntity(EntityType<? extends ArcanistEntity> type, Level level) {
        super(type, level, DEFAULTS, "glyph", "mend", "seeker", "blink");
    }

    @Override
    protected double preferredDistance() {
        return 8;
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (cooled(MEND) && --this.scan <= 0) {
            this.scan = SCAN;
            this.patient = wounded(attack(MEND).range());
            if (this.patient != null) {
                return MEND;
            }
        }
        if (distance < 3.5 && ready(BLINK, distance) && findBlink(target.getX(), target.getZ())) {
            return BLINK;
        }
        if (!getSensing().hasLineOfSight(target)) {
            return 0;
        }
        if (ready(GLYPH, distance)) {
            return GLYPH;
        }
        return distance >= 3 && ready(SEEKER, distance) ? SEEKER : 0;
    }

    /** Cherche un point libre à {@link #BLINK_DISTANCE} blocs, à l'opposé de (x, z) d'abord. */
    private boolean findBlink(double fromX, double fromZ) {
        double base = Math.atan2(getZ() - fromZ, getX() - fromX);
        for (int i = 0; i < 7; i++) {
            double a = base + (i == 0 ? 0 : ((i + 1) / 2) * 0.7 * (i % 2 == 0 ? -1 : 1));
            double x = getX() + Math.cos(a) * BLINK_DISTANCE;
            double z = getZ() + Math.sin(a) * BLINK_DISTANCE;
            for (int dy = 0; dy <= 2; dy++) {
                double y = Math.floor(getY()) + (dy == 2 ? -1 : dy);
                if (standable(x, y, z)) {
                    this.blinkFound = true;
                    this.blinkX = x;
                    this.blinkY = y;
                    this.blinkZ = z;
                    return true;
                }
            }
        }
        this.blinkFound = false;
        return false;
    }

    private boolean standable(double x, double y, double z) {
        BlockPos below = BlockPos.containing(x, y - 0.5, z);
        return level().getBlockState(below).isFaceSturdy(level(), below, Direction.UP)
                && level().noCollision(this, getBoundingBox().move(x - getX(), y - getY(), z - getZ()));
    }

    /** Point d'arrivée du saut de phase, s'il y en a un (tests). */
    public Vec3 blinkTarget() {
        return this.blinkFound ? new Vec3(this.blinkX, this.blinkY, this.blinkZ) : null;
    }

    /** Soigne cet allié tout de suite s'il est blessé et que le soin est prêt (tests, auto-test). */
    public boolean mend(EnemyEntity ally) {
        if (!canStart() || !cooled(MEND) || ally == null || ally == this || !ally.isAlive()) {
            return false;
        }
        this.patient = ally;
        beginAt(MEND, null, ally.getX(), ally.getY(), ally.getZ());
        return true;
    }

    private EnemyEntity wounded(double range) {
        EnemyEntity best = null;
        for (EnemyEntity ally : level().getEntitiesOfClass(EnemyEntity.class, getBoundingBox().inflate(range))) {
            if (ally != this && ally.isAlive() && ally.getHealth() < ally.getMaxHealth() * WOUNDED
                    && (best == null || ally.getHealth() / ally.getMaxHealth() < best.getHealth() / best.getMaxHealth())) {
                best = ally;
            }
        }
        return best;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        if (slot == SEEKER) {
            this.aimY += 1.0;
            float length = (float) Math.min(attack.range(), aimDistance() + 1);
            hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.ARCANE, (float) attack.radius(), length,
                    aimYaw(), attack.windupTicks(), attack.windupTicks() + 2, 0, false);
            sound(ModSounds.TELEGRAPH.get(), 0.6F, 1.5F);
            sound(SoundEvents.AMETHYST_CLUSTER_PLACE, 0.8F, 0.7F);
        } else if (slot == BLINK) {
            findBlink(this.aimX, this.aimZ);
            hazard(getX(), getY(), getZ(), HazardEntity.CIRCLE, HazardEntity.ARCANE, (float) attack.radius(), 0,
                    getYRot(), attack.windupTicks(), attack.windupTicks() + 6, damage(attack), false);
            if (this.blinkFound) {
                hazard(this.blinkX, this.blinkY, this.blinkZ, HazardEntity.CIRCLE, HazardEntity.MEND, 0.8F, 0,
                        getYRot(), attack.windupTicks(), attack.windupTicks() + 4, 0, false);
            }
            sound(ModSounds.TELEGRAPH.get(), 0.7F, 1.7F);
            sound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 1.4F);
        } else if (slot == GLYPH) {
            int warn = attack.windupTicks() + GLYPH_LEAD;
            hazard(this.aimX, this.aimY, this.aimZ, HazardEntity.CIRCLE, HazardEntity.ARCANE, (float) attack.radius(), 0,
                    getYRot(), warn, warn + 10, damage(attack), false);
            sound(ModSounds.TELEGRAPH.get(), 0.7F, 1.3F);
        } else if (this.patient != null) {
            this.aimX = this.patient.getX();
            this.aimY = this.patient.getY();
            this.aimZ = this.patient.getZ();
            hazard(this.aimX, this.aimY, this.aimZ, HazardEntity.CIRCLE, HazardEntity.MEND, (float) attack.radius(), 0,
                    getYRot(), attack.windupTicks(), attack.windupTicks() + 12, 0, false);
            sound(SoundEvents.EVOKER_PREPARE_WOLOLO, 0.7F, 1.5F);
        }
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        if (slot == GLYPH) {
            sound(ModSounds.CASTER_CAST.get(), 1.0F, 1.0F);
            return;
        }
        if (slot == SEEKER) {
            float yaw = getYRot() * Mth.DEG_TO_RAD;
            BoltEntity orb = bolt(getX() - Mth.sin(yaw) * 0.7, getY() + 1.6, getZ() + Mth.cos(yaw) * 0.7, this.aimX,
                    this.aimY, this.aimZ, 0.42, damage(attack), BoltEntity.ARCANE);
            if (orb != null && this.victim != null) {
                orb.seek(this.victim, SEEKER_TURN);
            }
            sound(ModSounds.CASTER_CAST.get(), 1.0F, 1.4F);
            sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 1.2F);
            return;
        }
        if (slot == BLINK) {
            sound(SoundEvents.ENDERMAN_TELEPORT, 0.8F, 1.3F);
            if (this.blinkFound) {
                this.blinkFound = false;
                teleportTo(this.blinkX, this.blinkY, this.blinkZ);
                sound(SoundEvents.AMETHYST_BLOCK_BREAK, 1.0F, 1.4F);
            }
            return;
        }
        EnemyEntity ally = this.patient;
        this.patient = null;
        if (ally != null && ally.isAlive() && ally.distanceToSqr(this) <= attack.range() * attack.range() * 1.5) {
            ally.heal((float) (ally.getMaxHealth() * attack.damage()));
            ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0));
            sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.8F);
            ally.playSound(SoundEvents.BEACON_POWER_SELECT, 0.6F, 1.6F);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.AMETHYST_BLOCK_RESONATE;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.AMETHYST_BLOCK_BREAK;
    }

    @Override
    protected SoundEvent stepSound() {
        return SoundEvents.WOOL_STEP;
    }
}
