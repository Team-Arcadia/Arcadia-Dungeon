package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.marker.ParamSpec;
import com.arcadia.dungeon.core.spawn.WavePlan;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Apparition d'ennemis d'un marqueur {@code wave_trigger} ({@link WavePlan}). Sans paramètre nouveau, une seule vague
 * part au déclenchement par l'ancien chemin ({@link MarkerContext.WaveSink#spawn}), à l'identique. Sinon : entrées,
 * vagues successives ou flux continu plafonné, déclencheur propre (salle, levier, ennemis morts), zone d'apparition
 * au sol et échelle ; quand tous ses mobs sont morts, ses vagues liées partent. Le tick n'alloue rien tant qu'aucun mob
 * n'apparaît.
 */
public final class WaveTrigger extends Mechanism {

    public static final int IDLE = 0;
    public static final int RUNNING = 1;
    public static final int DONE = 2;
    /** Examens entre deux recherches d'ennemis (déclencheur {@code cleared}). */
    private static final int CLEAR_SCAN = 4;
    /** Rayon de repli des déclencheurs {@code room} et {@code cleared} quand la salle est inconnue (essais). */
    private static final double NEAR = 12;

    private final List<BlockPos> points;
    private final WavePlan plan;
    private final List<WaveTrigger> next = new ArrayList<>();
    private final List<Spawned> alive = new ArrayList<>();
    private final List<Mob> enemies = new ArrayList<>();
    private boolean sourced;
    private int state = IDLE;
    private int spawned;
    private int wave;
    private int waveSpawned;
    private int waveDead;
    private int sinceWave;
    private int elapsed;
    private int sinceLast;
    private int clearScan;
    private boolean enemiesSeen;
    private int players = 1;

    /** Un mob apparu et sa vague. */
    private record Spawned(Mob mob, int wave) {}

    WaveTrigger(InstanceMarkers.Placed placed, List<BlockPos> linkedSpawns) {
        super(placed);
        this.points = List.copyOf(linkedSpawns);
        this.plan = WavePlan.of(placed.marker().params());
    }

    /** Vagues liées, lancées quand tous les mobs de celle-ci sont morts. */
    void links(List<Mechanism> targets) {
        for (Mechanism target : targets) {
            if (target instanceof WaveTrigger other) {
                next.add(other);
                other.sourced = true;
            }
        }
    }

    public WavePlan plan() {
        return plan;
    }

    public boolean hasFired() {
        return state != IDLE;
    }

    /** Mobs apparus depuis le déclenchement. */
    public int spawned() {
        return spawned;
    }

    /** {@link #IDLE}, {@link #RUNNING} ou {@link #DONE}. */
    public int state() {
        return state;
    }

    /** Vague en cours (1 à {@code waves}), 0 avant la première. */
    public int wave() {
        return wave;
    }

    /** Mobs de ce marqueur encore en vie (au dernier examen). */
    public int alive() {
        return alive.size();
    }

    @Override
    void trigger(MarkerContext context) {
        if (state != IDLE) {
            return;
        }
        if (plan.legacy() && next.isEmpty() && !placed.marker().isBox()) {
            // Ancien chemin, à l'identique : une vague aux mob_spawn liés ou au point du marqueur.
            state = DONE;
            spawned = context.waves().spawn(placed.room(), plan.entries().getFirst().entity(),
                    points.isEmpty() ? List.of(placed.min()) : points, plan.entries().getFirst().count());
            if (spawned == 0) {
                ArcadiaDungeon.LOGGER.warn("Marqueur {} : vague sans aucun mob", placed.id());
            }
            return;
        }
        state = RUNNING;
        players = Math.max(1, context.waves().players());
        // Flux continu : le premier mob tout de suite, les suivants à la cadence.
        sinceLast = 1_000_000;
        if (plan.mode() != WavePlan.Mode.CONTINUOUS) {
            spawnWave(context);
        }
    }

    @Override
    void tick(MarkerContext context) {
        if (state != RUNNING) {
            return;
        }
        elapsed++;
        sinceWave++;
        sinceLast++;
        if (plan.mode() == WavePlan.Mode.CONTINUOUS
                && plan.continuousMaySpawn(elapsed, sinceLast, alive.size(), spawned, players)) {
            sinceLast = 0;
            spawnOne(context, spawned, 0);
        }
    }

