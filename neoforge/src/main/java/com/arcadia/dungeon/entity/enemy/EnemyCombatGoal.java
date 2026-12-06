package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.server.ServerSettings;
import com.arcadia.dungeon.world.BuildBudget;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * IA de combat simple et lisible : s'approcher (ou garder sa distance pour les tireurs), regarder la cible, lancer
 * l'attaque que l'ennemi choisit, puis rester planté pendant l'anticipation et la reprise. Sans allocation par tick.
 */
final class EnemyCombatGoal extends Goal {

    /** Recalcul du chemin seulement si la cible s'est éloignée de plus de 1,5 bloc du dernier but. */
    private static final double MOVED_SQR = 1.5 * 1.5;

    private final EnemyEntity enemy;
    private int repath;
    /** Vrai quand la navigation n'offre aucun chemin utile : on marche droit vers la cible en vue. */
    private boolean direct;
    private double goalX = Double.NaN;
    private double goalY;
    private double goalZ;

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
    public void start() {
        // Premier chemin décalé par entité : une vague posée d'un coup ne cherche pas tous ses chemins au même tick.
        this.repath = 1 + Math.floorMod(this.enemy.getId(), BuildBudget.repathTicks());
        this.goalX = Double.NaN;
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
        // Décision d'attaque tous les aiIntervalTicks (réglage serveur), décalée par entité.
        int interval = ServerSettings.aiIntervalTicks();
        if (this.enemy.canStart() && (interval <= 1 || (this.enemy.tickCount + this.enemy.getId()) % interval == 0)) {
            int slot = this.enemy.choose(target, distance);
            if (slot > 0) {
                this.enemy.begin(slot, target);
                return;
            }
        }
        // Guidage direct (aucun chemin utile) : la consigne de déplacement est renouvelée chaque tick.
        if (this.direct) {
            if (this.enemy.getSensing().hasLineOfSight(target) && distance > Math.max(2, this.enemy.preferredDistance())
                    && groundAhead(target)) {
                this.enemy.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1.0);
            } else {
                this.direct = false;
            }
        }
        if (--this.repath > 0) {
            return;
        }
        this.repath = BuildBudget.repathTicks();
        double keep = this.enemy.preferredDistance();
        boolean sees = this.enemy.getSensing().hasLineOfSight(target);
        if (keep <= 0 || distance > this.enemy.approachBeyond() || !sees) {
            // Chemin encore bon (cible presque immobile, chemin en cours) : pas de nouvelle recherche.
            if (this.enemy.getNavigation().isDone() || Double.isNaN(this.goalX)
                    || target.distanceToSqr(this.goalX, this.goalY, this.goalZ) > MOVED_SQR) {
                boolean found = this.enemy.getNavigation().moveTo(target, 1.0);
                net.minecraft.world.level.pathfinder.Path path = this.enemy.getNavigation().getPath();
                // Sans chemin, ou chemin qui s'arrête loin de la cible : guidage direct si elle est en vue.
                boolean useless = !found || path == null
                        || (path.getEndNode() != null && path.getEndNode().distanceTo(target.blockPosition()) > 3F + this.enemy.getBbWidth());
                // Réservé aux gros corps (audit M-6) : les autres gardent la navigation vanilla, sans marcher au vide.
                this.direct = useless && sees && BigBodyNavigation.big(this.enemy) && groundAhead(target);
                if (this.direct) {
                    this.enemy.getNavigation().stop();
                    this.enemy.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1.0);
                }
                this.goalX = target.getX();
                this.goalY = target.getY();
                this.goalZ = target.getZ();
            }
            return;
        }
        this.goalX = Double.NaN;
        if (distance < this.enemy.retreatBelow()) {
            double dx = this.enemy.getX() - target.getX();
            double dz = this.enemy.getZ() - target.getZ();
            double length = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
            this.enemy.getNavigation().moveTo(this.enemy.getX() + dx / length * 4, this.enemy.getY(),
                    this.enemy.getZ() + dz / length * 4, 1.1);
        } else {
            this.enemy.holdDistance(target);
        }
    }

    /** Sol sous le pas suivant vers la cible (au plus 2 blocs plus bas) : pas de guidage direct vers un vide. */
    private boolean groundAhead(LivingEntity target) {
        double dx = target.getX() - this.enemy.getX();
        double dz = target.getZ() - this.enemy.getZ();
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-3) {
            return true;
        }
        double reach = this.enemy.getBbWidth() / 2 + 1;
        net.minecraft.core.BlockPos ahead = net.minecraft.core.BlockPos.containing(
                this.enemy.getX() + dx / length * reach, this.enemy.getY() - 0.5, this.enemy.getZ() + dz / length * reach);
        for (int down = 0; down <= 2; down++) {
            net.minecraft.core.BlockPos at = ahead.below(down);
            if (!this.enemy.level().getBlockState(at).getCollisionShape(this.enemy.level(), at).isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
