package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Arbalétrier à ressort : garde ses distances. Trois gestes, chacun annoncé avant de toucher :
 * <ul>
 *   <li>tir visé : ligne de visée fine vers le point où se tenait sa cible, puis un carreau sur cette ligne ;</li>
 *   <li>salve en éventail (une fois sur deux, de loin) : trois lignes ouvertes sur 30°, puis trois carreaux ;</li>
 *   <li>recul et piège (cible à moins de 4 blocs) : il arme un piège à ressort sous ses pieds (cercle qui se remplit),
 *   bondit en arrière, et le piège claque derrière lui.</li>
 * </ul>
 * Bouger pendant la visée suffit à esquiver.
 */
public final class MarksmanEntity extends EnemyEntity {

    public static final int SHOT = 1;
    public static final int FAN = 2;
    public static final int RETREAT = 3;
    /** Ouverture totale de la salve, en degrés. */
    public static final float FAN_SPREAD = 30F;
    public static final int FAN_BOLTS = 3;
    /** Le piège claque ce délai après le bond. */
    public static final int TRAP_ARM = 16;
    /** Hauteur du carreau au départ, au-dessus des pieds. */
    public static final float MUZZLE_HEIGHT = 1.35F;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:sanctum_marksman",
            18, 4, 2, 0.24, 0.0, 28, List.of(
            new EnemyAttack("shot", 22, 10, 26, 18, 0.3, 1.0),
            new EnemyAttack("fan", 26, 12, 90, 14, 0.3, 0.7),
            new EnemyAttack("retreat", 10, 14, 120, 4, 1.6, 1.0)));

    private boolean fanNext;

    public MarksmanEntity(EntityType<? extends MarksmanEntity> type, Level level) {
        super(type, level, DEFAULTS, EnemyAttackNames.MARKSMAN);
    }

    @Override
    protected double preferredDistance() {
        return 9;
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (distance < 4 && ready(RETREAT, distance)) {
            return RETREAT;
        }
        if (distance < 2.5 || !getSensing().hasLineOfSight(target)) {
            return 0;
        }
        if (this.fanNext && distance >= 4 && ready(FAN, distance)) {
            this.fanNext = false;
            return FAN;
        }
        if (ready(SHOT, distance)) {
            this.fanNext = true;
            return SHOT;
        }
        return 0;
    }

    @Override
    protected boolean movesDuring(int slot) {
        return slot == RETREAT;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        if (slot == RETREAT) {
            int warn = attack.windupTicks() + TRAP_ARM;
            hazard(getX(), getY(), getZ(), HazardEntity.CIRCLE, HazardEntity.DANGER, (float) attack.radius(), 0,
                    getYRot(), warn, warn + 4, damage(attack), false);
            sound(ModSounds.TELEGRAPH.get(), 0.6F, 1.3F);
            sound(SoundEvents.CROSSBOW_LOADING_START.value(), 0.8F, 0.6F);
            sound(SoundEvents.TRIPWIRE_ATTACH, 0.8F, 0.8F);
            return;
        }
        // Visée sur la poitrine, figée : la ligne annonce exactement le trajet du carreau.
        this.aimY += 1.0;
        float length = (float) Math.min(attack.range(), aimDistance() + 1.5);
        int count = slot == FAN ? FAN_BOLTS : 1;
        for (int i = 0; i < count; i++) {
            hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.AIM, (float) attack.radius(), length,
                    aimYaw() + spread(i, count), attack.windupTicks(), attack.windupTicks() + 2, 0, false);
        }
        sound(ModSounds.TELEGRAPH.get(), 0.6F, slot == FAN ? 0.8F : 1.0F);
        sound(SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), 0.7F, slot == FAN ? 0.5F : 0.7F);
    }

    static float spread(int i, int count) {
        return count <= 1 ? 0 : -FAN_SPREAD / 2 + FAN_SPREAD * i / (count - 1);
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        if (slot == RETREAT) {
            // Bond en arrière, à l'opposé du point visé : le piège reste où il se tenait.
            double dx = getX() - this.aimX;
            double dz = getZ() - this.aimZ;
            double length = Math.sqrt(dx * dx + dz * dz);
            if (length < 1e-3) {
                float yaw = getYRot() * Mth.DEG_TO_RAD;
                dx = Mth.sin(yaw);
                dz = -Mth.cos(yaw);
                length = 1;
            }
            setDeltaMovement(dx / length * 0.85, 0.42, dz / length * 0.85);
            this.hasImpulse = true;
            sound(SoundEvents.PISTON_EXTEND, 0.8F, 1.4F);
            sound(SoundEvents.CROSSBOW_QUICK_CHARGE_1.value(), 0.7F, 0.8F);
            return;
        }
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        double x = getX() - Mth.sin(yaw) * 0.6;
        double z = getZ() + Mth.cos(yaw) * 0.6;
        double y = getY() + MUZZLE_HEIGHT;
        if (slot == FAN) {
            double reach = Math.max(4, aimDistance());
            for (int i = 0; i < FAN_BOLTS; i++) {
                float a = (aimYaw() + spread(i, FAN_BOLTS)) * Mth.DEG_TO_RAD;
                bolt(x, y, z, getX() - Mth.sin(a) * reach, this.aimY, getZ() + Mth.cos(a) * reach, 1.2,
                        damage(attack), BoltEntity.COPPER);
            }
            sound(SoundEvents.CROSSBOW_SHOOT, 1.0F, 0.6F);
            sound(SoundEvents.DISPENSER_LAUNCH, 0.7F, 1.1F);
            return;
        }
        bolt(x, y, z, this.aimX, this.aimY, this.aimZ, 1.3, damage(attack), BoltEntity.COPPER);
        sound(SoundEvents.CROSSBOW_SHOOT, 1.0F, 0.8F);
        sound(SoundEvents.DISPENSER_LAUNCH, 0.5F, 1.4F);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 1.8F + (this.random.nextFloat() - 0.5F) * 0.2F;
    }

    @Override
    protected float getSoundVolume() {
        return 0.5F;
    }

    @Override
    protected SoundEvent stepSound() {
        return SoundEvents.CHAIN_STEP;
    }

    @Override
    protected float stepVolume() {
        return 0.3F;
    }
}
