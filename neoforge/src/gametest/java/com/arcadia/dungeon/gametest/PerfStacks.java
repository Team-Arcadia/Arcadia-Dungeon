package com.arcadia.dungeon.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Échantillons de pile du thread serveur pendant les ticks lourds du banc (diagnostic des pics) : un fil à part relève
 * la pile toutes les millisecondes environ ; à la fin d'un tick, les relevés ne sont gardés que si le mod a bloqué le
 * thread plus de {@link #HEAVY_MS} ms. Pour chaque tick gardé, les appels les plus vus sous le mod (dernier cadre du mod,
 * premier cadre appelé, cadre en cours) sont écrits dans {@code perf/bench-stacks.md}.
 */
final class PerfStacks {

    static final double HEAVY_MS = 8;
    private static final int TOP = 12;

    private record Sample(long tick, StackTraceElement[] stack) {}

    private static final ConcurrentLinkedQueue<Sample> SAMPLES = new ConcurrentLinkedQueue<>();
    private static final StringBuilder OUT = new StringBuilder();
    private static volatile Thread server;
    private static volatile long tick;
    private static volatile boolean running;

    private PerfStacks() {}

    static void start(Thread serverThread) {
        if (running) {
            return;
        }
        server = serverThread;
        running = true;
        Thread sampler = new Thread(() -> {
            while (running) {
                Thread target = server;
                if (target != null) {
                    SAMPLES.add(new Sample(tick, target.getStackTrace()));
                }
                try {
                    Thread.sleep(1);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "banc : échantillons de pile");
        sampler.setDaemon(true);
        sampler.start();
    }

    static void stop() {
        running = false;
    }

    /** Fin d'un tick : relevés gardés si le tick est lourd, jetés sinon. */
    static void endTick(String scenario, int index, double blockMs, double wallMs) {
        long current = tick++;
        List<StackTraceElement[]> kept = new ArrayList<>();
        Sample sample;
        while ((sample = SAMPLES.peek()) != null && sample.tick() <= current) {
            SAMPLES.poll();
            if (blockMs >= HEAVY_MS) {
                kept.add(sample.stack());
            }
        }
        if (kept.isEmpty()) {
            return;
        }
        Map<String, Integer> counts = new HashMap<>();
        int inMod = 0;
        for (StackTraceElement[] stack : kept) {
            int mod = -1;
            for (int i = 0; i < stack.length; i++) {
                String cls = stack[i].getClassName();
                if (cls.startsWith("com.arcadia.dungeon.") && !cls.startsWith("com.arcadia.dungeon.gametest.")
                        && !cls.startsWith("com.arcadia.dungeon.perf.")) {
                    mod = i;
                    break;
                }
            }
            if (mod < 0) {
                continue;
            }
            inMod++;
            String callee = mod > 0 ? frame(stack[mod - 1]) : "-";
            String key = frame(stack[mod]) + " → " + callee + " … " + frame(stack[0]);
            counts.merge(key, 1, Integer::sum);
        }
        if (inMod == 0) {
            return;
        }
        OUT.append("\n### ").append(scenario).append(", tick ").append(index).append(" : blocage ")
                .append(PerfReport.f(blockMs)).append(" ms, tick ").append(PerfReport.f(wallMs)).append(" ms, ")
                .append(inMod).append(" relevés dans le mod sur ").append(kept.size()).append("\n\n");
        counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(TOP)
                .forEach(e -> OUT.append("- ").append(e.getValue()).append(" × `").append(e.getKey()).append("`\n"));
    }

    private static String frame(StackTraceElement e) {
        String cls = e.getClassName();
        return cls.substring(cls.lastIndexOf('.') + 1) + "." + e.getMethodName() + ":" + e.getLineNumber();
    }

    static String report() {
        return "# Banc de charge : piles des ticks lourds (mod > " + PerfReport.f(HEAVY_MS) + " ms)\n\n"
                + "Clé : dernier cadre du mod → cadre appelé … cadre en cours (échantillon toutes les ~1 ms).\n" + OUT;
    }
}