    @Override
    void scan(MarkerContext context) {
        if (state == IDLE) {
            // Essai de l'éditeur : seuls la vague essayée et ses liens partent.
            if (!context.preview() && startsNow(context)) {
                trigger(context);
            }
            return;
        }
        if (state != RUNNING) {
            return;
        }
        prune();
        boolean spawning = switch (plan.mode()) {
            case IMMEDIATE -> false;
            case WAVES -> {
                if (wave < plan.waves() && plan.nextWaveDue(sinceWave, waveSpawned, waveDead)) {
                    spawnWave(context);
                }
                yield wave < plan.waves();
            }
            case CONTINUOUS -> !plan.continuousOver(elapsed, spawned);
        };
        if (!spawning && alive.isEmpty()) {
            state = DONE;
            for (int i = 0; i < next.size(); i++) {
                next.get(i).trigger(context);
            }
        }
    }

    /** Déclencheur propre : un joueur dans la salle, ou les ennemis vus autour tous morts. */
    private boolean startsNow(MarkerContext context) {
        return switch (plan.start()) {
            case ROOM -> playerInRoom(context);
            case CLEARED -> !sourced && ++clearScan >= CLEAR_SCAN && cleared(context);
            default -> false;
        };
    }

    private void spawnWave(MarkerContext context) {
        wave++;
        sinceWave = 0;
        waveSpawned = 0;
        waveDead = 0;
        int size = plan.waveSize(players);
        for (int i = 0; i < size && alive.size() < WavePlan.MAX_ALIVE; i++) {
            spawnOne(context, i, wave);
        }
    }

    private void spawnOne(MarkerContext context, int index, int waveIndex) {
        ParamSpec.SpawnEntry entry = plan.entryAt(index, players);
        String entity = entry.entity();
        if (entity != null && !SpawnCatalog.allowed(entity)) {
            ArcadiaDungeon.LOGGER.warn("Marqueur {} : ennemi refusé {}", placed.id(), entity);
            return;
        }
        Mob mob = context.waves().spawnOne(placed.room(), entity, where(context, spawned), entry.level(),
                plan.depthScaling());
        if (mob != null) {
            alive.add(new Spawned(mob, waveIndex));
            spawned++;
            if (waveIndex == wave) {
                waveSpawned++;
            }
        }
    }

    /** Place du {@code index}-ième mob : points liés à tour de rôle, sinon au sol de la zone, sinon le point. */
    private BlockPos where(MarkerContext context, int index) {
        if (!points.isEmpty()) {
            return points.get(index % points.size());
        }
        BlockPos at = null;
        if (placed.marker().isBox()) {
            at = SpawnArea.pick(context.level(), context.level().random, minX, minY, minZ, maxX, maxY, maxZ, 0);
        } else if (plan.radius() > 0) {
            at = SpawnArea.pick(context.level(), context.level().random, minX, minY, minZ, minX, minY, minZ,
                    plan.radius());
        }
        return at != null ? at : placed.min();
    }

    /** Retire les mobs partis (morts ou retirés) et compte ceux de la vague en cours. */
    private void prune() {
        for (int i = alive.size() - 1; i >= 0; i--) {
            Spawned s = alive.get(i);
            if (s.mob().isRemoved() || !s.mob().isAlive()) {
                alive.remove(i);
                if (s.wave() == wave) {
                    waveDead++;
                }
            }
        }
    }

    private boolean playerInRoom(MarkerContext context) {
        AABB room = context.rooms().box(placed.room());
        List<ServerPlayer> list = context.players();
        for (int i = 0; i < list.size(); i++) {
            ServerPlayer p = list.get(i);
            if (!counts(p, context)) {
                continue;
            }
            double dx = p.getX() - centerX();
            double dz = p.getZ() - centerZ();
            if (room != null ? room.contains(p.getX(), p.getY() + 0.1, p.getZ()) : dx * dx + dz * dz <= NEAR * NEAR) {
                return true;
            }
        }
        return false;
    }

    /** Ennemis vus dans la salle (ou autour) puis tous morts. */
    private boolean cleared(MarkerContext context) {
        clearScan = 0;
        AABB box = context.rooms().box(placed.room());
        if (box == null) {
            box = new AABB(centerX() - NEAR, centerY() - 3, centerZ() - NEAR, centerX() + NEAR, centerY() + 6,
                    centerZ() + NEAR);
        }
        enemies.clear();
        context.level().getEntities(EntityTypeTest.forClass(Mob.class), box,
                mob -> mob instanceof Enemy && mob.isAlive(), enemies, 1);
        boolean any = !enemies.isEmpty();
        enemies.clear();
        if (any) {
            enemiesSeen = true;
            return false;
        }
        return enemiesSeen;
    }

    /** Essai depuis l'éditeur : part quel que soit son déclencheur. */
    void force(MarkerContext context) {
        trigger(context);
    }

    /** Mobs encore suivis (essais : retirés à la fin). */
    void discardAll() {
        for (int i = 0; i < alive.size(); i++) {
            alive.get(i).mob().discard();
        }
        alive.clear();
    }
}
