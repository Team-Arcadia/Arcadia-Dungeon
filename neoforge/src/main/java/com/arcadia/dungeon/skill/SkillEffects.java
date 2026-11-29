package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;

/**
 * Les effets actifs. Les dégâts sont toujours attribués au joueur ({@code playerAttack}) et ne
 * visent que les mobs de la partie : jamais un joueur.
 */
final class SkillEffects {

    private SkillEffects() {}

    /** Joue la compétence ; rend le point d'impact immédiat (trait, bombe) ou {@code null}. */
    static Vec3 play(SkillService service, SkillState state, SkillDefinition skill, Turrets turrets) {
        switch (skill.effect()) {
            case CHARGE -> charge(state, skill);
            case WARD -> ward(service, state, skill);
            case BOLT -> {
                return bolt(state, skill);
            }
            case HEALING_CIRCLE -> healingCircle(service, state, skill);
            case TURRET -> turrets.place(state, skill);
            case SLOW_BOMB -> {
                return slowBomb(state, skill);
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- effets

    /** Élan vers l'avant ; les mobs touchés pendant la charge prennent les dégâts une fois. */
    private static void charge(SkillState state, SkillDefinition skill) {
        ServerPlayer player = state.player;
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 1.0E-4 ? Vec3.ZERO : flat.normalize().scale(skill.param("speed"));
        player.setDeltaMovement(flat.x, 0.1, flat.z);
        player.hurtMarked = true;
        state.chargeHits.clear();
        state.chargeTicks = Math.max(1, skill.ticks("duration_seconds"));
        chargeTick(state, skill);
    }

    /** Appelé chaque tick tant que la charge dure. */
    static void chargeTick(SkillState state, SkillDefinition skill) {
        ServerPlayer player = state.player;
        double radius = skill.param("radius");
        float damage = (float) skill.param("damage");
        for (Mob mob : enemies(state.run, player.serverLevel(), player.getBoundingBox().inflate(radius))) {
            if (state.chargeHits.add(mob.getUUID())) {
                mob.hurt(attack(player), damage);
            }
        }
        state.chargeTicks--;
    }

    /** Résistance aux alliés proches (le lanceur compris). */
    private static void ward(SkillService service, SkillState state, SkillDefinition skill) {
        ServerPlayer player = state.player;
        double radius = skill.param("radius");
        int duration = skill.ticks("duration_seconds");
        int amplifier = (int) skill.param("amplifier");
        for (ServerPlayer ally : service.alliesNear(state.run, player, radius)) {
            ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, duration, amplifier), player);
        }
    }

    /** Trait instantané dans la direction du regard ; s'arrête au premier bloc ou au premier mob. */
    private static Vec3 bolt(SkillState state, SkillDefinition skill) {
        ServerPlayer player = state.player;
        Vec3 from = player.getEyePosition();
        Vec3 to = reach(player, skill.param("range"));
        EntityHitResult hit = aim(state, from, to);
        Vec3 end = hit != null ? hit.getLocation() : to;
        if (hit != null && hit.getEntity() instanceof Mob mob) {
            mob.hurt(attack(player), (float) skill.param("damage"));
        }
        return end;
    }

    /** Soin des alliés proches (le lanceur compris). */
    private static void healingCircle(SkillService service, SkillState state, SkillDefinition skill) {
        ServerPlayer player = state.player;
        double radius = skill.param("radius");
        float heal = (float) skill.param("heal");
        for (ServerPlayer ally : service.alliesNear(state.run, player, radius)) {
            ally.heal(heal);
        }
    }

    /** Bombe au point visé : dégâts et ralentissement en zone. */
    private static Vec3 slowBomb(SkillState state, SkillDefinition skill) {
        ServerPlayer player = state.player;
        ServerLevel level = player.serverLevel();
        Vec3 from = player.getEyePosition();
        Vec3 to = reach(player, skill.param("range"));
        EntityHitResult hit = aim(state, from, to);
        Vec3 center = hit != null ? hit.getLocation() : to;
        double radius = skill.param("radius");
        float damage = (float) skill.param("damage");
        int duration = skill.ticks("duration_seconds");
        int amplifier = (int) skill.param("amplifier");
        for (Mob mob : enemies(state.run, level, new AABB(center, center).inflate(radius))) {
            if (mob.position().distanceToSqr(center) <= radius * radius) {
                mob.hurt(attack(player), damage);
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, amplifier), player);
            }
        }
        return center;
    }

    // ---------------------------------------------------------------- outils

    static DamageSource attack(ServerPlayer player) {
        return player.damageSources().playerAttack(player);
    }

    /** Premier mob de la partie sur le trait (un mob collé au joueur compte, à distance nulle). */
    private static EntityHitResult aim(SkillState state, Vec3 from, Vec3 to) {
        return ProjectileUtil.getEntityHitResult(state.player, from, to, new AABB(from, to).inflate(1),
                entity -> isEnemy(state.run, entity), from.distanceToSqr(to));
    }

    /** Point atteint par le regard, arrêté par les blocs. */
    private static Vec3 reach(ServerPlayer player, double range) {
        Vec3 from = player.getEyePosition();
        Vec3 to = from.add(player.getLookAngle().scale(range));
        HitResult block = player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        return block.getType() == HitResult.Type.MISS ? to : block.getLocation();
    }

    /** Un mob vivant de la partie : hostile ou marqué par le combat, dans l'instance. Jamais un joueur. */
    static boolean isEnemy(RunInstance run, Entity entity) {
        if (!(entity instanceof Mob mob) || !mob.isAlive()) {
            return false;
        }
        if (!(mob instanceof Enemy) && MobSpawner.tokenOf(mob) == null) {
            return false;
        }
        BoundingBox box = run.bounds().orElse(null);
        return box == null || box.isInside(mob.blockPosition());
    }

    static List<Mob> enemies(RunInstance run, ServerLevel level, AABB area) {
        return level.getEntitiesOfClass(Mob.class, area, mob -> isEnemy(run, mob));
    }

}
