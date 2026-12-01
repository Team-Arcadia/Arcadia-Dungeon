package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.core.enemy.EnemyAttack;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Gestes de phase 2 du régent, à part pour garder sa classe lisible :
 * <ul>
 *   <li>bond : il se ramasse, un cercle de braises marque l'endroit où il retombera (là où se tenait la cible), il
 *   saute en cloche et frappe le disque à l'atterrissage ;</li>
 *   <li>croix des rouages : quatre bandes de braises en croix depuis lui, puis, dès qu'elles éclatent, quatre autres
 *   en diagonale : on se place entre les branches, puis on bouge encore.</li>
 * </ul>
 */
public final class RegentMoves {

    /** Bond : durée du vol après l'anticipation, hauteur de la cloche (taille 1). */
    public static final int LEAP_AIR = 14;
    static final double LEAP_HEIGHT = 3.5;
    /** Croix : longueur des branches, délai de la seconde croix après la première. */
    static final float CROSS_LENGTH = 10F;
    public static final int CROSS_SECOND = 14;

    private final RegentEntity regent;
    private double fromX;
    private double fromY;
    private double fromZ;

    RegentMoves(RegentEntity regent) {
        this.regent = regent;
    }

    // ---------------------------------------------------------------- bond

    void leapWindup(EnemyAttack attack, double x, double y, double z, float yaw) {
        int warn = attack.windupTicks() + LEAP_AIR;
        this.regent.hazard(x, y, z, HazardEntity.CIRCLE, HazardEntity.FLAME, (float) attack.radius(), 0, yaw, warn,
                warn + 4, 0, false);
        this.regent.sound(SoundEvents.RAVAGER_ROAR, 1.2F, 0.8F);
        this.regent.sound(SoundEvents.PISTON_CONTRACT, 1.2F, 0.4F);
    }

    void leapStart() {
        this.fromX = this.regent.getX();
        this.fromY = this.regent.getY();
        this.fromZ = this.regent.getZ();
        this.regent.sound(SoundEvents.PISTON_EXTEND, 1.5F, 0.4F);
        this.regent.sound(SoundEvents.IRON_GOLEM_STEP, 2.0F, 0.5F);
    }

    /** Un tick du vol ; à {@link #LEAP_AIR}, l'atterrissage frappe le disque annoncé. */
    void leapStep(EnemyAttack attack, int after, double x, double y, double z) {
        if (after > LEAP_AIR) {
            return;
        }
        float f = after / (float) LEAP_AIR;
        double h = Math.sin(Math.PI * f) * LEAP_HEIGHT * this.regent.getScale();
        this.regent.setDeltaMovement(0, 0, 0);
        this.regent.setPos(Mth.lerp(f, this.fromX, x), Mth.lerp(f, this.fromY, y) + h, Mth.lerp(f, this.fromZ, z));
        if (after < LEAP_AIR) {
            return;
        }
        // Retombé dans un mur (cible sur une corniche) : on recule sur la trajectoire jusqu'à un point libre.
        for (int i = 1; i <= 8 && !this.regent.level().noCollision(this.regent); i++) {
            double g = 1 - i / 8.0;
            this.regent.setPos(Mth.lerp(g, this.fromX, x), Mth.lerp(g, this.fromY, y), Mth.lerp(g, this.fromZ, z));
        }
        this.regent.hitCircle(x, y, z, attack.radius(), this.regent.damage(attack), 1.4);
        this.regent.sound(SoundEvents.GENERIC_EXPLODE.value(), 1.2F, 0.6F);
        this.regent.sound(SoundEvents.ANVIL_LAND, 1.2F, 0.4F);
    }

    // ---------------------------------------------------------------- croix

    void crossWindup(EnemyAttack attack, float yaw) {
        cross(attack, yaw, attack.windupTicks());
        this.regent.sound(SoundEvents.BELL_BLOCK, 1.2F, 0.6F);
        this.regent.sound(SoundEvents.BLAZE_AMBIENT, 1.0F, 0.5F);
    }

    void crossStrike(EnemyAttack attack, float yaw) {
        cross(attack, yaw + 45, CROSS_SECOND);
        this.regent.sound(SoundEvents.BLAZE_SHOOT, 1.2F, 0.5F);
        this.regent.sound(SoundEvents.BELL_RESONATE, 0.8F, 1.2F);
    }

    private void cross(EnemyAttack attack, float yaw, int warn) {
        float length = CROSS_LENGTH * this.regent.getScale();
        for (int i = 0; i < 4; i++) {
            this.regent.hazard(this.regent.getX(), this.regent.getY(), this.regent.getZ(), HazardEntity.LINE,
                    HazardEntity.FLAME, (float) attack.radius(), length, yaw + i * 90, warn, warn + 4,
                    this.regent.damage(attack), false);
        }
    }
}
