package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.TurretEntity;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Tourelles de l'ingénieur : entité {@code arcadia_dungeon:turret} immobile qui tire sur le mob le plus proche.
 * Retirées au départ de leur poseur et en fin de partie ; à la fin de leur durée, elles cessent de tirer, se
 * replient ({@link TurretEntity#FOLD_TICKS} ticks) puis disparaissent. Jamais sauvegardées.
 */
public final class Turrets {

    /** Marque des anciennes tourelles (porte-armure) : relues du disque, elles sont retirées. */
    public static final String TAG = "arcadia_dungeon_turret";

    private final List<Turret> turrets = new ArrayList<>();
    private SkillFxSink fx = SkillFxSink.NONE;

    private static final class Turret {
        final SkillState owner;
        final SkillDefinition skill;
        final TurretEntity entity;
        final float damage;
        final double range;
        final int interval;
        int ticksLeft;
        int reload;
        int foldLeft = -1;
        Mob target;

        Turret(SkillState owner, TurretEntity entity, SkillDefinition skill) {
            this.owner = owner;
            this.skill = skill;
            this.entity = entity;
            this.damage = (float) skill.param("damage");
            this.range = skill.param("range");
            this.interval = Math.max(1, skill.ticks("interval_seconds"));
            this.ticksLeft = skill.ticks("duration_seconds");
        }
    }

    void useFx(SkillFxSink sink) {
        this.fx = sink == null ? SkillFxSink.NONE : sink;
    }

    void place(SkillState state, SkillDefinition skill) {
        ServerLevel level = state.player.serverLevel();
        Vec3 at = state.player.position();
        TurretEntity entity = ModEntities.TURRET.get().create(level);
        if (entity == null) {
            ArcadiaDungeon.LOGGER.warn("Tourelle non créée : joueur={}", state.player.getGameProfile().getName());
            return;
        }
        float yaw = state.player.getYRot();
        entity.moveTo(at.x, at.y, at.z, yaw, 0);
        // Âge maximal : durée, repli et marge ; au-delà, l'entité se retire seule si le suivi l'a perdue.
        entity.setup(yaw, level.getGameTime(), skill.ticks("duration_seconds") + TurretEntity.FOLD_TICKS + 40);
        if (!level.addFreshEntity(entity)) {
            ArcadiaDungeon.LOGGER.warn("Tourelle refusée par le monde : joueur={}", state.player.getGameProfile().getName());
            return;
        }
        turrets.add(new Turret(state, entity, skill));
    }

    /** Une fois par tick de la partie. Aucune allocation hors tir. */
    void tick(RunInstance run) {
        for (Iterator<Turret> it = turrets.iterator(); it.hasNext(); ) {
            Turret turret = it.next();
            if (turret.owner.run != run) {
                continue;
            }
            if (turret.entity.isRemoved()) {
                it.remove();
                continue;
            }
            if (turret.foldLeft >= 0) {
                if (--turret.foldLeft <= 0) {
                    turret.entity.discard();
                    it.remove();
                }
                continue;
            }
            if (--turret.ticksLeft <= 0) {
                turret.entity.fold(turret.entity.level().getGameTime());
                turret.foldLeft = TurretEntity.FOLD_TICKS;
                turret.target = null;
                continue;
            }
            track(turret);
            if (--turret.reload <= 0) {
                turret.reload = turret.interval;
                Mob target = shoot(turret);
                if (target != null) {
                    turret.target = target;
                    turret.entity.aimAt(target.getX(), target.getEyeY(), target.getZ());
                    turret.entity.fired();
                    // Tir lumineux : du canon de la tourelle (lancer) vers la cible (impact).
                    fx.skillImpact(run, turret.owner.player, turret.skill, target.getX(), target.getEyeY(),
                            target.getZ());
                }
            }
        }
    }

    /** La tête suit la dernière cible tant qu'elle est là (visuel seulement). */
    private static void track(Turret turret) {
        Mob target = turret.target;
        if (target == null) {
            return;
        }
        if (target.isRemoved() || !target.isAlive() || target.level() != turret.entity.level()) {
            turret.target = null;
            return;
        }
        turret.entity.aimAt(target.getX(), target.getEyeY(), target.getZ());
    }

    private static Mob shoot(Turret turret) {
        TurretEntity body = turret.entity;
        Mob target = null;
        double best = turret.range * turret.range;
        for (Mob mob : SkillEffects.enemies(turret.owner.run, (ServerLevel) body.level(),
                body.getBoundingBox().inflate(turret.range))) {
            double distance = mob.distanceToSqr(body);
            // Jamais à travers les murs : le canon doit voir la cible.
            if (distance <= best && sees(body, mob)) {
                best = distance;
                target = mob;
            }
        }
        if (target == null) {
            return null;
        }
        target.hurt(SkillEffects.attack(turret.owner.player), turret.damage);
        return target;
    }

    /** Ligne de vue du canon (haut de la tourelle) aux yeux de la cible, arrêtée par les blocs pleins. */
    public static boolean sees(Entity body, Entity target) {
        Vec3 from = new Vec3(body.getX(), body.getY() + body.getBbHeight() * 0.8, body.getZ());
        Vec3 to = target.getEyePosition();
        return body.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, body))
                .getType() == HitResult.Type.MISS;
    }

    /** Retire les tourelles d'un joueur (départ) ; {@code null} : toutes celles de la partie. */
    void remove(RunInstance run, UUID owner) {
        for (Iterator<Turret> it = turrets.iterator(); it.hasNext(); ) {
            Turret turret = it.next();
            if (turret.owner.run == run && (owner == null || turret.owner.player.getUUID().equals(owner))) {
                turret.entity.discard();
                it.remove();
            }
        }
    }

    void clear() {
        turrets.forEach(turret -> turret.entity.discard());
        turrets.clear();
    }

    /** Tourelles vivantes d'une partie (lecture, pour les tests et le HUD). */
    public List<Entity> of(RunInstance run) {
        List<Entity> list = new ArrayList<>();
        for (Turret turret : turrets) {
            if (turret.owner.run == run) {
                list.add(turret.entity);
            }
        }
        return list;
    }

    /**
     * Vrai pour une tourelle. L'ancienne marque (porte-armure, données persistantes) n'est lue que sur un porte-armure
     * d'une dimension du mod : jamais de table créée sur les autres entités du serveur.
     */
    public static boolean isTurret(Entity entity) {
        return entity instanceof TurretEntity || entity instanceof net.minecraft.world.entity.decoration.ArmorStand
                && com.arcadia.dungeon.server.DimensionGuard.isOurDimension(entity.level().dimension())
                && entity.getPersistentData().getBoolean(TAG);
    }
}
