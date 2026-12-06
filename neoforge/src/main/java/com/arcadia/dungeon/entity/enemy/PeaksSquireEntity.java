package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Écuyer de roche, la piétaille des Cimes. Trois gestes annoncés au sol :
 * <ul>
 *   <li>taille : bande courte devant lui ;</li>
 *   <li>fauchage (après deux tailles) : large bande devant lui, plus lente à venir ;</li>
 *   <li>fente (cible entre 3,5 et 7 blocs) : ligne tracée, course courte, sonné contre un mur.</li>
 * </ul>
 */
public final class PeaksSquireEntity extends PeaksEntity {

    public static final int SLASH = 1;
    public static final int CLEAVE = 2;
    public static final int LUNGE = 3;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:peaks_squire",
            24, 5, 5, 0.27, 0.2, 24, List.of(
            new EnemyAttack("slash", 11, 12, 14, 2.8, 0.9, 1.0),
            new EnemyAttack("cleave", 17, 16, 50, 2.8, 2.0, 1.3),
            new EnemyAttack("lunge", 14, 18, 120, 7, 0.8, 1.1)));

    private final EnemyCharge charge = new EnemyCharge(this, 0.6);
    private int slashes;

    public PeaksSquireEntity(EntityType<? extends PeaksSquireEntity> type, Level level) {
        super(type, level, DEFAULTS, EnemyAttackNames.PEAKS_SQUIRE);
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (distance >= 3.5 && ready(LUNGE, distance) && getSensing().hasLineOfSight(target)) {
            return LUNGE;
        }
        if (this.slashes >= 2 && ready(CLEAVE, distance)) {
            return CLEAVE;
        }
        return ready(SLASH, distance) ? SLASH : 0;
    }

    @Override
    protected boolean movesDuring(int slot) {
        return slot == LUNGE;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        switch (slot) {
            case SLASH -> {
                this.slashes++;
                warnLine(attack.range(), attack.radius(), attack.windupTicks());
                alert(1.1F);
            }
            case CLEAVE -> {
                this.slashes = 0;
                warnLine(attack.range(), attack.radius(), attack.windupTicks());
                alert(0.9F);
                sound(SoundEvents.GRINDSTONE_USE, 0.5F, 0.8F);
            }
            case LUNGE -> {
                float length = (float) Math.min(attack.range(), aimDistance() + 1.5);
                this.charge.aim(getYRot(), length);
                warnLine(length, attack.radius(), attack.windupTicks());
                alert(0.8F);
            }
            default -> {
            }
        }
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        switch (slot) {
            case SLASH -> {
                hitAhead(attack.range(), attack.radius(), damage(attack), 0.4);
                swing(1.0F, 0.9F);
            }
            case CLEAVE -> {
                hitAhead(attack.range(), attack.radius(), damage(attack), 0.9);
                swing(1.1F, 0.7F);
            }
            case LUNGE -> {
                this.charge.start(damage(attack), attack.radius(), 0.8);
                swing(1.0F, 1.2F);
            }
            default -> {
            }
        }
    }

    @Override
    protected void follow(int slot, EnemyAttack attack, int after) {
        if (slot == LUNGE && this.charge.step() == EnemyCharge.WALL) {
            sound(SoundEvents.ANVIL_LAND, 0.6F, 1.0F);
        }
    }

    @Override
    protected void finish(int slot) {
        this.charge.stop();
    }
}
