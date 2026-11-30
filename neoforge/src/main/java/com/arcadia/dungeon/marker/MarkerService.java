package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunListener;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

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
        MarkerContext context = new MarkerContext(level, entry.players, seed, (room, entity, at, count) ->
                combat.spawnWave(run, entity != null ? entity : run.definition().mobGroup(seed, room).entity(), at, count));
        entry.runtime = new MarkerRuntime(context, run.markers().all());
        entry.runtime.start();
        ArcadiaDungeon.LOGGER.info("marker event=started dungeon={} seed={} markers={} mechanisms={}",
                run.definition().id(), seed, run.markers().all().size(), entry.runtime.size());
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
        for (Entry entry : entries.values()) {
            if (entry.runtime != null && entry.players.contains(player) && entry.runtime.hasLeverAt(pos)) {
                return true;
            }
        }
        return false;
    }
}
