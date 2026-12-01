package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Fait vivre les marqueurs des parties (serveur autoritaire) : au début, un {@link MarkerRuntime} est
 * construit depuis les marqueurs posés de l'instance ; il tourne à chaque tick de la partie active et
 * s'arrête à la fin.
 */
public final class MarkerService implements RunListener {

    private static final class Entry {
        final List<ServerPlayer> players = new ArrayList<>();
        MarkerRuntime runtime;
    }

    private final CombatTracker combat;
    private final Map<RunInstance, Entry> entries = new HashMap<>();

    public MarkerService(CombatTracker combat) {
        this.combat = combat;
    }

    @Override
    public void playerEntered(RunInstance run, ServerPlayer player) {
        Entry entry = entries.computeIfAbsent(run, key -> new Entry());
        if (!entry.players.contains(player)) {
            entry.players.add(player);
        }
    }

    @Override
    public void playerRespawned(RunInstance run, ServerPlayer player) {
        playerEntered(run, player);
    }

    @Override
    public void playerLeaving(RunInstance run, ServerPlayer player) {
        Entry entry = entries.get(run);
        if (entry != null) {
            entry.players.remove(player);
        }
    }

    @Override
    public void started(RunInstance run) {
        ServerLevel level = run.level().orElse(null);
        if (level == null) {
            return;
        }
        Entry entry = entries.computeIfAbsent(run, key -> new Entry());
        long seed = run.run().seed();
        MarkerContext context = new MarkerContext(level, entry.players, seed, sink(run, seed), rooms(run), false);
        entry.runtime = new MarkerRuntime(context, run.markers().all());
        entry.runtime.start();
        ArcadiaDungeon.LOGGER.info("marker event=started dungeon={} seed={} markers={} mechanisms={}",
                run.definition().id(), seed, run.markers().all().size(), entry.runtime.size());
    }

    /** Vagues des marqueurs : mobs suivis par le combat de la partie ; type nul : celui tiré pour la salle. */
    private MarkerContext.WaveSink sink(RunInstance run, long seed) {
        return new MarkerContext.WaveSink() {
            @Override
            public int spawn(int room, String entity, List<BlockPos> at, int count) {
                return combat.spawnWave(run, entity != null ? entity : run.definition().mobGroup(seed, room).entity(),
                        at, count);
            }

            @Override
            public net.minecraft.world.entity.Mob spawnOne(int room, String entity, BlockPos at, int level, boolean depth) {
                return combat.spawnMarkerMob(run, entity != null ? entity : run.definition().mobGroup(seed, room).entity(),
                        at, room, level, depth);
            }

            @Override
            public int players() {
                return run.run().playerCount();
            }
        };
    }

    /** Bornes des salles et dégâts selon leur profondeur (pièges {@code trap}), calculés une fois au départ. */
    private static MarkerContext.Rooms rooms(RunInstance run) {
        List<PlacedPiece> pieces = run.dungeon().map(dungeon -> dungeon.layout().pieces()).orElse(List.of());
        BlockPos origin = run.origin().orElse(BlockPos.ZERO);
        AABB[] boxes = new AABB[pieces.size()];
        double[] damage = new double[pieces.size()];
        for (int i = 0; i < pieces.size(); i++) {
            PlacedPiece piece = pieces.get(i);
            int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE;
            int x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
            for (Cell cell : piece.footprint()) {
                x0 = Math.min(x0, cell.x());
                y0 = Math.min(y0, cell.y());
                z0 = Math.min(z0, cell.z());
                x1 = Math.max(x1, cell.x());
                y1 = Math.max(y1, cell.y());
                z1 = Math.max(z1, cell.z());
            }
            boxes[i] = new AABB(origin.getX() + x0 * Grid.CELL, origin.getY() + y0 * Grid.CELL, origin.getZ() + z0 * Grid.CELL,
                    origin.getX() + (x1 + 1) * Grid.CELL, origin.getY() + (y1 + 1) * Grid.CELL,
                    origin.getZ() + (z1 + 1) * Grid.CELL);
            // Un piège blesse comme un mob de la salle face à un joueur seul : la profondeur compte, pas le groupe.
            damage[i] = run.definition().damageMultiplier(1, piece.depth());
        }
        return new MarkerContext.Rooms() {
            @Override
            public AABB box(int room) {
                return room >= 0 && room < boxes.length ? boxes[room] : null;
            }

            @Override
            public double damage(int room) {
                return room >= 0 && room < damage.length ? damage[room] : 1;
            }
        };
    }

    @Override
    public void tick(RunInstance run) {
        Entry entry = entries.get(run);
        if (entry != null && entry.runtime != null) {
            entry.runtime.tick();
        }
    }

    @Override
    public void ended(RunInstance run, RunResult result) {
        Entry entry = entries.remove(run);
        if (entry != null) {
            if (entry.runtime != null) {
                entry.runtime.close();
            }
            entry.players.clear();
        }
    }

    /** Parties suivies (diagnostic). */
    public int trackedRuns() {
        return entries.size();
    }

    /** Parties disparues sans {@link #ended} (écouteur en échec) : fermées et oubliées. */
    public void retainRuns(java.util.function.Predicate<RunInstance> live) {
        entries.entrySet().removeIf(e -> {
            if (live.test(e.getKey())) {
                return false;
            }
            if (e.getValue().runtime != null) {
                e.getValue().runtime.close();
            }
            return true;
        });
    }

    /** Arrêt du serveur : les parties sont perdues, rien n'est gardé. */
    public void clear() {
        entries.values().forEach(entry -> {
            if (entry.runtime != null) {
                entry.runtime.close();
            }
        });
        entries.clear();
    }

    public Optional<MarkerRuntime> runtime(RunInstance run) {
        Entry entry = entries.get(run);
        return entry == null ? Optional.empty() : Optional.ofNullable(entry.runtime);
    }

    /** Vrai si un coffre marqué de cette partie est à cette position. */
    public boolean hasChestAt(RunInstance run, BlockPos pos) {
        Entry entry = entries.get(run);
        return entry != null && entry.runtime != null && entry.runtime.hasChestAt(pos);
    }

    /** Vrai si le joueur est dans une partie dont un levier marqué est à cette position. */
    public boolean allowsLever(ServerPlayer player, BlockPos pos) {
        if (entries.isEmpty()) {
            // Aucune partie : sortie immédiate (chaque clic droit du serveur passe ici).
            return false;
        }
        for (Entry entry : entries.values()) {
            if (entry.runtime != null && entry.players.contains(player) && entry.runtime.hasLeverAt(pos)) {
                return true;
            }
        }
        return false;
    }
}
