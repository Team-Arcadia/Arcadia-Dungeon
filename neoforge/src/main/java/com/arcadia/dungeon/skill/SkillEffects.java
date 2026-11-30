package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.fx.SkillTimelines;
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
            case SLAM -> {
                slam(state, skill);
                return state.player.position();
            }
            case METEOR -> {
                return meteor(state, skill);
            }
            case OVERCLOCK -> overclock(state, skill);
            case VOLLEY -> {
                return volley(state, skill);
            }
            case POUNCE -> {
                return service.familiars().pounce(state, skill);
            }
            case MARK -> {
                return mark(service, state, skill);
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

    /** Coup au sol : les mobs autour du lanceur prennent les dégâts, sont repoussés et ralentis. */
    private static void slam(SkillState state, SkillDefinition skill) {
        ServerPlayer player = state.player;
        double radius = skill.param("radius");
        float damage = (float) skill.param("damage");
        double knockback = skill.param("knockback");
        int duration = skill.ticks("duration_seconds");
        int amplifier = (int) skill.param("amplifier");
        Vec3 center = player.position();
        for (Mob mob : enemies(state.run, player.serverLevel(), player.getBoundingBox().inflate(radius, 1.5, radius))) {
            Vec3 away = mob.position().subtract(center);
            if (away.x * away.x + away.z * away.z > radius * radius) {
                continue;
            }
            mob.hurt(attack(player), damage);
            Vec3 flat = new Vec3(away.x, 0, away.z);
            flat = flat.lengthSqr() < 1.0E-4 ? Vec3.ZERO : flat.normalize().scale(knockback);
            mob.setDeltaMovement(mob.getDeltaMovement().add(flat.x, 0.35, flat.z));
            mob.hurtMarked = true;
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, amplifier), player);
        }
    }

    /**
     * Astre : le point visé (ramené au sol) est marqué tout de suite ; l'impact tombe {@link SkillTimelines#METEOR_FALL}
     * ticks plus tard ({@link #meteorLand}). Un seul astre en chute par joueur : un nouveau remplace l'ancien.
     */
    private static Vec3 meteor(SkillState state, SkillDefinition skill) {
        ServerPlayer player = state.player;
        Vec3 from = player.getEyePosition();
        Vec3 to = reach(player, skill.param("range"));
        EntityHitResult hit = aim(state, from, to);
        Vec3 center = hit != null ? hit.getEntity().position() : to;
        HitResult ground = player.level().clip(new ClipContext(center.add(0, 0.5, 0), center.add(0, -8, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (ground.getType() != HitResult.Type.MISS) {
            center = ground.getLocation();
        }
        state.meteor = skill;
        state.meteorTicks = SkillTimelines.METEOR_FALL;
        state.meteorX = center.x;
        state.meteorY = center.y;
        state.meteorZ = center.z;
        state.meteorSeed = player.getRandom().nextLong();
        return center;
    }

    /** L'astre touche le sol : dégâts en zone, éclat visible de tous les joueurs proches. */
    static void meteorLand(SkillState state, SkillFxSink fx) {
        SkillDefinition skill = state.meteor;
        state.meteor = null;
        if (skill == null || !state.player.isAlive()) {
            return;
        }
        ServerPlayer player = state.player;
        Vec3 center = new Vec3(state.meteorX, state.meteorY, state.meteorZ);
        double radius = skill.param("radius");
        float damage = (float) skill.param("damage");
        for (Mob mob : enemies(state.run, player.serverLevel(), new AABB(center, center).inflate(radius))) {
            if (mob.position().distanceToSqr(center) <= radius * radius) {
                mob.hurt(attack(player), damage);
            }
        }
        fx.attackFx(state.run, player, ArcadiaDungeon.MOD_ID + ":" + skill.effect().id(),
                com.arcadia.dungeon.net.SkillFx.END, center.x, center.y, center.z, state.meteorSeed, true);
    }

    /** Surrégime : vitesse, énergie rendue multipliée et recharges deux fois plus rapides pendant la durée. */
    private static void overclock(SkillState state, SkillDefinition skill) {
        int duration = skill.ticks("duration_seconds");
        state.overclockTicks = duration;
        state.overclockRegen = skill.param("regen_multiplier");
        state.player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, duration,
                (int) skill.param("amplifier")), state.player);
    }

    /** Pluie de flèches au point visé : dégâts et ralentissement en zone (ramenée au sol pour le dessin). */
    private static Vec3 volley(SkillState state, SkillDefinition skill) {
        ServerPlayer player = state.player;
        Vec3 from = player.getEyePosition();
        Vec3 to = reach(player, skill.param("range"));
        EntityHitResult hit = aim(state, from, to);
        Vec3 center = hit != null ? hit.getEntity().position() : to;
        HitResult ground = player.level().clip(new ClipContext(center.add(0, 0.5, 0), center.add(0, -8, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (ground.getType() != HitResult.Type.MISS) {
            center = ground.getLocation();
        }
        double radius = skill.param("radius");
        float damage = (float) skill.param("damage");
        int duration = skill.ticks("duration_seconds");
        int amplifier = (int) skill.param("amplifier");
        for (Mob mob : enemies(state.run, player.serverLevel(), new AABB(center, center).inflate(radius, 3, radius))) {
            double dx = mob.getX() - center.x;
            double dz = mob.getZ() - center.z;
            if (dx * dx + dz * dz <= radius * radius) {
                mob.hurt(attack(player), damage);
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, amplifier), player);
            }
        }
        return center;
    }

    /** Marque du chasseur sur le mob visé : plus de dégâts reçus, brille pour le groupe, le familier le traque. */
    private static Vec3 mark(SkillService service, SkillState state, SkillDefinition skill) {
        Mob mob = Familiars.aimed(state, skill.param("range"));
        if (mob == null) {
            return null;
        }
        int ticks = skill.ticks("duration_seconds");
        service.marks().mark(state.run, state.player.getUUID(), mob, ticks, skill.param("damage_multiplier"));
        mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0), state.player);
        service.familiars().hunt(state.player, mob);
        return new Vec3(mob.getX(), mob.getY() + mob.getBbHeight(), mob.getZ());
    }

    // ---------------------------------------------------------------- outils

    static DamageSource attack(ServerPlayer player) {
        return player.damageSources().playerAttack(player);
    }

    /** Premier mob de la partie sur le trait (un mob collé au joueur compte, à distance nulle). */
    static EntityHitResult aim(SkillState state, Vec3 from, Vec3 to) {
        return ProjectileUtil.getEntityHitResult(state.player, from, to, new AABB(from, to).inflate(1),
                entity -> isEnemy(state.run, entity), from.distanceToSqr(to));
    }

    /** Point atteint par le regard, arrêté par les blocs. */
    static Vec3 reach(ServerPlayer player, double range) {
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
