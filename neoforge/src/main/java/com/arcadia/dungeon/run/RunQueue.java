package com.arcadia.dungeon.run;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.server.ServerSettings;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Plafond des parties lancées en même temps ({@code maxConcurrentRuns}) et file d'attente simple : un lobby prêt à
 * partir quand tout est pris attend son tour, puis part seul dès qu'une partie se termine. Le serveur de GameTests
 * n'a pas de plafond, sauf si un test en impose un.
 */
final class RunQueue {

    private final Deque<RunInstance> waiting = new ArrayDeque<>();

    /** Parties qui tiennent une instance : compte à rebours, construction, jeu. */
    static int occupied(List<RunInstance> runs) {
        int count = 0;
        for (int i = 0; i < runs.size(); i++) {
            RunPhase phase = runs.get(i).phase();
            if (phase == RunPhase.COUNTDOWN || phase == RunPhase.BUILDING || phase == RunPhase.ACTIVE) {
                count++;
            }
        }
        return count;
    }

    static int cap(MinecraftServer server) {
        if (server instanceof GameTestServer && !ServerSettings.testCapSet()) {
            return Integer.MAX_VALUE;
        }
        return ServerSettings.maxConcurrentRuns();
    }

    boolean full(List<RunInstance> runs, MinecraftServer server) {
        return occupied(runs) >= cap(server);
    }

    boolean contains(RunInstance run) {
        return waiting.contains(run);
    }

    /** Range le lobby dans la file ; {@link RunAnswer#SERVER_BUSY} si elle est pleine. */
    RunAnswer enqueue(RunInstance run) {
        if (waiting.contains(run)) {
            return RunAnswer.QUEUED;
        }
        if (waiting.size() >= ServerSettings.runQueueSize()) {
            return RunAnswer.SERVER_BUSY;
        }
        waiting.addLast(run);
        ArcadiaDungeon.LOGGER.info("Partie en attente : donjon={} position={}", run.definition().id(), waiting.size());
        return RunAnswer.QUEUED;
    }

    /** Position (1 = la prochaine) dans la file, 0 si absent. */
    int position(RunInstance run) {
        int index = 1;
        for (RunInstance queued : waiting) {
            if (queued == run) {
                return index;
            }
            index++;
        }
        return 0;
    }

    void remove(RunInstance run) {
        waiting.remove(run);
    }

    void clear() {
        waiting.clear();
    }

    /** Une instance libre : le premier lobby encore valable part (l'hôte du moment le lance). */
    void tick(RunManager manager, List<RunInstance> runs, MinecraftServer server) {
        while (!waiting.isEmpty() && !full(runs, server)) {
            RunInstance run = waiting.pollFirst();
            if (!runs.contains(run) || run.phase() != RunPhase.LOBBY) {
                continue;
            }
            ServerPlayer host = manager.player(run.run().host());
            if (host == null) {
                continue;
            }
            RunAnswer answer = manager.start(host);
            if (!answer.ok()) {
                host.sendSystemMessage(answer.message());
            }
        }
    }
}
