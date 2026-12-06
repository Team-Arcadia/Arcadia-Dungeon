package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Golem de minerai, élite : lent, il contrôle la zone en lançant des rochers. Trois gestes :
 * <ul>
 *   <li>lancer (cible à plus de 5 blocs, en vue) : il arrache un rocher, un disque marque le point de chute (là où
 *   se tenait la cible), le rocher part à la fin de l'anticipation et s'écrase {@value #FLIGHT} ticks après ;</li>
 *   <li>pluie de rochers : trois rochers, un sur la cible et deux de part et d'autre, lancés à
 *   {@value #BARRAGE_STEP} ticks d'écart, chacun avec son disque ; leurs gravats gardent la zone dangereuse
 *   {@value #RUBBLE_TICKS} ticks : il faut bouger, et l'endroit reste fermé ;</li>
 *   <li>séisme (cible à moins de 4 blocs) : disque autour de lui.</li>
 * </ul>
 */
public final class PeaksGolemEntity extends PeaksEntity {

    public static final int HURL = 1;
    public static final int BARRAGE = 2;
    public static final int QUAKE = 3;

    /** Vol d'un rocher lancé, en ticks. */
    public static final int FLIGHT = 14;
    public static final int BARRAGE_STEP = 6;
    public static final int BARRAGE_ROCKS = 3;
    public static final int RUBBLE_TICKS = 60;
    /** Écart des rochers latéraux de la pluie, en blocs. */
    static final double BARRAGE_SPREAD = 3.5;
    /** Hauteur du poing levé, au-dessus des pieds (taille 1). */
    public static final float HAND_HEIGHT = 2.9F;

    public static final EnemyDefinition DEFAULTS = new EnemyDefinition("arcadia_dungeon:peaks_golem",
            90, 8, 10, 0.18, 1.0, 32, List.of(
            new EnemyAttack("hurl", 18, 16, 70, 18, 2.2, 1.0),
            new EnemyAttack("barrage", 22, 28, 220, 18, 2.0, 0.8),
            new EnemyAttack("quake", 22, 18, 60, 4.0, 4.0, 1.3)));

    public PeaksGolemEntity(EntityType<? extends PeaksGolemEntity> type, Level level) {
        super(type, level, DEFAULTS, EnemyAttackNames.PEAKS_GOLEM);
    }

    @Override
    protected int choose(LivingEntity target, double distance) {
        if (ready(QUAKE, distance)) {
            return QUAKE;
        }
        if (distance < 5 || !getSensing().hasLineOfSight(target)) {
            return 0;
        }
        if (ready(BARRAGE, distance)) {
            return BARRAGE;
        }
        return ready(HURL, distance) ? HURL : 0;
    }

    @Override
    protected void windup(int slot, EnemyAttack attack) {
        switch (slot) {
            case HURL -> {
                // Le disque est posé dès maintenant ; le rocher (image seule) part à la fin de l'anticipation.
                hazard(this.aimX, this.aimY, this.aimZ, HazardEntity.CIRCLE, HazardEntity.ROCK,
                        (float) attack.radius(), 0, 0, attack.windupTicks() + FLIGHT,
                        attack.windupTicks() + FLIGHT + 4, damage(attack), false);
                sound(ModSounds.PEAKS_ROCK_CRACK.get(), 1.0F, 1.0F);
            }
            case BARRAGE -> {
                for (int i = 0; i < BARRAGE_ROCKS; i++) {
                    int warn = attack.windupTicks() + FLIGHT + i * BARRAGE_STEP;
                    hazard(barrageX(i), this.aimY, barrageZ(i), HazardEntity.CIRCLE, HazardEntity.ROCK,
                            (float) attack.radius(), 0, 0, warn, warn + RUBBLE_TICKS, damage(attack), true);
                }
                sound(ModSounds.PEAKS_ROCK_CRACK.get(), 1.0F, 0.8F);
            }
            case QUAKE -> {
                warnCircle(getX(), getY(), getZ(), attack.radius(), attack.windupTicks(), HazardEntity.DANGER);
                alert(0.6F);
            }
            default -> {
            }
        }
    }

    /** Rocher {@code i} de la pluie : 0 sur la cible, 1 et 2 de part et d'autre de la ligne de tir. */
    private double barrageX(int i) {
        float yaw = aimYaw() * Mth.DEG_TO_RAD;
        return this.aimX + (i == 0 ? 0 : (i == 1 ? 1 : -1) * Mth.cos(yaw) * BARRAGE_SPREAD);
    }

    private double barrageZ(int i) {
        float yaw = aimYaw() * Mth.DEG_TO_RAD;
        return this.aimZ + (i == 0 ? 0 : (i == 1 ? 1 : -1) * Mth.sin(yaw) * BARRAGE_SPREAD);
    }

    @Override
    protected void strike(int slot, EnemyAttack attack) {
        switch (slot) {
            case HURL -> throwRock(this.aimX, this.aimZ, attack.radius());
            case BARRAGE -> throwRock(barrageX(0), barrageZ(0), attack.radius());
            case QUAKE -> {
                hitCircle(getX(), getY(), getZ(), attack.radius(), damage(attack), 1.4);
                sound(ModSounds.PEAKS_ROCK_IMPACT.get(), 1.0F, 0.8F);
            }
            default -> {
            }
        }
    }

    @Override
    protected void follow(int slot, EnemyAttack attack, int after) {
        if (slot == BARRAGE && after % BARRAGE_STEP == 0 && after / BARRAGE_STEP < BARRAGE_ROCKS) {
            int i = after / BARRAGE_STEP;
            throwRock(barrageX(i), barrageZ(i), attack.radius());
        }
    }

    /** L'image du rocher en vol, du poing levé au disque déjà annoncé (les dégâts viennent du disque). */
    private void throwRock(double x, double z, double radius) {
        if (level() instanceof net.minecraft.server.level.ServerLevel server) {
            PeaksRockEntity rock = ModEnemies.PEAKS_ROCK.get().create(server);
            if (rock != null) {
                rock.setup(getX(), getY() + HAND_HEIGHT * getScale(), getZ(), x, this.aimY, z, FLIGHT,
                        (float) Math.max(0.5, radius * 0.6));
                server.addFreshEntity(rock);
            }
        }
        sound(ModSounds.PEAKS_ROCK_THROW.get(), 1.0F, 0.9F + this.random.nextFloat() * 0.2F);
    }

    @Override
    protected float stepVolume() {
        return 1.0F;
    }

    @Override
    public float getVoicePitch() {
        return 0.6F;
    }

    @Override
    protected int deathTicks() {
        return 30;
    }
}
