package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.core.enemy.EnemyAttack;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;

/**
 * L'arène du boss : son étendue (salle du boss en partie, sinon un carré autour du point d'apparition), la recherche
 * d'un sol libre, et en phase 2 les éruptions qui la rendent dangereuse : à intervalles réguliers, une zone de braises
 * annoncée sous chaque joueur proche et en quelques points au hasard, qui brûle quelques secondes.
 */
final class RegentArena {

    /** Demi-côté de l'arène hors partie. */
    static final int FALLBACK = 12;
    /** Éruptions au hasard en plus de celles sous les joueurs. */
    static final int RANDOM_SPOTS = 4;
    private static final int MAX_PLAYERS = 4;

    private final RegentEntity boss;
    private BoundingBox box;
    private BlockPos home;
    private int timer;
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

    RegentArena(RegentEntity boss) {
        this.boss = boss;
    }

    void set(BoundingBox box) {
        this.box = box;
    }

    BoundingBox box() {
        if (this.box != null) {
            return this.box;
        }
        if (this.home == null) {
            this.home = this.boss.blockPosition();
        }
        return new BoundingBox(this.home.getX() - FALLBACK, this.home.getY() - 4, this.home.getZ() - FALLBACK,
                this.home.getX() + FALLBACK, this.home.getY() + 8, this.home.getZ() + FALLBACK);
    }

    void rememberHome() {
        if (this.home == null) {
            this.home = this.boss.blockPosition();
        }
    }

    /** Premier délai avant une éruption, à l'entrée en phase 2. */
    void arm(int delay) {
        this.timer = delay;
    }

    /** Un tick de phase 2 ; renvoie vrai quand une vague d'éruptions vient d'être annoncée. */
    boolean tick(EnemyAttack eruption) {
        if (--this.timer > 0) {
            return false;
        }
        this.timer = Math.max(20, eruption.cooldownTicks());
        BoundingBox arena = box();
        List<Player> players = this.boss.level().getEntitiesOfClass(Player.class,
                net.minecraft.world.phys.AABB.of(arena).inflate(1));
        int placed = 0;
        for (int i = 0; i < players.size() && placed < MAX_PLAYERS; i++) {
            Player player = players.get(i);
            if (this.boss.canHit(player)) {
                erupt(player.getX(), player.getY(), player.getZ(), eruption);
                placed++;
            }
        }
        for (int i = 0; i < RANDOM_SPOTS; i++) {
            double x = Mth.nextDouble(this.boss.getRandom(), arena.minX() + 1.5, arena.maxX() - 0.5);
            double z = Mth.nextDouble(this.boss.getRandom(), arena.minZ() + 1.5, arena.maxZ() - 0.5);
            double y = floor(x, this.boss.getY(), z);
            if (!Double.isNaN(y)) {
                erupt(x, y, z, eruption);
            }
        }
        this.boss.playSound(SoundEvents.BLAZE_SHOOT, 1.2F, 0.5F);
        this.boss.playSound(SoundEvents.LAVA_AMBIENT, 1.5F, 0.6F);
        return true;
    }

    private void erupt(double x, double y, double z, EnemyAttack eruption) {
        int warn = eruption.windupTicks();
        this.boss.hazard(x, y, z, HazardEntity.CIRCLE, HazardEntity.FLAME, (float) eruption.radius(), 0, 0, warn,
                warn + Math.max(10, eruption.recoverTicks()), this.boss.damage(eruption), true);
    }

    /** Hauteur d'un sol libre près de {@code y} (bloc plein, deux blocs d'air au-dessus), NaN si aucun. */
    double floor(double x, double y, double z) {
        Level level = this.boss.level();
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int top = Mth.floor(y) + 3;
        for (int by = top; by >= top - 8; by--) {
            this.probe.set(bx, by - 1, bz);
            if (!level.getBlockState(this.probe).isFaceSturdy(level, this.probe, net.minecraft.core.Direction.UP)) {
                continue;
            }
            this.probe.set(bx, by, bz);
            boolean free = level.getBlockState(this.probe).getCollisionShape(level, this.probe).isEmpty();
            this.probe.set(bx, by + 1, bz);
            free &= level.getBlockState(this.probe).getCollisionShape(level, this.probe).isEmpty();
            if (free) {
                return by;
            }
        }
        return Double.NaN;
    }
}
