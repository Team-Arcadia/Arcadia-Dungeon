package com.arcadia.dungeon.combat;

import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.world.BuildBudget;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * Mobs d'une salle encore à poser : l'entrée dans une salle pose les premiers tout de suite, les suivants quelques par
 * tick ({@link com.arcadia.dungeon.world.BuildBudget#mobsPerTick()}). Une salle qui attend des mobs n'est pas vidée.
 */
final class SpawnQueue {

    record Pending(String entity, BlockPos pos, int room, double health, double damage) {}

    private final ArrayDeque<Pending> pending = new ArrayDeque<>();
    private final Map<Integer, Integer> perRoom = new HashMap<>();

    void add(Pending spawn) {
        pending.add(spawn);
        perRoom.merge(spawn.room(), 1, Integer::sum);
    }

    boolean isEmpty() {
        return pending.isEmpty();
    }

    /** Vrai si des mobs de cette salle attendent encore. */
    boolean waiting(int room) {
        return perRoom.getOrDefault(room, 0) > 0;
    }

    /** Retire le suivant, ou {@code null}. */
    Pending poll() {
        Pending next = pending.poll();
        if (next != null) {
            perRoom.merge(next.room(), -1, Integer::sum);
        }
        return next;
    }

    /** Pose des mobs en attente, au plus {@link BuildBudget#mobsPerTick()} par tick. */
    void drain(CombatTracker tracker, CombatState state) {
        ServerLevel level = state.run.level().orElse(null);
        if (level == null || state.run.phase() != RunPhase.ACTIVE) {
            clear();
            return;
        }
        for (int i = 0; i < BuildBudget.mobsPerTick() && !pending.isEmpty(); i++) {
            Pending next = poll();
            tracker.spawn(state, level, next.entity(), next.pos(), next.room(), next.health(), next.damage());
        }
    }

    void clear() {
        pending.clear();
        perRoom.clear();
    }
}
