package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceSlots;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Scénarios du banc de charge, posés en étapes sur le {@link PerfBench.Driver}. */
final class PerfScenarios {

    static final String DUNGEON = "arcadia_dungeon:sanctum";
    static final String PEAKS = "arcadia_dungeon:peaks";
    /** Classes d'un groupe : deux Chasseurs (deux familiers), un Mage, un Gardien. */
    static final String[] CLASSES = {"arcadia_dungeon:hunter", "arcadia_dungeon:hunter", "arcadia_dungeon:mage",
            "arcadia_dungeon:guardian"};
    static final int PLAYERS = 20;
    static final int GROUPS = 5;
    static final int MEASURE = 600;
    static final int LOAD = 1200;
    static final int CYCLES = 30;
    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 480 * InstanceSlots.SPACING);
    static final BlockPos HALL = new BlockPos(-2_000_000, 90, -2_000_000);

    final GameTestHelper helper;
    final ServerLevel level;
    final PerfBench.Driver driver;
    final RunManager runs = ArcadiaDungeon.runs();
    final CombatTracker combat = ArcadiaDungeon.combat();
    final List<ServerPlayer> players = new ArrayList<>();
    final List<RunInstance> active = new ArrayList<>();
    final List<PerfSampler.Recorder> done = new ArrayList<>();
    /** Plus grands nombres de chunks chargés et de tickets forcés depuis la dernière remise à zéro. */
    int maxLoaded;
    int maxForced;
    long elapsed;

    PerfScenarios(GameTestHelper helper, PerfBench.Driver driver) {
        this.helper = helper;
        this.level = helper.getLevel();
        this.driver = driver;
    }

    void plan() {
        driver.everyTick(this::everyTick);
        driver.run("préparation", this::prepare);
        // a. Repos : 20 joueurs dans le monde normal, aucune partie.
        driver.idle("chauffe du repos", 100);
        measure("a. repos : 20 joueurs, aucune partie", MEASURE);
        // b. Lieu central : posé (pic), 20 joueurs dedans.
        // Chunks du lieu forcés avant la mesure (en jeu, l'opérateur qui pose le lieu s'y tient : ils sont chargés).
        driver.run("chunks du lieu central", () -> PerfLeaks.forceHall(level, true));
        driver.idle("chargement du lieu central", 40);
        spike("d0. pic : pose du lieu central (sanctuary place)", 40, () -> PerfSampler.command(
                Probe.Site.CMD_SANCTUARY_PLACE, () -> ArcadiaDungeon.sanctuary().place(level, HALL)));
        driver.run("entrée dans le lieu central", this::enterHall);
        driver.idle("chauffe du lieu central", 100);
        measure("b. lieu central : 20 joueurs", MEASURE);
        // d1 puis c : 5 parties de 4 joueurs dans le sanctum.
        new PerfLoad(this).plan();
        // Même charge dans les Cimes (kit à actes, éboulements, décors, boss à piliers).
        new PerfLoad(this, PEAKS, "cimes ", " dans les Cimes").plan();
        // d3, d4 : salle de brume et reconstruction du lieu central.
        spike("d3. pic : salle de brume (MistHallBuilder.build)", 400, () ->
                PerfSampler.command(Probe.Site.CMD_MIST_BUILD, () -> PerfLeaks.buildMistHall(level)));
        spike("d4. pic : reconstruction du lieu central (sanctuary rebuild)", 60, () ->
                PerfSampler.command(Probe.Site.CMD_SANCTUARY_REBUILD,
                        () -> ArcadiaDungeon.sanctuary().rebuild(level.getServer())));
        // e. Fuite : 30 cycles création → fin.
        new PerfLeaks(this).plan();
    }

    private void prepare() {
        runs.useSite(RunSite.fixed(level, BASE));
        // Décompte d'une seconde : la construction démarre dans le tick du mod (mesurée), pas dans l'appel du banc.
        runs.setCountdownTicks(20);
        BlockPos origin = helper.absolutePos(new BlockPos(1, 2, 1));
        for (int i = 0; i < PLAYERS; i++) {
            ServerPlayer player = PerfWorld.join(level, origin.offset(i % 5, 0, i / 5));
            if (!runs.selectClass(player, CLASSES[i % CLASSES.length]).ok()) {
                throw new IllegalStateException("classe refusée : " + CLASSES[i % CLASSES.length]);
            }
            players.add(player);
        }
    }

    private void enterHall() {
        var site = com.arcadia.dungeon.sanctuary.SanctuaryStore.get(level.getServer()).site();
        if (site == null) {
            throw new IllegalStateException("lieu central non posé");
        }
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer player = players.get(i);
            runs.teleport(player, level, site.x() + (i % 5) - 2, site.y(), site.z() + (i / 5) - 2, 0, 0);
            PerfWorld.track(player);
        }
    }

    /** Remet chaque joueur en vie et dans la carte des chunks ; suit les pics de chunks. */
    private void everyTick() {
        elapsed++;
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer player = players.get(i);
            player.setHealth(player.getMaxHealth());
            if (elapsed % 20 == 0) {
                PerfWorld.track(player);
            }
        }
        maxLoaded = Math.max(maxLoaded, level.getChunkSource().getLoadedChunksCount());
        maxForced = Math.max(maxForced, level.getForcedChunks().size());
    }

    // ---------------------------------------------------------------- mesures

    /** Mesure {@code ticks} ticks sous un nom de scénario. */
    void measure(String name, int ticks) {
        measure(name, ticks, t -> {});
    }

    void measure(String name, int ticks, java.util.function.IntConsumer each) {
        PerfWorld.Counts[] before = new PerfWorld.Counts[1];
        driver.run("début : " + name, () -> {
            before[0] = PerfWorld.counts(level);
            resetPeaks();
            PerfSampler.begin(name);
        });
        driver.then(name, t -> {
            each.accept(t);
            return t >= ticks;
        });
        driver.run("fin : " + name, () -> close(before[0]));
    }

    /** Pic : l'action est jouée dans le premier tick mesuré, puis {@code ticks} ticks sont relevés. */
    void spike(String name, int ticks, Runnable action) {
        PerfWorld.Counts[] before = new PerfWorld.Counts[1];
        driver.run("début : " + name, () -> {
            before[0] = PerfWorld.counts(level);
            resetPeaks();
            PerfSampler.begin(name);
            action.run();
        });
        driver.idle(name, ticks);
        driver.run("fin : " + name, () -> close(before[0]));
    }

    void resetPeaks() {
        maxLoaded = 0;
        maxForced = 0;
    }

    /** Ferme le scénario en cours avec ses comptes avant, pendant (maximum) et après. */
    PerfSampler.Recorder close(PerfWorld.Counts before) {
        PerfSampler.Recorder recorder = PerfSampler.end();
        PerfWorld.Counts after = PerfWorld.counts(level);
        recorder.notes.add("avant : " + before);
        recorder.notes.add("pendant (maximum) : chunks chargés " + maxLoaded + ", tickets forcés " + maxForced);
        recorder.notes.add("après : " + after);
        done.add(recorder);
        return recorder;
    }

    // ---------------------------------------------------------------- outils de partie

    /** Groupe de 4 : l'hôte crée, les autres rejoignent et se disent prêts, l'hôte lance. */
    RunInstance startGroup(List<ServerPlayer> group, long seed) {
        return startGroup(group, DUNGEON, seed);
    }

    RunInstance startGroup(List<ServerPlayer> group, String dungeon, long seed) {
        ServerPlayer host = group.getFirst();
        return PerfSampler.command(Probe.Site.CMD_RUN, () -> {
            if (!runs.create(host, dungeon, seed).ok()) {
                throw new IllegalStateException("création refusée");
            }
            for (int i = 1; i < group.size(); i++) {
                if (!runs.join(group.get(i), host.getUUID()).ok()) {
                    throw new IllegalStateException("jonction refusée");
                }
                runs.toggleReady(group.get(i));
            }
            if (!runs.start(host).ok()) {
                throw new IllegalStateException("lancement refusé");
            }
            return runs.runOf(host.getUUID()).orElseThrow();
        });
    }

    boolean inside(List<ServerPlayer> group) {
        return group.stream().allMatch(runs::isInside);
    }

    boolean outside(List<ServerPlayer> group) {
        return group.stream().allMatch(p -> runs.runOf(p.getUUID()).isEmpty());
    }

    boolean idle() {
        return ArcadiaDungeon.builder().idle() && ArcadiaDungeon.cleaner().idle();
    }

    /** Premier point d'apparition de la salle, sinon le départ. */
    BlockPos roomSpot(RunInstance run, int room) {
        var points = run.markers().spawnPoints(room);
        return points.isEmpty() ? run.playerSpawn() : points.getFirst().pos();
    }

    void moveTo(ServerPlayer player, RunInstance run, BlockPos at) {
        runs.teleport(player, run.level().orElseThrow(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        PerfWorld.track(player);
    }

    void moveToBoss(ServerPlayer player, RunInstance run) {
        moveTo(player, run, combat.bossRoom(run).spawn());
    }

    Optional<Mob> someMob(RunInstance run) {
        Mob boss = combat.boss(run).orElse(null);
        return combat.mobs(run).stream().filter(m -> m != boss && m.isAlive()).findFirst();
    }

    // ---------------------------------------------------------------- fin

    void finish() {
        for (ServerPlayer player : players) {
            runs.leave(player, com.arcadia.dungeon.core.run.LeaveReason.QUIT);
            PerfWorld.leave(player);
        }
        PerfLeaks.forceHall(level, false);
        runs.setCountdownTicks(0);
        String machine = "Machine : " + System.getProperty("os.name") + " " + System.getProperty("os.arch") + ", "
                + Runtime.getRuntime().availableProcessors() + " cœurs logiques, Java " + System.getProperty("java.version")
                + " (" + System.getProperty("java.vm.name") + "), tas max " + Runtime.getRuntime().maxMemory() / (1 << 20)
                + " Mo.";
        PerfReport.write(done, machine);
    }

    static String tables(Map<String, Integer> before, Map<String, Integer> after) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Integer> entry : after.entrySet()) {
            Integer was = before.get(entry.getKey());
            if (was == null || !was.equals(entry.getValue())) {
                out.append(out.isEmpty() ? "" : ", ").append(entry.getKey()).append(' ').append(was).append(" → ")
                        .append(entry.getValue());
            }
        }
        return out.isEmpty() ? "aucune table n'a grandi" : out.toString();
    }
}
