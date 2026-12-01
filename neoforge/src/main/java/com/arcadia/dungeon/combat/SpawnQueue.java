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
 * tick ({@link com.arcadia.dungeon.world.BuildBudget#mobsPerTick()}), et pas plus de
 * {@link BuildBudget#mobsPerServerTick()} par tick toutes parties confondues ({@link #take}). Une salle qui attend des
 * mobs n'est pas vidée.
 */
final class SpawnQueue {

    record Pending(String entity, BlockPos pos, int room, double health, double damage) {}

    /** Temps d'apparitions par tick, toutes parties confondues, compté depuis la première du tick. */
    private static final long BUDGET_NANOS = 2_000_000L;
    private static int budgetTick = -1;
    private static int budgetSpent;
    private static long budgetStart;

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

    /**
     * Une apparition de plus dans ce tick, toutes parties confondues ({@link BuildBudget#mobsPerServerTick()} au plus,
     * et 2 ms depuis la première) ? Cinq parties qui découvrent des salles ou appellent leurs renforts dans le même tick
     * se partagent le budget au lieu de l'additionner. Thread serveur.
     */
    static boolean take(ServerLevel level) {
        int tick = level.getServer().getTickCount();
        long now = System.nanoTime();
        if (tick != budgetTick) {
            budgetTick = tick;
            budgetSpent = 0;
            budgetStart = now;
        }
        if (budgetSpent >= BuildBudget.mobsPerServerTick() || budgetSpent > 0 && now - budgetStart > BUDGET_NANOS) {
            return false;
        }
        budgetSpent++;
        return true;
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
        for (int i = 0; i < BuildBudget.mobsPerTick() && !pending.isEmpty() && take(level); i++) {
            Pending next = poll();
            tracker.spawn(state, level, next.entity(), next.pos(), next.room(), next.health(), next.damage());
        }
    }

    void clear() {
        pending.clear();
        perRoom.clear();
    }
}
