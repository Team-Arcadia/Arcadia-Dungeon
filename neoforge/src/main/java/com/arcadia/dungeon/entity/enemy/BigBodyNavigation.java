package com.arcadia.dungeon.entity.enemy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

/**
 * Navigation au sol des gros corps.
 * <p>
 * Le jeu cherche un chemin pour une emprise de {@code floor(largeur + 1)} cases posée à partir du bloc central,
 * puis fait viser au corps le point {@code nœud + floor(largeur + 1) / 2} : un corps de 6 blocs exige des couloirs
 * de 7 et vise une demi-case à côté. Ici l'emprise vaut {@code ceil(largeur)} cases (plafonnée), elle est centrée
 * sur le corps, et le corps vise le centre exact de l'emprise de chaque nœud : il passe partout où il tient.
 * La largeur est relue à chaque recherche (la boîte peut changer en cours de partie).
 * Les corps de moins de 2 blocs gardent la navigation du jeu.
 */
public class BigBodyNavigation extends GroundPathNavigation {

    /** Largeur à partir de laquelle l'emprise est recalculée, en blocs. */
    public static final float BIG_WIDTH = 2.0F;
    /** Emprise maximale cherchée, en cases (borne le coût de la recherche ; décision Q2 : 6, comme la largeur max des génériques). */
    public static final int MAX_CELLS = 6;
    /** Tolérance d'arrivée sur un nœud pour un gros corps : serrée, sinon il coupe les angles et accroche. */
    private static final double REACH = 0.6;

    public BigBodyNavigation(Mob mob, Level level) {
        super(mob, level);
    }

    static boolean big(Mob mob) {
        return mob.getBbWidth() >= BIG_WIDTH;
    }

    /** Emprise en cases d'un gros corps. */
    static int cells(Mob mob) {
        return Mth.clamp(Mth.ceil(mob.getBbWidth() - 1.0E-3F), 1, MAX_CELLS);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new BodyEvaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    /** Point visé pour un nœud : centre de son emprise. */
    private Vec3 aim(Vec3i node) {
        double half = cells(this.mob) / 2.0;
        return new Vec3(node.getX() + half, node.getY(), node.getZ() + half);
    }

    @Override
    public void tick() {
        super.tick();
        if (big(this.mob) && !isDone()) {
            Vec3 aim = aim(this.path.getNextNodePos());
            this.mob.getMoveControl().setWantedPosition(aim.x, getGroundY(aim), aim.z, this.speedModifier);
        }
    }

    @Override
    protected void followThePath() {
        if (!big(this.mob)) {
            super.followThePath();
            return;
        }
        Vec3 here = getTempMobPos();
        this.maxDistanceToWaypoint = (float) REACH;
        Vec3i node = this.path.getNextNodePos();
        Vec3 aim = aim(node);
        if (Math.abs(this.mob.getX() - aim.x) <= REACH && Math.abs(this.mob.getZ() - aim.z) <= REACH
                && Math.abs(this.mob.getY() - node.getY()) < 1.0) {
            this.path.advance();
        }
        doStuckDetection(here);
    }

    /** Évaluateur au sol : emprise de {@code ceil(largeur)} cases, centrée sur le corps. */
    private static final class BodyEvaluator extends WalkNodeEvaluator {
        @Override
        public void prepare(PathNavigationRegion region, Mob mob) {
            super.prepare(region, mob);
            if (big(mob)) {
                this.entityWidth = cells(mob);
                this.entityDepth = cells(mob);
            }
        }

        @Override
        public Node getStart() {
            Node start = super.getStart();
            if (!big(this.mob)) {
                return start;
            }
            double half = cells(this.mob) / 2.0;
            return getStartNode(new BlockPos(Mth.floor(this.mob.getX() - half + 0.5), start.y,
                    Mth.floor(this.mob.getZ() - half + 0.5)));
        }
    }
}
