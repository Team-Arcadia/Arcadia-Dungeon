package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.perf.Probe;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * IA de combat simple et lisible : s'approcher (ou garder sa distance pour les tireurs), regarder la cible, lancer
 * l'attaque que l'ennemi choisit, puis rester planté pendant l'anticipation et la reprise. Sans allocation par tick.
 */
final class EnemyCombatGoal extends Goal {

    private static final int REPATH = 10;

    private final EnemyEntity enemy;
    private int repath;

    EnemyCombatGoal(EnemyEntity enemy) {
        this.enemy = enemy;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.enemy.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse() || this.enemy.busy();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        this.enemy.getNavigation().stop();
    }

    @Override
    public void tick() {
        int probe = Probe.enter(Probe.Site.ENEMY_GOAL);
        try {
            probedTick();
        } finally {
            Probe.exit(probe);
        }
    }

    private void probedTick() {
        if (this.enemy.busy()) {
            this.enemy.getNavigation().stop();
            return;
        }
        LivingEntity target = this.enemy.getTarget();
        if (target == null) {
            return;
        }
        this.enemy.getLookControl().setLookAt(target, 30F, 30F);
        double distance = Math.sqrt(this.enemy.distanceToSqr(target));
        if (this.enemy.canStart()) {
            int slot = this.enemy.choose(target, distance);
            if (slot > 0) {
                this.enemy.begin(slot, target);
                return;
            }
        }
        if (--this.repath > 0) {
            return;
        }
        this.repath = REPATH;
        double keep = this.enemy.preferredDistance();
        boolean sees = this.enemy.getSensing().hasLineOfSight(target);
        if (keep <= 0 || distance > keep + 2 || !sees) {
            this.enemy.getNavigation().moveTo(target, 1.0);
        } else if (distance < keep - 3) {
            double dx = this.enemy.getX() - target.getX();
            double dz = this.enemy.getZ() - target.getZ();
            double length = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
            this.enemy.getNavigation().moveTo(this.enemy.getX() + dx / length * 4, this.enemy.getY(),
                    this.enemy.getZ() + dz / length * 4, 1.1);
        } else {
            this.enemy.getNavigation().stop();
        }
    }
}
