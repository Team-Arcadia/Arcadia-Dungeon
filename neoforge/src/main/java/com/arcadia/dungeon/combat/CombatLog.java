package com.arcadia.dungeon.combat;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.run.RunInstance;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Journaux structurés du combat : {@code combat event=<nom> dungeon=<id> seed=<n> clé=valeur…}.
 * Les dernières lignes sont gardées pour les tests ; les événements sont rares, jamais par tick.
 */
public final class CombatLog {

    private static final int KEPT = 64;
    private static final Deque<String> RECENT = new ArrayDeque<>();

    private CombatLog() {}

    static void info(RunInstance run, String event, Object... pairs) {
        String line = format(run, event, pairs);
        ArcadiaDungeon.LOGGER.info(line);
        keep(line);
    }

    static void error(RunInstance run, String event, Object... pairs) {
        String line = format(run, event, pairs);
        ArcadiaDungeon.LOGGER.error(line);
        keep(line);
    }

    /** @param pairs clés et valeurs alternées */
    public static String format(RunInstance run, String event, Object... pairs) {
        StringBuilder line = new StringBuilder("combat event=").append(event);
        if (run != null) {
            line.append(" dungeon=").append(run.definition().id()).append(" seed=").append(run.run().seed());
        }
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            line.append(' ').append(pairs[i]).append('=').append(pairs[i + 1]);
        }
        return line.toString();
    }

    /** Dernières lignes écrites, la plus ancienne d'abord. */
    public static synchronized List<String> recent() {
        return List.copyOf(RECENT);
    }

    private static synchronized void keep(String line) {
        if (RECENT.size() == KEPT) {
            RECENT.removeFirst();
        }
        RECENT.addLast(line);
    }
}
