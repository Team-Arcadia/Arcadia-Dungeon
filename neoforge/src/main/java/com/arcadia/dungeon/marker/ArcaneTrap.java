package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.MarkerParams;
import com.arcadia.dungeon.core.trap.TrapGeometry;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.core.trap.TrapTrigger;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Piège {@code trap} : machine à états serveur (armement, repos, télégraphe, coup, recharge, épuisé, désarmé).
 * Le télégraphe précède toujours le coup ({@link TrapKind#minTelegraph}) ; le coup est porté par
 * {@link TrapStrike}. Un noyau ({@link TrapCoreEntity}) montre le mécanisme et son état aux clients ; frappé
 * trois fois, il désarme le piège. Un déclenchement part vers les liens après {@code chain_seconds}.
 */
public final class ArcaneTrap extends Mechanism {

    /** Coups sur le noyau pour désarmer, écart minimal entre deux coups, oubli des coups. */
    public static final int DISARM_HITS = 3;
    static final int HIT_GAP = 6;
    static final int HIT_FORGET = 100;
    /** Ticks entre deux recherches d'ennemis (déclencheur {@code cleared}). */
    static final int CLEAR_SCAN = 20;

    final TrapKind kind;
    final TrapTrigger trigger;
    final TrapGeometry geometry;
    final int room;
    private final int telegraph;
    private final int arming;
    private final int cooldownTicks;
    private final int offset;
    private final int chainDelay;
    private final boolean once;
    private final boolean disarmable;
    final double power;
    private final int facingIndex;
    private List<Mechanism> links = List.of();
    private final TrapStrike strike;

    private int state = TrapCoreEntity.ARMING;
    private int timer;
    private int chain = -1;
    private int fired;
    private int hits;
    private long lastHit = Long.MIN_VALUE / 2;
    private boolean enemiesSeen;
    private int clearScan;
    private final List<Mob> enemies = new ArrayList<>(8);
    private TrapCoreEntity core;
    private MarkerContext context;

    ArcaneTrap(InstanceMarkers.Placed placed) {
        super(placed);
        MarkerParams params = placed.marker().params();
        TrapKind parsed = TrapKind.parse(params.text("kind"));
        this.kind = parsed == null ? TrapKind.CHAIN_SNARE : parsed;
        this.trigger = TrapTrigger.parse(params.text("trigger"));
        this.telegraph = kind.telegraph(params.ticks("telegraph_seconds"));
        this.arming = params.ticks("arm_seconds");
        int cooldown = params.ticks("cooldown_seconds");
        this.cooldownTicks = cooldown > 0 ? cooldown : kind.defaultCooldown();
        this.offset = params.ticks("offset_seconds");
        this.chainDelay = params.ticks("chain_seconds");
        this.once = params.bool("once");
        this.disarmable = params.bool("disarmable");
        this.power = params.number("power");
        this.room = placed.room();
        Facing facing = placed.marker().facing();
        int fx = facing == null ? 0 : facing.dx();
        int fz = facing == null ? -1 : facing.dz();
        this.facingIndex = fz < 0 ? 0 : fx > 0 ? 1 : fz > 0 ? 2 : 3;
        double cx;
        double cz;
        if (kind.shape() == TrapKind.Shape.ZONE) {
            cx = (minX + maxX + 1) / 2.0;
            cz = (minZ + maxZ + 1) / 2.0;
        } else {
            cx = minX + 0.5;
            cz = minZ + 0.5;
        }
        this.geometry = new TrapGeometry(kind, fx, fz, cx, minY, cz, maxX - minX + 1, maxZ - minZ + 1,
                params.integer("length"), params.number("radius"));
        this.strike = new TrapStrike(this);
    }

    void links(List<Mechanism> targets) {
        this.links = List.copyOf(targets);
    }

    // ---------------------------------------------------------------- lecture (tests, diagnostic)

    public TrapKind kind() {
        return kind;
    }

    /** État courant ({@link TrapCoreEntity#IDLE}...). */
    public int state() {
        return state;
    }

    /** Déclenchements depuis le début. */
    public int fired() {
        return fired;
    }

    public int telegraphTicks() {
        return telegraph;
    }

    public TrapCoreEntity core() {
        return core;
    }

    public TrapStrike strike() {
        return strike;
    }

    // ---------------------------------------------------------------- cycle

    @Override
    void start(MarkerContext context) {
        TrapCoreEntity entity = ModEntities.TRAP_CORE.get().create(context.level());
        if (entity != null) {
            entity.setup(kind, trigger, facingIndex, geometry.length, geometry.sizeX, geometry.sizeZ,
                    (float) geometry.radius, this::struck);
            entity.moveTo(geometry.coreX, geometry.coreY, geometry.coreZ, facingIndex * 90F + 180F, 0);
            if (context.level().addFreshEntity(entity)) {
                core = entity;
            } else {
                ArcadiaDungeon.LOGGER.warn("Piège {} : noyau refusé par le niveau", placed.id());
            }
        }
        int wait = arming + (trigger == TrapTrigger.CYCLIC ? offset : 0);
        if (wait > 0) {
            enter(TrapCoreEntity.ARMING, wait);
        } else {
            enter(TrapCoreEntity.IDLE, trigger == TrapTrigger.CYCLIC ? cooldownTicks : 0);
        }
        this.context = context;
    }

    @Override
    void tick(MarkerContext context) {
        if (chain >= 0 && chain-- == 0) {
            for (int i = 0; i < links.size(); i++) {
                links.get(i).trigger(context);
            }
        }
        switch (state) {
            case TrapCoreEntity.ARMING -> {
                if (--timer <= 0) {
                    enter(TrapCoreEntity.IDLE, 0);
                    if (trigger == TrapTrigger.CYCLIC) {
                        arm(context);
                    }
                }
            }
            case TrapCoreEntity.IDLE -> {
                if (trigger == TrapTrigger.CYCLIC && --timer <= 0) {
                    arm(context);
                } else if (trigger == TrapTrigger.CLEARED && ++clearScan >= CLEAR_SCAN) {
                    clearScan = 0;
                    if (cleared(context)) {
                        arm(context);
                    }
                }
            }
            case TrapCoreEntity.TELEGRAPH -> {
                strike.warn(context, telegraph - timer);
                if (--timer <= 0) {
                    fired++;
                    strike.begin(context);
                    enter(TrapCoreEntity.ACTIVE, kind.activeTicks(geometry.length));
                }
            }
            case TrapCoreEntity.ACTIVE -> {
                int length = kind.activeTicks(geometry.length);
                strike.tick(context, length - timer);
                if (--timer <= 0) {
                    strike.end(context);
                    if (once) {
                        enter(TrapCoreEntity.SPENT, 0);
                    } else {
                        enter(TrapCoreEntity.COOLDOWN, cooldownTicks);
                    }
                }
            }
            case TrapCoreEntity.COOLDOWN -> {
                if (--timer <= 0) {
                    // Cyclique : la recharge est la période ; on repart aussitôt.
                    enter(TrapCoreEntity.IDLE, 0);
                    if (trigger == TrapTrigger.CYCLIC) {
                        arm(context);
                    }
                }
            }
            default -> {
            }
        }
    }

    @Override
    void scan(MarkerContext context) {
        if (state != TrapCoreEntity.IDLE) {
            return;
        }
        boolean go = switch (trigger) {
            case PLATE -> anyPlayer(context, Probe.PLATE);
            case BEAM -> anyPlayer(context, Probe.BEAM);
            case PROXIMITY -> anyPlayer(context, Probe.NEAR);
            case ROOM -> anyPlayer(context, Probe.ROOM);
            default -> false;
        };
        if (go) {
            arm(context);
        }
    }

    /** Lien (zone, levier, autre piège) : tout piège au repos part, quel que soit son déclencheur. */
    @Override
    void trigger(MarkerContext context) {
        if (state == TrapCoreEntity.IDLE) {
            arm(context);
        }
    }

    /** Essai depuis l'éditeur : part même en armement. */
    void force(MarkerContext context) {
        if (state == TrapCoreEntity.IDLE || state == TrapCoreEntity.ARMING || state == TrapCoreEntity.COOLDOWN) {
            arm(context);
        }
    }

    @Override
    void close(MarkerContext context) {
        strike.end(context);
        if (core != null) {
            core.discard();
            core = null;
        }
        chain = -1;
    }

    /** Vrai quand le piège ne fera plus rien (essais de l'éditeur). */
    boolean finished() {
        return state == TrapCoreEntity.SPENT || state == TrapCoreEntity.DISARMED || state == TrapCoreEntity.COOLDOWN;
    }

    private void arm(MarkerContext context) {
        enter(TrapCoreEntity.TELEGRAPH, telegraph);
        // Le tick du déclenchement ne compte pas : le télégraphe dure au moins son temps entier.
        timer++;
        strike.telegraph(context);
        if (!links.isEmpty()) {
            chain = chainDelay;
        }
    }

    private void enter(int next, int ticks) {
        state = next;
        timer = ticks;
        if (core != null && !core.isRemoved()) {
            core.state(next, ticks);
        }
    }

    // ---------------------------------------------------------------- désarmement

    /** Un joueur frappe le noyau. */
    void struck(ServerPlayer player) {
        MarkerContext context = this.context;
        if (context == null || !disarmable || state == TrapCoreEntity.DISARMED || state == TrapCoreEntity.SPENT
                || !context.players().contains(player) || !counts(player, context)) {
            return;
        }
        long now = context.level().getGameTime();
        if (now - lastHit < HIT_GAP) {
            return;
        }
        hits = now - lastHit > HIT_FORGET ? 1 : hits + 1;
        lastHit = now;
        if (hits >= DISARM_HITS) {
            strike.end(context);
            chain = -1;
            enter(TrapCoreEntity.DISARMED, 0);
            strike.disarmed(context);
        } else if (core != null) {
            core.hits(hits);
            strike.dented(context);
        }
    }

    // ---------------------------------------------------------------- présence

    private enum Probe { PLATE, BEAM, NEAR, ROOM }

    private boolean anyPlayer(MarkerContext context, Probe probe) {
        List<ServerPlayer> players = context.players();
        AABB roomBox = probe == Probe.ROOM ? context.rooms().box(room) : null;
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            if (!counts(p, context)) {
                continue;
            }
            boolean hit = switch (probe) {
                case PLATE -> geometry.onPlate(p.getX(), p.getY() + 0.01, p.getZ());
                case BEAM -> {
                    AABB b = p.getBoundingBox();
                    yield geometry.cutsBeam(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
                }
                case NEAR -> geometry.dist2(p.getX(), p.getY(), p.getZ()) <= geometry.radius * geometry.radius;
                case ROOM -> roomBox != null ? roomBox.contains(p.getX(), p.getY() + 0.1, p.getZ())
                        : geometry.dist2(p.getX(), p.getY(), p.getZ()) <= 144;
            };
            if (hit) {
                return true;
            }
        }
        return false;
    }

    /** Ennemis vus autour du noyau puis tous morts. */
    private boolean cleared(MarkerContext context) {
        double r = geometry.radius;
        AABB box = new AABB(geometry.coreX - r, geometry.coreY - 3, geometry.coreZ - r,
                geometry.coreX + r, geometry.coreY + 6, geometry.coreZ + r);
        enemies.clear();
        context.level().getEntities(EntityTypeTest.forClass(Mob.class), box,
                mob -> mob instanceof Enemy && mob.isAlive()
                        && !(mob instanceof com.arcadia.dungeon.entity.enemy.EnemyEntity enemy && enemy.isDummy()),
                enemies, 1);
        boolean any = !enemies.isEmpty();
        enemies.clear();
        if (any) {
            enemiesSeen = true;
            return false;
        }
        return enemiesSeen;
    }
}
