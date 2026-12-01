package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.perf.Probe;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.BooleanSupplier;

/**
 * Banc de charge côté serveur (docs/PERF.md), hors de la suite normale : {@code ./gradlew :neoforge:runGameTestServer
 * -Pgametests=bench}. Un seul test joue les scénarios à la suite (repos, lieu central, création, charge, fin,
 * salle de brume, reconstruction, fuite) et écrit {@code run/gametest/perf/bench-summary.md} et {@code bench-raw.csv}.
 * Ne vérifie rien du jeu : il échoue seulement si un scénario ne peut pas se jouer.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_bench")
@PrefixGameTestTemplate(false)
public final class PerfBench {

    private PerfBench() {}

    @GameTest(template = "empty", timeoutTicks = 40_000, batch = "bench")
    public static void loadBench(GameTestHelper helper) {
        if (!Probe.ON) {
            throw new GameTestAssertException("sonde éteinte : lancer avec -Pgametests=bench");
        }
        PerfSampler.hook();
        Driver driver = new Driver();
        PerfScenarios scenarios = new PerfScenarios(helper, driver);
        scenarios.plan();
        helper.startSequence()
                .thenWaitUntil(() -> {
                    if (!driver.tick()) {
                        throw new GameTestAssertException("banc en cours : " + driver.label());
                    }
                })
                .thenExecute(scenarios::finish)
                .thenSucceed();
    }

    /** Étapes jouées l'une après l'autre, une par tick au plus. */
    static final class Driver {

        /** Une étape : {@code tick} reçoit le nombre de ticks passés dans l'étape, rend vrai quand elle est finie. */
        interface Step {
            boolean tick(int t);
        }

        private record Labeled(String label, Step step) {}

        private final Deque<Labeled> steps = new ArrayDeque<>();
        private Runnable everyTick = () -> {};
        private int t;
        private String failure;

        void everyTick(Runnable task) {
            this.everyTick = task;
        }

        void then(String label, Step step) {
            steps.add(new Labeled(label, step));
        }

        void run(String label, Runnable task) {
            then(label, t -> {
                task.run();
                return true;
            });
        }

        void idle(String label, int ticks) {
            then(label, t -> t >= ticks);
        }

        /** Attend la condition, au plus {@code max} ticks (sinon le banc échoue). */
        void until(String label, int max, BooleanSupplier done) {
            then(label, t -> {
                if (done.getAsBoolean()) {
                    return true;
                }
                if (t >= max) {
                    throw new IllegalStateException("délai dépassé : " + label);
                }
                return false;
            });
        }

        String label() {
            return steps.isEmpty() ? "fini" : steps.peek().label();
        }

        /** @return vrai quand toutes les étapes sont jouées */
        boolean tick() {
            if (failure != null) {
                throw new IllegalStateException(failure);
            }
            everyTick.run();
            Labeled current = steps.peek();
            if (current == null) {
                return true;
            }
            try {
                if (current.step().tick(t++)) {
                    steps.poll();
                    t = 0;
                }
            } catch (RuntimeException e) {
                failure = current.label() + " : " + e.getMessage();
                ArcadiaDungeon.LOGGER.error("Banc de charge : échec à l'étape {}", current.label(), e);
                throw e;
            }
            return steps.isEmpty();
        }
    }
}
