package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.model.FxStore;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Exécution autoritaire des actions composées (lot FX3), sur le thread serveur. Une action vivante par lanceur,
 * {@value #MAX_LIVE} en tout. Chaque tick : effets, sons et annonces dus sont envoyés (au plus
 * {@value #MAX_SENDS} envois), puis les coups dus et les pas des projectiles sont joués (au plus {@value #MAX_QUERIES}
 * recherches d'entités) ; ce qui dépasse attend le tick suivant. Cibles : celles des règles de combat existantes
 * ({@link SkillEffects#isEnemy} pour un joueur en partie, un monstre hostile hors partie ; pour un ennemi, les joueurs
 * qu'il peut frapper, {@link EnemyEntity#canHit}). Jamais un allié, jamais un bloc : les blocs arrêtent seulement les
 * projectiles. La piste d'animation est jouée sur le lanceur ({@link ActionAnims} : geste codé d'un ennemi, état
 * forcé d'un porteur du mod, bras d'un joueur) et rendue à la fin.
 */
public final class ActionRunner {

    public static final int MAX_LIVE = 64;
    public static final int MAX_QUERIES = 24;
    public static final int MAX_SENDS = 96;
    public static final int MAX_TARGETS = 16;

    /** Action en cours. */
    static final class Live {
        final LivingEntity caster;
        final RunInstance run;
        final String name;
        final FxAction action;
        final String hook;
        final boolean replace;
        final boolean[] effects;
        final boolean[] sounds;
        final boolean[] announces;
        final boolean[] hits;
        final boolean[] anims;
        final ActionAnims.Applied applied = new ActionAnims.Applied();
        final List<Flight> flights = new ArrayList<>(2);
        /** Cible vivante suivie ({@code null} : aucune) et dernier point visé ({@code null} : droit devant). */
        LivingEntity target;
        Vec3 aim;
        int age = -1;

        Live(LivingEntity caster, RunInstance run, String name, FxAction action, String hook, boolean replace) {
            this.caster = caster;
            this.run = run;
            this.name = name;
            this.action = action;
            this.hook = hook;
            this.replace = replace;
            this.effects = new boolean[action.effects().size()];
            this.sounds = new boolean[action.sounds().size()];
            this.announces = new boolean[action.announces().size()];
            this.hits = new boolean[action.hits().size()];
            this.anims = new boolean[action.anims().size()];
            // Cible au démarrage : celle du mob, sinon celle de l'attaque ennemie, sinon le regard du joueur.
            if (caster instanceof Mob mob && mob.getTarget() != null) {
                this.target = mob.getTarget();
            } else if (caster instanceof EnemyEntity enemy) {
                this.target = enemy.attackVictim();
                Vec3 at = enemy.attackAim();
                // Point visé au sol : relevé à mi-corps pour ne pas tirer dans le sol.
                this.aim = at == null ? null : at.add(0, 1, 0);
            } else if (caster instanceof Player) {
                this.aim = caster.getEyePosition().add(caster.getLookAngle().scale(LOOK_REACH));
            }
            refreshAim(this);
        }
    }

    /** Portée du point visé quand seul le regard est connu, en blocs. */
    static final double LOOK_REACH = 16;

    /** Met à jour le point visé sur la cible si elle vit encore ; sinon garde le dernier. */
    static void refreshAim(Live live) {
        LivingEntity t = live.target;
        if (t != null && t.isAlive() && !t.isRemoved() && t.level() == live.caster.level()) {
            live.aim = t.getBoundingBox().getCenter();
        } else if (live.caster instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive()) {
            live.target = mob.getTarget();
            live.aim = live.target.getBoundingBox().getCenter();
        }
    }

    /** Direction de tir : vers le point visé, sinon le regard (joueur) ou droit devant à plat. */
    static Vec3 aimDir(Live live) {
        LivingEntity c = live.caster;
        Vec3 dir = live.aim != null ? live.aim.subtract(c.getEyePosition())
                : c instanceof Player ? c.getLookAngle()
                : new Vec3(FxAction.forwardX(c.getYRot()), 0, FxAction.forwardZ(c.getYRot()));
        if (!(dir.lengthSqr() > 1e-6)) {
            dir = new Vec3(FxAction.forwardX(c.getYRot()), 0, FxAction.forwardZ(c.getYRot()));
        }
        return dir.normalize();
    }

    /** Projectile simulé : un point qui avance, sans entité ni bloc touché. */
    static final class Flight {
        final FxAction.Hit hit;
        Vec3 at;
        final Vec3 step;
        int left;

        Flight(FxAction.Hit hit, Vec3 at, Vec3 step, int left) {
            this.hit = hit;
            this.at = at;
            this.step = step;
            this.left = left;
        }
    }

    private static final Map<UUID, Live> LIVE = new LinkedHashMap<>();
    private static int lastQueries;
    private static int lastSends;
    private static int struck;

    private ActionRunner() {}

    /** Lance une action ; rend le refus (lanceur occupé, trop d'actions) ou "". */
    static String start(LivingEntity caster, RunInstance run, String name, FxAction action, String hook,
                        boolean replace) {
        if (!(caster.level() instanceof ServerLevel) || !caster.isAlive()) {
            return Problem.of("fx_action_caster");
        }
        if (LIVE.containsKey(caster.getUUID())) {
            return Problem.of("fx_action_busy");
        }
        if (LIVE.size() >= MAX_LIVE) {
            return Problem.of("fx_action_full", MAX_LIVE);
        }
        LIVE.put(caster.getUUID(), new Live(caster, run, name, action, hook, replace));
        return "";
    }

    /** Tests, mesures : recherches d'entités et envois du dernier tick, cibles frappées depuis le démarrage. */
    public static int lastQueries() {
        return lastQueries;
    }

    public static int lastSends() {
        return lastSends;
    }

    public static int struck() {
        return struck;
    }

    /** Nombre d'actions en cours (tests, mesures). */
    public static int live() {
        return LIVE.size();
    }

    public static void clear() {
        for (Live live : LIVE.values()) {
            if (live.caster.isAlive()) {
                ActionAnims.restore(live.caster, live.applied);
            }
        }
        LIVE.clear();
    }

    // ---------------------------------------------------------------- tick

    public static void tick(MinecraftServer server) {
        lastQueries = 0;
        lastSends = 0;
        if (LIVE.isEmpty()) {
            return;
        }
        int[] budget = {MAX_SENDS, MAX_QUERIES};
        Iterator<Live> it = LIVE.values().iterator();
        while (it.hasNext()) {
            Live live = it.next();
            if (!live.caster.isAlive() || live.caster.isRemoved()) {
                it.remove();
                continue;
            }
            live.age++;
            if (step(live, budget) && live.age >= live.action.span()) {
                ActionAnims.restore(live.caster, live.applied);
                it.remove();
            }
        }
        lastSends = MAX_SENDS - budget[0];
        lastQueries = MAX_QUERIES - budget[1];
    }

    /** Joue ce qui est dû ; vrai si tout est fait (rien en retard, aucun projectile en vol). */
    private static boolean step(Live live, int[] budget) {
        FxAction a = live.action;
        ServerLevel level = (ServerLevel) live.caster.level();
        boolean done = true;
        for (int i = 0; i < live.anims.length; i++) {
            FxAction.Anim anim = a.anims().get(i);
            if (!live.anims[i] && anim.t() <= live.age) {
                live.anims[i] = true;
                ActionAnims.play(live.caster, anim, live.applied);
            }
        }
        for (int i = 0; i < live.effects.length; i++) {
            done &= cue(live, level, a.effects().get(i), live.effects, i, false, budget);
        }
        for (int i = 0; i < live.announces.length; i++) {
            done &= cue(live, level, a.announces().get(i), live.announces, i, true, budget);
        }
        for (int i = 0; i < live.sounds.length; i++) {
            FxAction.Sound s = a.sounds().get(i);
            if (!live.sounds[i] && s.t() <= live.age) {
                if (budget[0] <= 0) {
                    done = false;
                    continue;
                }
                budget[0]--;
                live.sounds[i] = true;
                sound(level, live.caster, s);
            }
        }
        for (int i = 0; i < live.hits.length; i++) {
            FxAction.Hit hit = a.hits().get(i);
            if (live.hits[i] || hit.t() > live.age) {
                continue;
            }
            if (hit.form() == FxAction.Form.PROJECTILE) {
                live.hits[i] = true;
                launch(live, hit);
                continue;
            }
            if (budget[1] <= 0) {
                done = false;
                continue;
            }
            budget[1]--;
            live.hits[i] = true;
            area(live, level, hit);
        }
        Iterator<Flight> flights = live.flights.iterator();
        while (flights.hasNext()) {
            Flight flight = flights.next();
            if (budget[1] <= 0) {
                done = false;
                break;
            }
            budget[1]--;
            if (fly(live, level, flight)) {
                flights.remove();
            }
        }
        return done && live.flights.isEmpty();
    }

    private static boolean cue(Live live, ServerLevel level, FxAction.Cue cue, boolean[] fired, int i, boolean announce,
                               int[] budget) {
        if (fired[i] || cue.t() > live.age) {
            return true;
        }
        if (budget[0] <= 0) {
            return false;
        }
        budget[0]--;
        fired[i] = true;
        if (!FxStore.known(cue.fx())) {
            return true;
        }
        FxAction.Hit hit = cue.hit() >= 0 ? live.action.hits().get(cue.hit()) : null;
        LivingEntity c = live.caster;
        // L'image d'un coup tourné (croix, branche à 45 degrés) est tournée comme lui.
        float yaw = hit == null ? c.getYRot() : hit.aim(c.getYRot());
        double x = c.getX();
        double z = c.getZ();
        if (hit != null && cue.at().equals(FxAction.AT_HIT) && hit.form() == FxAction.Form.CIRCLE) {
            x += FxAction.forwardX(yaw) * hit.offset();
            z += FxAction.forwardZ(yaw) * hit.offset();
        }
        float radius = hit == null ? 0 : hit.contextRadius();
        float range = hit == null ? 0 : hit.contextRange();
        int duration = announce && hit != null ? Math.max(0, hit.t() - cue.t()) : 0;
        refreshAim(live);
        Vec3 target = live.aim;
        if (hit != null && hit.form() == FxAction.Form.PROJECTILE) {
            // L'image suit le projectile réel : sa direction s'il vole déjà, sinon celle qu'il prendra.
            Vec3 dir = null;
            for (Flight f : live.flights) {
                if (f.hit == hit) {
                    dir = f.step.normalize();
                }
            }
            if (dir == null) {
                dir = turned(aimDir(live), hit);
            }
            target = c.getEyePosition().add(0, -0.2, 0).add(dir.scale(Math.max(1, hit.contextRange())));
        }
        ModelSetup.service().fx().playAt(level, cue.fx(), x, c.getY(), z, yaw, c.getUUID(), radius, range, duration,
                target);
        return true;
    }

    private static void sound(ServerLevel level, LivingEntity caster, FxAction.Sound s) {
        ResourceLocation id = ResourceLocation.tryParse(s.sound());
        if (id == null) {
            return;
        }
        Holder<SoundEvent> event = BuiltInRegistries.SOUND_EVENT.getHolder(id).<Holder<SoundEvent>>map(h -> h)
                .orElseGet(() -> Holder.direct(SoundEvent.createVariableRangeEvent(id)));
        level.playSeededSound(null, caster.getX(), caster.getY(), caster.getZ(), event, SoundSource.HOSTILE,
                s.volume(), s.pitch(), level.getRandom().nextLong());
    }

    // ---------------------------------------------------------------- coups

    private static void area(Live live, ServerLevel level, FxAction.Hit hit) {
        LivingEntity c = live.caster;
        double reach = hit.range() + hit.offset() + hit.width() + 1;
        AABB box = new AABB(c.getX() - reach, c.getY() - 2, c.getZ() - reach, c.getX() + reach, c.getY() + 4,
                c.getZ() + reach);
        float yaw = c.getYRot();
        float aim = hit.aim(yaw);
        int count = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, e -> hostile(live, e))) {
            double dx = target.getX() - c.getX();
            double dy = target.getY() - c.getY();
            double dz = target.getZ() - c.getZ();
            if (FxAction.inside(hit, dx, dy, dz, yaw, target.getBbWidth() / 2)) {
                // Une ligne pousse le long de son axe ; dans les deux sens, du côté où se trouve la cible.
                double side = hit.bothWays() && dx * FxAction.forwardX(aim) + dz * FxAction.forwardZ(aim) < 0 ? -1 : 1;
                double px = hit.form() == FxAction.Form.LINE ? FxAction.forwardX(aim) * side : dx;
                double pz = hit.form() == FxAction.Form.LINE ? FxAction.forwardZ(aim) * side : dz;
                strike(live, target, hit, px, pz);
                if (++count >= MAX_TARGETS) {
                    return;
                }
            }
        }
    }

    private static void launch(Live live, FxAction.Hit hit) {
        LivingEntity c = live.caster;
        refreshAim(live);
        live.flights.add(new Flight(hit, c.getEyePosition().add(0, -0.2, 0),
                turned(aimDir(live), hit).scale(hit.speed()), hit.flight()));
    }

    /** Direction tournée autour de la verticale de la rotation propre du coup (aucun changement à 0). */
    private static Vec3 turned(Vec3 dir, FxAction.Hit hit) {
        return hit.yaw() == 0 ? dir : dir.yRot((float) -Math.toRadians(hit.yaw()));
    }

    /** Un pas de projectile ; vrai s'il est fini (cible touchée, bloc, portée). */
    private static boolean fly(Live live, ServerLevel level, Flight f) {
        Vec3 from = f.at;
        Vec3 to = from.add(f.step);
        HitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                live.caster));
        boolean wall = block.getType() != HitResult.Type.MISS;
        if (wall) {
            to = block.getLocation();
        }
        double half = f.hit.width() / 2;
        AABB sweep = new AABB(from, to).inflate(half + 0.5);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, sweep, e -> hostile(live, e))) {
            var clip = target.getBoundingBox().inflate(half).clip(from, to);
            if (clip.isPresent()) {
                double d = clip.get().distanceToSqr(from);
                if (d < bestDist) {
                    bestDist = d;
                    best = target;
                }
            }
        }
        if (best != null) {
            strike(live, best, f.hit, f.step.x, f.step.z);
            return true;
        }
        f.at = to;
        return wall || --f.left <= 0;
    }

    /** Cible permise : jamais le lanceur, jamais un allié (règles de combat existantes). */
    static boolean hostile(Live live, Entity e) {
        if (e == live.caster || !e.isAlive() || !(e instanceof LivingEntity)) {
            return false;
        }
        if (live.caster instanceof ServerPlayer) {
            return live.run != null ? SkillEffects.isEnemy(live.run, e) : e instanceof Mob && e instanceof Enemy;
        }
        if (live.caster instanceof EnemyEntity enemy) {
            return e instanceof Player player && enemy.canHit(player);
        }
        return false;
    }

    private static void strike(Live live, LivingEntity target, FxAction.Hit hit, double dx, double dz) {
        LivingEntity c = live.caster;
        float amount = hit.amount();
        if (hit.scaled() && !(c instanceof Player) && c.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) {
            amount *= (float) c.getAttributeValue(Attributes.ATTACK_DAMAGE);
        }
        DamageSource source = c instanceof ServerPlayer player ? SkillEffects.attack(player)
                : c.damageSources().mobAttack(c);
        boolean hurt = amount > 0 && target.hurt(source, amount);
        struck++;
        if ((hurt || amount <= 0) && hit.knock() > 0) {
            double length = Math.sqrt(dx * dx + dz * dz);
            if (length > 1e-4) {
                target.knockback(hit.knock(), -dx / length, -dz / length);
            }
        }
        if (ArcadiaDungeon.LOGGER.isDebugEnabled()) {
            ArcadiaDungeon.LOGGER.debug("fx event=action_hit action={} target={} amount={}", live.name,
                    target.getType(), amount);
        }
    }
}
