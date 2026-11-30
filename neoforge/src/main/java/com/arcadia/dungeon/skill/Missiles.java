package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Missiles arcaniques en vol : un trait tické côté serveur (pas d'entité), qui avance de
 * {@link SkillTimelines#MISSILE_SPEED} blocs par tick et touche le premier mob de la partie sur son chemin. Le
 * chemin est arrêté par les blocs dès le lancer ; les clients le dessinent à la même vitesse à partir du message
 * de lancer (point d'arrivée), et l'impact arrête leur dessin.
 */
final class Missiles {

    public static final String EFFECT = ArcadiaDungeon.MOD_ID + ":arcane_missile";
    /** Tir chargé : même vol, trait plus épais, éclat qui touche les mobs proches de l'impact. */
    public static final String CHARGED = ArcadiaDungeon.MOD_ID + ":charged_missile";
    /** Flèches de l'arc du Chasseur : même vol, autre dessin. */
    public static final String ARROW = ArcadiaDungeon.MOD_ID + ":hunter_arrow";
    public static final String CHARGED_ARROW = ArcadiaDungeon.MOD_ID + ":charged_arrow";
    /** Au plus ce nombre de missiles en vol par joueur (le reste est refusé comme une recharge). */
    static final int MAX_PER_PLAYER = 4;

    private final List<Missile> flying = new ArrayList<>();
    private SkillFxSink fx = SkillFxSink.NONE;

    void useFx(SkillFxSink sink) {
        this.fx = sink;
    }

    /**
     * Lance un missile depuis la pointe du bâton ; la première avancée a lieu tout de suite. Tir chargé
     * ({@code charged}) : effet à part, et l'impact touche aussi les mobs de la partie à {@code radius} blocs ou moins.
     */
    void launch(SkillState state, float damage, double range, boolean charged, double radius) {
        ServerPlayer player = state.player;
        Vec3 look = player.getLookAngle();
        Vec3 from = player.getEyePosition().add(0, -0.15, 0).add(look.scale(0.4));
        double reach = Math.min(range, SkillTimelines.MISSILE_SPEED * SkillTimelines.MISSILE_MAX_FLIGHT);
        Vec3 to = from.add(look.scale(reach));
        HitResult block = player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        Vec3 end = block.getType() == HitResult.Type.MISS ? to : block.getLocation();
        long seed = ThreadLocalRandom.current().nextLong();
        boolean arrow = player.getMainHandItem().getItem() instanceof com.arcadia.dungeon.item.HunterBowItem;
        Missile missile = new Missile(state.run, player, from, end, damage, charged, charged ? radius : 0, seed, arrow);
        flying.add(missile);
        fx.attackFx(state.run, player, missile.effect(), SkillFx.CAST, end.x, end.y, end.z, seed, true);
        if (step(missile)) {
            flying.remove(missile);
        }
    }

    int inFlight(UUID player) {
        int count = 0;
        for (int i = 0; i < flying.size(); i++) {
            if (flying.get(i).owner.getUUID().equals(player)) {
                count++;
            }
        }
        return count;
    }

    void tick(RunInstance run) {
        Iterator<Missile> it = flying.iterator();
        while (it.hasNext()) {
            Missile missile = it.next();
            if (missile.run == run && step(missile)) {
                it.remove();
            }
        }
    }

    /** Retire les missiles d'un joueur, ou de toute la partie ({@code player} nul). */
    void remove(RunInstance run, UUID player) {
        flying.removeIf(m -> m.run == run && (player == null || m.owner.getUUID().equals(player)));
    }

    void clear() {
        flying.clear();
    }

    /** Avance d'un tick ; vrai si le missile a fini (mob touché, bloc ou portée atteints, lanceur parti). */
    private boolean step(Missile missile) {
        ServerPlayer owner = missile.owner;
        if (owner.isRemoved() || owner.level() != missile.level || !missile.run.hasEntered(owner.getUUID())) {
            return true;
        }
        double left = missile.position.distanceTo(missile.end);
        double advance = Math.min(left, SkillTimelines.MISSILE_SPEED);
        Vec3 next = left < 1e-6 ? missile.end
                : missile.position.add(missile.end.subtract(missile.position).scale(advance / left));
        Vec3 from = missile.position;
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(owner, from, next,
                new AABB(from, next).inflate(0.6), entity -> SkillEffects.isEnemy(missile.run, entity),
                from.distanceToSqr(next) + 0.36);
        if (hit != null && hit.getEntity() instanceof Mob mob) {
            mob.hurt(SkillEffects.attack(owner), missile.damage);
            Vec3 at = hit.getLocation();
            burst(missile, at, mob);
            fx.attackFx(missile.run, owner, missile.effect(), SkillFx.IMPACT, at.x, at.y, at.z, missile.seed, true);
            return true;
        }
        missile.position = next;
        if (advance >= left - 1e-6) {
            burst(missile, next, null);
            fx.attackFx(missile.run, owner, missile.effect(), SkillFx.IMPACT, next.x, next.y, next.z, missile.seed,
                    true);
            return true;
        }
        return false;
    }

    /** Éclat du tir chargé : les autres mobs de la partie dans le rayon prennent les mêmes dégâts. */
    private static void burst(Missile missile, Vec3 at, Mob already) {
        if (missile.radius <= 0) {
            return;
        }
        double r = missile.radius;
        List<Mob> around = missile.level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(r),
                mob -> mob != already && mob.distanceToSqr(at) <= r * r && SkillEffects.isEnemy(missile.run, mob));
        for (int i = 0; i < around.size(); i++) {
            around.get(i).hurt(SkillEffects.attack(missile.owner), missile.damage);
        }
    }

    private static final class Missile {
        final RunInstance run;
        final ServerPlayer owner;
        final net.minecraft.world.level.Level level;
        final Vec3 end;
        final float damage;
        final boolean charged;
        final double radius;
        final long seed;
        Vec3 position;

        final boolean arrow;

        Missile(RunInstance run, ServerPlayer owner, Vec3 from, Vec3 end, float damage, boolean charged, double radius,
                long seed, boolean arrow) {
            this.arrow = arrow;
            this.run = run;
            this.owner = owner;
            this.level = owner.level();
            this.position = from;
            this.end = end;
            this.damage = damage;
            this.charged = charged;
            this.radius = radius;
            this.seed = seed;
        }

        String effect() {
            return arrow ? (charged ? CHARGED_ARROW : ARROW) : charged ? CHARGED : EFFECT;
        }
    }
}
