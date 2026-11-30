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
 * Arbalétrier à ressort : garde ses distances, épaule, trace une ligne de visée fine vers le point où se tenait sa
 * cible, puis tire un carreau sur cette ligne. Bouger pendant la visée suffit à l'esquiver.
 */
public final class MarksmanEntity extends EnemyEntity {

    public static final int SHOT = 1;
    /** Hauteur du carreau au départ, au-dessus des pieds. */
    public static final float MUZZLE_HEIGHT = 1.35F;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:sanctum_marksman",
            18, 4, 2, 0.24, 0.0, 28, List.of(
            new EnemyAttack("shot", 22, 10, 26, 18, 0.3, 1.0)));

    public MarksmanEntity(EntityType<? extends MarksmanEntity> type, Level level) {
        super(type, level, DEFAULTS, "shot");
    }

    @Override
    protected double preferredDistance() {
        return 9;
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        return distance >= 2.5 && ready(SHOT, distance) && getSensing().hasLineOfSight(target) ? SHOT : 0;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        // Visée sur la poitrine, figée : la ligne annonce exactement le trajet du carreau.
        this.aimY += 1.0;
        float length = (float) Math.min(attack.range(), aimDistance() + 1.5);
        hazard(getX(), getY(), getZ(), HazardEntity.LINE, HazardEntity.AIM, (float) attack.radius(), length, aimYaw(),
                attack.windupTicks(), attack.windupTicks() + 2, 0, false);
        sound(ModSounds.TELEGRAPH.get(), 0.6F, 1.0F);
        sound(SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), 0.7F, 0.7F);
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        double x = getX() - Mth.sin(yaw) * 0.6;
        double z = getZ() + Mth.cos(yaw) * 0.6;
        bolt(x, getY() + MUZZLE_HEIGHT, z, this.aimX, this.aimY, this.aimZ, 1.3, damage(attack), BoltEntity.COPPER);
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
