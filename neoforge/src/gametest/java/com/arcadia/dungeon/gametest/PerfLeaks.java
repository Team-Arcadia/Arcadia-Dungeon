package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;

/**
 * Fuite (e) : 30 cycles création → fin d'une partie de 4 joueurs (une victoire sur deux, sinon un arrêt), puis
 * comparaison des entités, chunks chargés, tickets forcés, niveaux, emplacements et tables internes du mod avec
 * leur état de départ. Aussi les outils des pics hors partie (salle de brume, chunks du lieu central).
 */
final class PerfLeaks {

    private static final int SETTLE = 200;
    private final PerfScenarios s;
    private PerfWorld.Counts before;
    private Map<String, Integer> tablesBefore;
    private RunInstance run;
    private int cycle;

    PerfLeaks(PerfScenarios scenarios) {
        this.s = scenarios;
    }

    private List<ServerPlayer> group() {
        return s.players.subList(0, 4);
    }

    void plan() {
        String name = "e. fuite : " + PerfScenarios.CYCLES + " cycles création → fin (4 joueurs)";
        s.driver.until("repos avant les cycles", 4800, s::idle);
        s.driver.idle("état de départ", SETTLE);
        s.driver.run("début : " + name, () -> {
            before = PerfWorld.counts(s.level);
            tablesBefore = PerfWorld.tables();
            s.resetPeaks();
            PerfSampler.begin(name);
        });
        for (int i = 0; i < PerfScenarios.CYCLES; i++) {
            int index = i;
            s.driver.run("cycle " + i + " : création", () -> {
                cycle = index;
                run = s.startGroup(group(), 9000 + index);
            });
            s.driver.until("cycle " + i + " : entrée", 2400, () -> s.inside(group()));
            s.driver.run("cycle " + i + " : salles", () -> {
                List<Integer> rooms = s.combat.combatRooms(run);
                if (!rooms.isEmpty()) {
                    s.moveTo(group().get(0), run, s.roomSpot(run, rooms.getFirst()));
                }
                s.moveToBoss(group().get(2), run);
            });
            s.driver.idle("cycle " + i + " : combat", 60);
            s.driver.run("cycle " + i + " : fin", () -> {
                ServerPlayer host = s.runs.player(run.run().host());
                PerfSampler.command(Probe.Site.CMD_RUN, () -> cycle % 2 == 0
                        ? s.runs.forceVictory(host.getUUID()) : s.runs.stop(host.getUUID()));
            });
            s.driver.until("cycle " + i + " : nettoyage", 4800,
                    () -> s.idle() && s.outside(group()));
        }
        s.driver.idle("retour au calme", SETTLE);
        s.driver.run("fin : " + name, () -> {
            PerfSampler.Recorder recorder = s.close(before);
            PerfWorld.Counts after = PerfWorld.counts(s.level);
            boolean same = after.entities() == before.entities() && after.modEntities() == before.modEntities()
                    && after.forcedChunks() == before.forcedChunks() && after.levels() == before.levels()
                    && after.slots() == before.slots();
            recorder.notes.add("bilan : " + (same ? "entités, tickets forcés, niveaux et emplacements revenus au départ"
                    : "ÉCART entre départ et arrivée") + " ; chunks chargés " + before.loadedChunks() + " → "
                    + after.loadedChunks() + " (déchargement laissé à Minecraft)");
            recorder.notes.add("tables internes : " + PerfScenarios.tables(tablesBefore, PerfWorld.tables()));
        });
    }

    // ---------------------------------------------------------------- outils des pics

    static void forceHall(ServerLevel level, boolean forced) {
        for (int cx = PerfScenarios.HALL.getX() >> 4; cx <= (PerfScenarios.HALL.getX() + 48) >> 4; cx++) {
            for (int cz = PerfScenarios.HALL.getZ() >> 4; cz <= (PerfScenarios.HALL.getZ() + 48) >> 4; cz++) {
                level.setChunkForced(cx, cz, forced);
            }
        }
    }

    /**
     * Salle de brume comme en jeu ({@code MistTravel.ensureBuilt}) : plan calculé hors du thread serveur par
     * {@code Planner}, puis pose dans la file commune. {@code MistHallBuilder} est réservé à son paquet : appelé par
     * réflexion, dans le niveau du test.
     */
    static Integer buildMistHall(ServerLevel level) {
        try {
            Class<?> type = Class.forName("com.arcadia.dungeon.mist.MistHallBuilder");
            var plan = type.getDeclaredMethod("plan");
            plan.setAccessible(true);
            var task = type.getDeclaredMethod("task", ServerLevel.class, java.util.function.IntConsumer.class, Runnable.class);
            task.setAccessible(true);
            com.arcadia.dungeon.world.Planner.compute(() -> {
                try {
                    return plan.invoke(null);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }, (builder, error) -> level.getServer().execute(() -> {
                if (builder == null) {
                    throw new IllegalStateException("plan de la salle de brume impossible", error);
                }
                try {
                    com.arcadia.dungeon.world.WorldWork.submit((com.arcadia.dungeon.world.WorldWork.Task)
                            task.invoke(builder, level, (java.util.function.IntConsumer) n -> {}, (Runnable) () -> {}));
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }));
            return 0;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("MistHallBuilder injoignable", e);
        }
    }
}
