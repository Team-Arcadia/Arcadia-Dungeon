package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.entity.FamiliarEntity;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.run.RunInstance;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

import java.util.List;

/**
 * Scénarios à 5 parties de 4 joueurs dans le sanctum : création à la suite (pic d1), charge (c), fin et nettoyage
 * (pic d2). En charge, chaque groupe a un joueur dans l'arène du boss et trois dans des salles de combat, changées
 * toutes les 15 s (nouvelles vagues, pièges des salles) ; un ennemi par partie tombe toutes les 2 s (morts, butin,
 * vagues suivantes) ; le boss passe en phase 2 à 20 s.
 */
final class PerfLoad {

    private static final int KILL_EVERY = 40;
    private static final int ROTATE_EVERY = 300;
    private static final int PHASE_TWO_AT = 400;

    private final PerfScenarios s;
    private final String dungeon;
    /** Préfixe des noms de scénario (vide pour le sanctum) et nom du lieu dans les libellés. */
    private final String tag;
    private final String place;
    private String during = "";

    PerfLoad(PerfScenarios scenarios) {
        this(scenarios, PerfScenarios.DUNGEON, "", "");
    }

    PerfLoad(PerfScenarios scenarios, String dungeon, String tag, String place) {
        this.s = scenarios;
        this.dungeon = dungeon;
        this.tag = tag;
        this.place = place;
    }

    List<ServerPlayer> group(int g) {
        return s.players.subList(g * 4, g * 4 + 4);
    }

    void plan() {
        String creation = tag + "d1. pic : création de 5 parties à la suite" + place
                + " (génération, pose, entrée, premières vagues)";
        PerfWorld.Counts[] before = new PerfWorld.Counts[1];
        s.driver.run("début : " + creation, () -> {
            before[0] = PerfWorld.counts(s.level);
            s.resetPeaks();
            PerfSampler.begin(creation);
            for (int g = 0; g < PerfScenarios.GROUPS; g++) {
                s.active.add(s.startGroup(group(g), dungeon, 4200 + g));
            }
        });
        s.driver.until("entrée des 5 groupes", 2400, () -> {
            for (int g = 0; g < PerfScenarios.GROUPS; g++) {
                if (!s.inside(group(g))) {
                    return false;
                }
            }
            return true;
        });
        s.driver.run("placement dans les salles", () -> rotate(0));
        s.driver.idle("premières vagues", 100);
        s.driver.run("fin : " + creation, () -> s.close(before[0]));

        s.measure(tag + "c. charge : 5 parties x 4 joueurs" + place + " (ennemis, vagues, pièges, boss, familiers)",
                PerfScenarios.LOAD,
                this::loadTick);
        s.driver.run("constats de la charge", () -> s.done.getLast().notes.add(during));

        String end = tag + "d2. pic : fin et nettoyage des 5 parties" + place + " (3 victoires, 2 arrêts)";
        s.driver.run("début : " + end, () -> {
            before[0] = PerfWorld.counts(s.level);
            s.resetPeaks();
            PerfSampler.begin(end);
            for (int g = 0; g < s.active.size(); g++) {
                ServerPlayer host = s.runs.player(s.active.get(g).run().host());
                boolean victory = g % 2 == 0;
                PerfSampler.command(Probe.Site.CMD_RUN, () -> victory
                        ? s.runs.forceVictory(host.getUUID()) : s.runs.stop(host.getUUID()));
            }
        });
        s.driver.until("nettoyage des instances", 4800, () -> s.idle()
                && s.players.stream().allMatch(p -> s.runs.runOf(p.getUUID()).isEmpty()));
        s.driver.idle("après le nettoyage", 40);
        s.driver.run("fin : " + end, () -> {
            s.close(before[0]);
            s.active.clear();
        });
    }

    private void loadTick(int t) {
        if (t % KILL_EVERY == 0) {
            for (RunInstance run : s.active) {
                s.someMob(run).ifPresent(Mob::kill);
            }
        }
        if (t > 0 && t % ROTATE_EVERY == 0) {
            rotate(t / ROTATE_EVERY);
        }
        if (t == PHASE_TWO_AT) {
            for (RunInstance run : s.active) {
                s.combat.boss(run).ifPresent(boss -> boss.setHealth(boss.getMaxHealth() * 0.4F));
            }
        }
        if (t == PerfScenarios.LOAD - 1) {
            during = census();
        }
    }

    /** Joueur 3 dans l'arène du boss, les autres dans des salles de combat (décalées de {@code step}). */
    private void rotate(int step) {
        for (int g = 0; g < s.active.size(); g++) {
            RunInstance run = s.active.get(g);
            List<Integer> rooms = s.combat.combatRooms(run);
            List<ServerPlayer> group = group(g);
            for (int i = 0; i < group.size(); i++) {
                ServerPlayer player = group.get(i);
                if (!s.runs.isInside(player)) {
                    continue;
                }
                if (i == 2) {
                    s.moveToBoss(player, run);
                } else if (!rooms.isEmpty()) {
                    int room = rooms.get((step * 3 + i) % rooms.size());
                    s.moveTo(player, run, s.roomSpot(run, room));
                }
            }
        }
    }

    private String census() {
        int enemies = 0;
        int familiars = 0;
        int traps = 0;
        int all = 0;
        for (Entity entity : s.level.getAllEntities()) {
            all++;
            if (entity instanceof EnemyEntity) {
                enemies++;
            } else if (entity instanceof FamiliarEntity) {
                familiars++;
            } else if (entity instanceof TrapCoreEntity) {
                traps++;
            }
        }
        long bosses = s.active.stream().filter(run -> s.combat.boss(run).isPresent()).count();
        long phaseTwo = s.active.stream().filter(run -> run.run().bossInPhaseTwo()).count();
        long cleared = s.active.stream().mapToLong(run -> s.combat.combatRooms(run).stream()
                .filter(room -> run.run().isRoomCleared(room)).count()).sum();
        return "en fin de charge : " + enemies + " ennemis du mod, " + familiars + " familiers, " + traps
                + " noyaux de pièges, " + bosses + " boss (" + phaseTwo + " en phase 2), " + cleared
                + " salles libérées en tout, " + all + " entités dans le niveau";
    }
}
