package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.core.trap.TrapGeometry;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Coup d'un piège {@link ArcaneTrap}, serveur seul : qui est touché, quand, combien et comment (poussée,
 * immobilisation, ralentissement), sons des moments forts. Dégâts bornés par {@link TrapKind#hit} ; essai de
 * l'éditeur ({@link MarkerContext#preview()}) : rien n'est appliqué. Les mémoires de coups sont vidées à la fin
 * de chaque coup ; rien n'est alloué tant que personne n'est touché.
 */
public final class TrapStrike {

    /** Immobilisation des chaînes (ticks), à partir du tick {@link #SNARE_AT} du coup. */
    static final int SNARE_AT = 6;
    static final int SNARE_TICKS = 48;
    /** Tick du coup où les autres pièges frappent. */
    static final int PISTON_AT = 3;
    static final int RIFT_AT = 12;
    static final int GRIND_AT = 8;
    static final int BOLTS_AT = 6;
    static final int ARC_AT = 4;
    /** Tourelle : visée verrouillée ce nombre de ticks avant le tir. */
    static final int AIM_LEAD = 10;

    private final ArcaneTrap trap;
    private final TrapGeometry g;
    /** Dernier tick du coup où chaque joueur a été touché, ou masque des bouches qui l'ont touché. */
    private final Map<ServerPlayer, Integer> last = new IdentityHashMap<>();
    private final Map<ServerPlayer, Vec3> held = new IdentityHashMap<>();
    private double aimX;
    private double aimY;
    private double aimZ;
    private boolean aimed;
    private int hitsDealt;
    /** Éboulement ({@link TrapKind#ROCKFALL}) : impacts de la salve en cours. */
    private final RockVolley volley = new RockVolley();
    private int volleys;

    TrapStrike(ArcaneTrap trap) {
        this.trap = trap;
        this.g = trap.geometry;
    }

    /** Coups portés depuis le début (tests). */
    public int hitsDealt() {
        return hitsDealt;
    }

    /** Joueurs immobilisés en ce moment. */
    public int held() {
        return held.size();
    }

    // ---------------------------------------------------------------- moments

    void telegraph(MarkerContext context) {
        switch (trap.kind) {
            case STEAM_VENTS, PISTON_WALL -> sound(context, SoundEvents.FIRE_EXTINGUISH, 0.7f, 0.6f);
            case TESLA_COILS -> sound(context, SoundEvents.BEACON_ACTIVATE, 0.8f, 1.6f);
            case CRYSTAL_TURRET -> sound(context, ModSounds.TURRET_DEPLOY.get(), 1f, 0.8f);
            case PENDULUM, SAW_RAIL, GEAR_GRINDER -> sound(context, SoundEvents.GRINDSTONE_USE, 0.6f, 0.7f);
            case COLLAPSE_RIFT -> sound(context, SoundEvents.DEEPSLATE_BREAK, 1f, 0.5f);
            case ROCKFALL -> rockfall(context);
            default -> {
            }
        }
        sound(context, ModSounds.TELEGRAPH.get(), 0.9f, trap.kind == TrapKind.BOLT_RAIN ? 0.7f : 1f);
    }

    /** Chaque tick du télégraphe ({@code age} depuis son début). */
    void warn(MarkerContext context, int age) {
        if (trap.kind == TrapKind.STEAM_VENTS && age % 8 == 4) {
            sound(context, SoundEvents.FIRE_EXTINGUISH, 0.35f, 1.4f);
        } else if (trap.kind == TrapKind.PENDULUM && age % 6 == 0) {
            sound(context, SoundEvents.CHAIN_STEP, 0.6f, 0.6f);
        } else if (trap.kind == TrapKind.ROCKFALL && age % 12 == 6) {
            sound(context, ModSounds.PEAKS_DUST_FALL.get(), 0.6f, 0.8f + 0.02f * (age % 5));
        }
    }

    void begin(MarkerContext context) {
        last.clear();
        aimed = false;
        switch (trap.kind) {
            case CHAIN_SNARE -> sound(context, SoundEvents.CHAIN_BREAK, 1f, 0.6f);
            case PENDULUM -> sound(context, ModSounds.SWORD_SWING.get(), 1f, 0.5f);
            case PISTON_WALL -> sound(context, SoundEvents.PISTON_EXTEND, 1.2f, 0.6f);
            case COLLAPSE_RIFT -> sound(context, SoundEvents.ENDER_EYE_DEATH, 1f, 0.5f);
            case STEAM_VENTS -> sound(context, SoundEvents.LAVA_EXTINGUISH, 1f, 0.7f);
            case TESLA_COILS -> sound(context, SoundEvents.TRIDENT_THUNDER.value(), 0.5f, 1.8f);
            case GEAR_GRINDER -> sound(context, SoundEvents.ANVIL_USE, 0.8f, 0.5f);
            case BOLT_RAIN -> sound(context, ModSounds.BOSS_SLAM.get(), 0.7f, 1.4f);
            case CRYSTAL_TURRET -> sound(context, SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 0.8f);
            case SAW_RAIL -> sound(context, SoundEvents.GRINDSTONE_USE, 1f, 1.4f);
            case ROCKFALL -> {
            }
        }
    }

    /** Chaque tick du coup ({@code age} depuis son début). */
    void tick(MarkerContext context, int age) {
        List<ServerPlayer> players = context.players();
        switch (trap.kind) {
            case CHAIN_SNARE -> snare(context, players, age);
            case PENDULUM -> {
                double s = g.pendulum(age);
                for (int i = 0; i < players.size(); i++) {
                    ServerPlayer p = players.get(i);
                    if (target(p, context) && Math.abs(g.along(p.getX(), p.getZ()) - s) < 0.75 && ready(p, age)) {
                        double dir = Math.signum(g.pendulum(age + 1) - s);
                        hit(context, p, age, g.fx * dir * 0.7, 0.25, g.fz * dir * 0.7);
                    }
                }
            }
            case PISTON_WALL -> {
                if (age >= PISTON_AT && age <= PISTON_AT + 3) {
                    zone(context, players, age, g.fx * 1.7, 0.45, g.fz * 1.7);
                }
            }
            case COLLAPSE_RIFT -> {
                if (age >= RIFT_AT) {
                    for (int i = 0; i < players.size(); i++) {
                        ServerPlayer p = players.get(i);
                        if (target(p, context) && ready(p, age)) {
                            hit(context, p, age, 0, -0.1, 0);
                            effect(context, p, MobEffects.MOVEMENT_SLOWDOWN, 20, 1);
                        }
                    }
                }
            }
            case STEAM_VENTS -> vents(context, players, age);
            case TESLA_COILS -> {
                if (age >= ARC_AT) {
                    for (int i = 0; i < players.size(); i++) {
                        ServerPlayer p = players.get(i);
                        if (live(p, context) && g.arcDist2(p.getX(), p.getY() + 0.9, p.getZ()) < 0.9 && ready(p, age)) {
                            double lat = Math.signum(g.lateral(p.getX(), p.getZ()));
                            hit(context, p, age, -g.fz * lat * 0.5, 0.2, g.fx * lat * 0.5);
                        }
                    }
                    if (age % 10 == 4) {
                        sound(context, SoundEvents.BEEHIVE_WORK, 0.6f, 2f);
                    }
                }
            }
            case GEAR_GRINDER -> {
                if (age >= GRIND_AT) {
                    for (int i = 0; i < players.size(); i++) {
                        ServerPlayer p = players.get(i);
                        if (target(p, context) && ready(p, age)) {
                            hit(context, p, age, 0, 0.15, 0);
                            effect(context, p, MobEffects.MOVEMENT_SLOWDOWN, 30, 1);
                        }
                    }
                }
            }
            case BOLT_RAIN -> {
                if (age >= BOLTS_AT) {
                    zone(context, players, age, 0, 0, 0);
                }
            }
            case CRYSTAL_TURRET -> turret(context, players, age);
            case ROCKFALL -> {
                List<ServerPlayer> struck = volley.strike(context, age);
                for (int i = 0; i < struck.size(); i++) {
                    ServerPlayer p = struck.get(i);
                    double dx = p.getX() - g.coreX;
                    double dz = p.getZ() - g.coreZ;
                    double len = Math.max(0.5, Math.sqrt(dx * dx + dz * dz));
                    damage(context, p, dx / len * 0.35, 0.2, dz / len * 0.35);
                }
            }
            case SAW_RAIL -> {
                double s = g.saw(age);
                int pass = g.sawPass(age);
                for (int i = 0; i < players.size(); i++) {
                    ServerPlayer p = players.get(i);
                    if (target(p, context) && Math.abs(g.along(p.getX(), p.getZ()) - s) < 0.8) {
                        Integer mask = last.get(p);
                        int bit = 1 << pass;
                        if (mask == null || (mask & bit) == 0) {
                            last.put(p, (mask == null ? 0 : mask) | bit);
                            double lat = Math.signum(g.lateral(p.getX(), p.getZ()) + 1e-3);
                            damage(context, p, -g.fz * lat * 0.6, 0.3, g.fx * lat * 0.6);
                        }
                    }
                }
                if (age % 6 == 0) {
                    sound(context, SoundEvents.GRINDSTONE_USE, 0.5f, 1.8f);
                }
            }
        }
        if (!held.isEmpty()) {
            hold(age);
        }
    }

    /** Fin du coup (ou désarmement, fin de partie) : immobilisations levées, mémoires vidées. */
    void end(MarkerContext context) {
        volley.reset();
        held.clear();
        last.clear();
        aimed = false;
    }

    void disarmed(MarkerContext context) {
        sound(context, SoundEvents.ANVIL_DESTROY, 0.8f, 1.2f);
        sound(context, SoundEvents.AMETHYST_CLUSTER_BREAK, 1f, 0.7f);
    }

    void dented(MarkerContext context) {
        sound(context, SoundEvents.ANVIL_LAND, 0.5f, 1.6f);
    }

    // ---------------------------------------------------------------- pièges

    /** Rochers impacts tirés (seed de la partie, piège, salve), annoncés pour le premier tick du coup et après. */
    private void rockfall(MarkerContext context) {
        long seed = context.seed() * 0x9E3779B97F4A7C15L + trap.placed().id().hashCode() * 31L + trap.room * 7919L
                + volleys++;
        int wanted = Math.max(2, Math.min(8, g.sizeX * g.sizeZ / 3));
        volley.plan(context.level(), seed, trap.minX, trap.minY, trap.minZ, trap.maxX, trap.maxZ, wanted,
                TrapKind.ROCKFALL.activeTicks(1) / 2, 1.1f);
        volley.announce(context.level(), trap.telegraphTicks() + 1, 1.1f);
        sound(context, ModSounds.PEAKS_ROCK_CRACK.get(), 1f, 0.8f);
        sound(context, ModSounds.PEAKS_DUST_FALL.get(), 0.8f, 0.9f);
    }

    /** Salve en cours (tests). */
    public RockVolley volley() {
        return volley;
    }

    private void snare(MarkerContext context, List<ServerPlayer> players, int age) {
        if (age == SNARE_AT) {
            for (int i = 0; i < players.size(); i++) {
                ServerPlayer p = players.get(i);
                if (target(p, context)) {
                    damage(context, p, 0, 0, 0);
                    if (!context.preview()) {
                        held.put(p, p.position());
                        effect(context, p, MobEffects.MOVEMENT_SLOWDOWN, SNARE_TICKS, 6);
                    }
                }
            }
        }
        if (age == SNARE_AT + SNARE_TICKS) {
            held.clear();
            sound(context, SoundEvents.CHAIN_PLACE, 1f, 0.8f);
        }
    }

    private void vents(MarkerContext context, List<ServerPlayer> players, int age) {
        for (int v = 0; v < g.length; v++) {
            if (!TrapGeometry.ventActive(v, age)) {
                continue;
            }
            if (age == v * TrapKind.VENT_STEP) {
                double s = g.vent(v);
                context.level().playSound(null, g.lineX(s, 0), g.coreY, g.lineZ(s, 0), SoundEvents.FIRE_EXTINGUISH,
                        SoundSource.BLOCKS, 0.8f, 0.5f + v * 0.05f);
            }
            for (int i = 0; i < players.size(); i++) {
                ServerPlayer p = players.get(i);
                if (!target(p, context) || Math.abs(g.along(p.getX(), p.getZ()) - g.vent(v)) > 0.6) {
                    continue;
                }
                Integer mask = last.get(p);
                if (mask == null || (mask & 1 << v) == 0) {
                    last.put(p, (mask == null ? 0 : mask) | 1 << v);
                    damage(context, p, 0, 0.75, 0);
                }
            }
        }
    }

    private void turret(MarkerContext context, List<ServerPlayer> players, int age) {
        int period = TrapKind.TURRET_PERIOD;
        int local = age % period;
        // Tir n au tick n x période (n de 1 à TURRET_SHOTS), visée verrouillée AIM_LEAD ticks avant.
        if (local == period - AIM_LEAD && age / period + 1 <= TrapKind.TURRET_SHOTS) {
            ServerPlayer best = null;
            double bestD = g.radius * g.radius;
            for (int i = 0; i < players.size(); i++) {
                ServerPlayer p = players.get(i);
                double d = g.dist2(p.getX(), p.getY(), p.getZ());
                if (live(p, context) && d <= bestD && sees(context, p)) {
                    best = p;
                    bestD = d;
                }
            }
            aimed = best != null || context.preview();
            if (aimed) {
                // Essai sans cible à portée : la tourelle vise le sol devant elle.
                aimX = best != null ? best.getX() : g.lineX(4, 0);
                aimY = best != null ? best.getY() + 0.9 : g.coreY + 0.3;
                aimZ = best != null ? best.getZ() : g.lineZ(4, 0);
                if (trap.core() != null) {
                    trap.core().aim(aimX, aimY, aimZ);
                }
                sound(context, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.6f);
            }
        } else if (local == 0 && aimed && age / period >= 1) {
            // Le trait part vers le point visé : qui s'en est écarté à temps n'est pas touché.
            sound(context, ModSounds.TURRET_SHOOT.get(), 1f, 1.3f);
            for (int i = 0; i < players.size(); i++) {
                ServerPlayer p = players.get(i);
                double dx = p.getX() - aimX;
                double dy = p.getY() + 0.9 - aimY;
                double dz = p.getZ() - aimZ;
                if (live(p, context) && dx * dx + dy * dy + dz * dz < 1.1 && sees(context, p)) {
                    damage(context, p, dx * 0.3, 0.2, dz * 0.3);
                }
            }
            aimed = false;
        }
    }

    // ---------------------------------------------------------------- outils

    private void zone(MarkerContext context, List<ServerPlayer> players, int age, double kx, double ky, double kz) {
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            if (target(p, context) && ready(p, age)) {
                hit(context, p, age, kx, ky, kz);
            }
        }
    }

    /** Joueur vivant du piège dont les pieds sont dans la zone dangereuse. */
    private boolean target(ServerPlayer p, MarkerContext context) {
        return live(p, context) && g.feetIn(p.getX(), p.getY() + 0.01, p.getZ());
    }

    private static boolean live(ServerPlayer p, MarkerContext context) {
        return Mechanism.counts(p, context);
    }

    /** Peut être touché à ce tick (une fois par coup, ou tous les {@link TrapKind#hitEvery} ticks). */
    private boolean ready(ServerPlayer p, int age) {
        Integer at = last.get(p);
        int every = trap.kind.hitEvery();
        return at == null || every > 0 && age - at >= every;
    }

    private void hit(MarkerContext context, ServerPlayer p, int age, double kx, double ky, double kz) {
        last.put(p, age);
        damage(context, p, kx, ky, kz);
    }

    private void damage(MarkerContext context, ServerPlayer p, double kx, double ky, double kz) {
        hitsDealt++;
        if (context.preview()) {
            return;
        }
        double amount = trap.kind.hit(trap.power, context.rooms().damage(trap.room), p.getMaxHealth());
        ServerLevel level = context.level();
        p.hurt(level.damageSources().magic(), (float) amount);
        if (kx != 0 || ky != 0 || kz != 0) {
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x + kx, Math.max(v.y, 0) + ky, v.z + kz);
            p.hurtMarked = true;
        }
    }

    private static void effect(MarkerContext context, ServerPlayer p, Holder<net.minecraft.world.effect.MobEffect> effect,
                               int ticks, int amplifier) {
        if (!context.preview()) {
            p.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, false, true));
        }
    }

    /** Immobilisés : ramenés à leur place s'ils glissent (sans allocation : la position mémorisée reste). */
    private void hold(int age) {
        for (Map.Entry<ServerPlayer, Vec3> entry : held.entrySet()) {
            ServerPlayer p = entry.getKey();
            Vec3 at = entry.getValue();
            if (p.isRemoved() || !p.isAlive()) {
                continue;
            }
            double dx = p.getX() - at.x;
            double dz = p.getZ() - at.z;
            if (dx * dx + dz * dz > 0.09) {
                p.teleportTo(at.x, p.getY(), at.z);
            }
            p.setDeltaMovement(0, Math.min(0, p.getDeltaMovement().y), 0);
        }
    }

    private boolean sees(MarkerContext context, ServerPlayer p) {
        Vec3 from = new Vec3(g.coreX, g.coreY + 1.6, g.coreZ);
        Vec3 to = new Vec3(p.getX(), p.getY() + 1.2, p.getZ());
        BlockHitResult clip = context.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, p));
        return clip.getType() == HitResult.Type.MISS;
    }

    private void sound(MarkerContext context, SoundEvent sound, float volume, float pitch) {
        context.level().playSound(null, g.coreX, g.coreY + 0.5, g.coreZ, sound, SoundSource.HOSTILE, volume, pitch);
    }
}
