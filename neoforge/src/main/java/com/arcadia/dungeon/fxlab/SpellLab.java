package com.arcadia.dungeon.fxlab;

import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Effets serveur des sorts d'essai ({@link LabSpell}) : coups, poussées et immobilisations simples, programmés au
 * tick près, et l'effet visuel envoyé aux joueurs proches par le paquet {@link SkillFx} existant (aucun message
 * réseau ajouté). Rien ici ne touche aux classes ni aux parties : réservé à la commande des opérateurs.
 */
public final class SpellLab {

    public static final double FX_RANGE = 64;
    public static final double REACH = 32;
    public static final String DUMMY_TAG = "arcadia_spelltest_dummy";
    public static final float DUMMY_HEALTH = 200;
    private static final UUID NOBODY = new UUID(0, 0);

    private record Hold(ServerLevel level, UUID entity, double x, double z, long until) {}

    private record Pending(ServerLevel level, long due, Runnable action) {}

    private static final List<Hold> HOLDS = new ArrayList<>();
    private static final List<Pending> PENDING = new ArrayList<>();

    private SpellLab() {}

    public static void register(IEventBus bus) {
        bus.addListener(ServerTickEvent.Post.class, Probe.timed(Probe.Site.SPELLLAB_TICK, event -> tick()));
        bus.addListener((ServerStoppingEvent event) -> clear());
    }

    static void clear() {
        HOLDS.clear();
        PENDING.clear();
    }

    /** Coups programmés et immobilisations encore en attente (tests : rien ne doit rester après un sort). */
    public static int pending() {
        return PENDING.size() + HOLDS.size();
    }

    /** Créature immobilisée en ce moment par un sort d'essai. */
    public static boolean held(Entity entity) {
        for (int i = 0; i < HOLDS.size(); i++) {
            if (HOLDS.get(i).entity.equals(entity.getUUID())) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- lancer

    /** Lance le sort sur ce que vise l'opérateur ; faux (rien lancé) si le sort exige une créature et n'en trouve pas. */
    public static boolean castAimed(ServerPlayer caster, LabSpell spell) {
        ServerLevel level = caster.serverLevel();
        Vec3 eye = caster.getEyePosition();
        Vec3 end = eye.add(caster.getViewVector(1).scale(REACH));
        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                caster));
        Vec3 stop = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, caster, eye, stop,
                new AABB(eye, stop).inflate(1), e -> e instanceof LivingEntity && e != caster && e.isAlive()
                        && !e.isSpectator(), 0.3f);
        LivingEntity target = hit != null ? (LivingEntity) hit.getEntity() : null;
        Vec3 point = target != null ? target.position() : ground(level, stop);
        if (target == null) {
            target = nearest(level, point, 2, caster, null);
        }
        if (spell.target && target == null) {
            return false;
        }
        if (target != null && spell.target) {
            point = target.position();
        }
        cast(level, caster, spell, caster.position(), caster.getYRot(), point, target);
        return true;
    }

    /**
     * Lance un sort : {@code origin} et {@code yaw} servent aux sorts posés autour du lanceur (faille, couronne,
     * grappin), {@code point} aux zones, {@code target} aux sorts qui saisissent une créature.
     */
    public static void cast(ServerLevel level, ServerPlayer caster, LabSpell spell, Vec3 origin, float yaw,
                            Vec3 point, LivingEntity target) {
        long seed = ThreadLocalRandom.current().nextLong();
        boolean aroundCaster = spell == LabSpell.PISTON_RIFT || spell == LabSpell.PUNCH_RING;
        Vec3 at = aroundCaster ? origin : point;
        float rad = yaw * Mth.DEG_TO_RAD;
        double dirX = -Mth.sin(rad);
        double dirZ = Mth.cos(rad);
        switch (spell) {
            case CHAIN_PORTAL -> later(level, spell.hitTick, () -> {
                hurt(level, caster, target, 2);
                hold(level, target, spell.at(LabSpell.CHAIN_RELEASE) - spell.hitTick);
            });
            case SPRING_JAW -> later(level, spell.hitTick, () -> {
                hurt(level, caster, target, 6);
                hold(level, target, spell.at(LabSpell.JAW_RELEASE) - spell.hitTick);
            });
            case GRAPPLE -> later(level, spell.hitTick, () -> {
                Vec3 pull = origin.subtract(target.position());
                double dist = pull.length();
                if (dist > 1e-3) {
                    Vec3 v = pull.scale(Math.min(2.2, dist * 0.22) / dist);
                    push(target, v.x, 0.35 + Math.max(0, v.y), v.z);
                }
                hurt(level, caster, target, 1);
            });
            case PISTON_RIFT -> {
                Set<UUID> struck = new HashSet<>();
                for (int i = 0; i < LabSpell.PISTONS; i++) {
                    float d = LabSpell.PISTON_FIRST + i * LabSpell.PISTON_SPACING;
                    Vec3 p = new Vec3(origin.x + dirX * d, origin.y, origin.z + dirZ * d);
                    later(level, spell.hitTick + i * LabSpell.PISTON_STEP, () -> {
                        for (LivingEntity e : around(level, p, 1.1, caster)) {
                            if (struck.add(e.getUUID())) {
                                push(e, dirX * 0.2, 0.95, dirZ * 0.2);
                                hurt(level, caster, e, 4);
                            }
                        }
                    });
                }
            }
            case PUNCH_RING -> later(level, spell.hitTick, () -> {
                for (LivingEntity e : around(level, origin, LabSpell.RING_RADIUS + 1.2, caster)) {
                    Vec3 out = e.position().subtract(origin).multiply(1, 0, 1);
                    double len = Math.max(0.3, out.length());
                    push(e, out.x / len * 1.1, 0.45, out.z / len * 1.1);
                    hurt(level, caster, e, 4);
                }
            });
            case GEAR_GRINDER -> {
                for (int t = spell.hitTick; t <= spell.at(74); t += 10) {
                    later(level, t, () -> {
                        for (LivingEntity e : around(level, point, LabSpell.ZONE_RADIUS, caster)) {
                            hurt(level, caster, e, 1);
                            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 2));
                        }
                    });
                }
            }
            case BOLT_RAIN -> {
                for (int t = spell.hitTick; t <= spell.at(LabSpell.BOLT_LAST - 2); t += LabSpell.BOLT_HIT_STEP) {
                    later(level, t, () -> {
                        for (LivingEntity e : around(level, point, LabSpell.ZONE_RADIUS, caster)) {
                            hurt(level, caster, e, 1.5f);
                        }
                    });
                }
            }
            case SHOCK_ANVIL -> later(level, spell.hitTick, () -> {
                for (LivingEntity e : around(level, point, LabSpell.ZONE_RADIUS, caster)) {
                    Vec3 out = e.position().subtract(point).multiply(1, 0, 1);
                    double len = out.length();
                    if (len > 0.2) {
                        push(e, out.x / len * 0.7, 0.35, out.z / len * 0.7);
                    }
                    hurt(level, caster, e, len < 1.5 ? 8 : 5);
                }
            });
            case STEAM_GEYSER -> later(level, spell.hitTick, () -> {
                for (LivingEntity e : around(level, point, 1.8, caster)) {
                    push(e, 0, 1.15, 0);
                    hurt(level, caster, e, 3);
                }
            });
            case TESLA_CHAIN -> {
                List<LivingEntity> hops = new ArrayList<>();
                hops.add(target);
                while (hops.size() < LabSpell.TESLA_HOPS) {
                    LivingEntity last = hops.get(hops.size() - 1);
                    LivingEntity next = nearest(level, last.position(), LabSpell.TESLA_RANGE, caster, hops);
                    if (next == null) {
                        break;
                    }
                    hops.add(next);
                }
                for (int k = 0; k < hops.size(); k++) {
                    LivingEntity hop = hops.get(k);
                    send(level, caster, spell, k, hop.getX(), hop.getY(), hop.getZ(), yaw, seed);
                    later(level, spell.hitTick + k * LabSpell.TESLA_STEP, () -> hurt(level, caster, hop, 4));
                }
                return;
            }
            default -> SpellLabGrand.cast(level, caster, spell, point, seed);
        }
        send(level, caster, spell, 0, at.x, at.y, at.z, yaw, seed);
    }

    // ---------------------------------------------------------------- mannequin d'entraînement

    /** Pose un mannequin (husk immobile, sans attaque, 200 PV) là où vise l'opérateur, à 3 blocs au plus près. */
    public static Husk spawnDummy(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1).scale(12));
        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                player));
        Vec3 at = ground(level, block.getType() == HitResult.Type.MISS ? end : block.getLocation());
        if (at.distanceToSqr(player.position()) < 9) {
            Vec3 look = player.getViewVector(1).multiply(1, 0, 1).normalize();
            at = ground(level, player.position().add(look.scale(3)).add(0, 1, 0));
        }
        return spawnDummy(level, at, player.getYRot() + 180);
    }

    public static Husk spawnDummy(ServerLevel level, Vec3 at, float yaw) {
        Husk husk = EntityType.HUSK.create(level);
        if (husk == null) {
            return null;
        }
        husk.moveTo(at.x, at.y, at.z, yaw, 0);
        husk.setYHeadRot(yaw);
        husk.setPersistenceRequired();
        husk.addTag(DUMMY_TAG);
        husk.setSilent(true);
        husk.setCustomName(Component.translatable("arcadia_dungeon.spelltest.dummy_name"));
        husk.setCustomNameVisible(true);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(DUMMY_HEALTH);
        husk.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        husk.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
        husk.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(0);
        husk.setHealth(DUMMY_HEALTH);
        level.addFreshEntity(husk);
        return husk;
    }

    /** Retire les mannequins du niveau ; renvoie leur nombre. */
    public static int clearDummies(ServerLevel level) {
        List<? extends Husk> dummies = level.getEntities(EntityType.HUSK, e -> e.getTags().contains(DUMMY_TAG));
        for (Husk husk : dummies) {
            husk.discard();
        }
        return dummies.size();
    }

    // ---------------------------------------------------------------- outils

    static void send(ServerLevel level, ServerPlayer caster, LabSpell spell, int phase, double x, double y,
                             double z, float yaw, long seed) {
        PacketDistributor.sendToPlayersNear(level, null, x, y, z, FX_RANGE, new SkillFx(spell.effectId(), phase, x, y, z,
                yaw, seed, caster != null ? caster.getUUID() : NOBODY, level.getGameTime()));
    }

    static void later(ServerLevel level, int delay, Runnable action) {
        PENDING.add(new Pending(level, level.getGameTime() + delay, action));
    }

    static void hold(ServerLevel level, LivingEntity entity, int ticks) {
        if (entity.isAlive()) {
            HOLDS.add(new Hold(level, entity.getUUID(), entity.getX(), entity.getZ(), level.getGameTime() + ticks));
        }
    }

    static void hurt(ServerLevel level, ServerPlayer caster, LivingEntity e, float amount) {
        if (!e.isAlive()) {
            return;
        }
        DamageSource source = caster != null ? level.damageSources().playerAttack(caster)
                : level.damageSources().magic();
        e.invulnerableTime = 0;
        e.hurt(source, amount);
    }

    static void push(LivingEntity e, double vx, double vy, double vz) {
        if (held(e)) {
            return;
        }
        e.setDeltaMovement(vx, vy, vz);
        e.hurtMarked = true;
        e.hasImpulse = true;
    }

    static List<LivingEntity> around(ServerLevel level, Vec3 c, double r, ServerPlayer caster) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(c.x - r, c.y - 2, c.z - r, c.x + r, c.y + 3,
                c.z + r), e -> e != caster && e.isAlive() && !e.isSpectator()
                && Mth.square(e.getX() - c.x) + Mth.square(e.getZ() - c.z) <= r * r);
    }

    static LivingEntity nearest(ServerLevel level, Vec3 c, double r, ServerPlayer caster,
                                        List<LivingEntity> skip) {
        LivingEntity best = null;
        double bestD = r * r;
        for (LivingEntity e : around(level, c, r, caster)) {
            double d = e.position().distanceToSqr(c);
            if ((skip == null || !skip.contains(e)) && d <= bestD) {
                best = e;
                bestD = d;
            }
        }
        return best;
    }

    /** Point posé sur le sol le plus proche dessous (6 blocs au plus). */
    private static Vec3 ground(ServerLevel level, Vec3 p) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(p.x, p.y + 0.01, p.z).mutable();
        for (int i = 0; i < 6; i++) {
            BlockPos below = pos.below();
            if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
                return new Vec3(p.x, pos.getY(), p.z);
            }
            pos.move(0, -1, 0);
        }
        return p;
    }

    private static void tick() {
        for (int i = PENDING.size() - 1; i >= 0; i--) {
            Pending p = PENDING.get(i);
            if (p.level.getGameTime() >= p.due) {
                PENDING.remove(i);
                p.action.run();
            }
        }
        for (int i = HOLDS.size() - 1; i >= 0; i--) {
            Hold h = HOLDS.get(i);
            Entity e = h.level.getEntity(h.entity);
            if (e == null || !e.isAlive() || h.level.getGameTime() >= h.until) {
                HOLDS.remove(i);
                continue;
            }
            Vec3 v = e.getDeltaMovement();
            e.setDeltaMovement(0, Math.min(0, v.y), 0);
            if (Mth.square(e.getX() - h.x) + Mth.square(e.getZ() - h.z) > 0.0025) {
                e.teleportTo(h.x, e.getY(), h.z);
            }
            if (e instanceof Mob mob) {
                mob.getNavigation().stop();
            }
        }
    }
}
