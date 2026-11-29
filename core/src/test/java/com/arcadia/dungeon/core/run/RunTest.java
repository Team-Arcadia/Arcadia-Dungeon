package com.arcadia.dungeon.core.run;

import com.arcadia.dungeon.core.TestData;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunTest {

    private static final UUID ANNA = new UUID(0, 1);
    private static final UUID BORIS = new UUID(0, 2);
    private static final UUID CARL = new UUID(0, 3);
    private static final String MAGE = "arcadia_dungeon:mage";
    private static final String GUARDIAN = "arcadia_dungeon:guardian";

    private static final DungeonDefinition DUNGEON = TestData.bundledDungeon();

    private static Run lobby() {
        return new Run(DUNGEON, 42, ANNA, MAGE, 3);
    }

    /** Une partie active à deux joueurs, avec les salles 1, 2 et 5. */
    private static Run active() {
        Run run = lobby();
        run.join(BORIS, GUARDIAN);
        run.start(ANNA);
        ticks(run, 3);
        run.buildSucceeded(List.of(1, 2, 5));
        run.drainEvents();
        return run;
    }

    private static void ticks(Run run, int count) {
        for (int i = 0; i < count; i++) {
            run.tick();
        }
    }

    private static RunResult ended(List<RunEvent> events) {
        return ((RunEvent.Ended) events.getLast()).result();
    }

    @Test
    void goesThroughEveryPhase() {
        Run run = lobby();
        assertEquals(RunPhase.LOBBY, run.phase());
        assertEquals(Refusal.NONE, run.start(ANNA));
        assertEquals(RunPhase.COUNTDOWN, run.phase());
        assertEquals(List.of(new RunEvent.CountdownStarted(3)), run.drainEvents());
        ticks(run, 2);
        assertEquals(1, run.countdownTicks());
        assertTrue(run.drainEvents().isEmpty());
        run.tick();
        assertEquals(RunPhase.BUILDING, run.phase());
        assertEquals(List.of(new RunEvent.BuildRequested(42)), run.drainEvents());
        ticks(run, 50);
        assertEquals(0, run.elapsedTicks());
        run.buildSucceeded(List.of(1));
        assertEquals(RunPhase.ACTIVE, run.phase());
        assertEquals(List.of(new RunEvent.Started()), run.drainEvents());
        run.enterRoom(ANNA, 1);
        run.clearRoom(1);
        run.startBoss(ANNA);
        run.startBossPhaseTwo();
        ticks(run, 7);
        run.defeatBoss();
        assertEquals(RunPhase.ENDED, run.phase());
        List<RunEvent> events = run.drainEvents();
        assertEquals(List.of(new RunEvent.RoomDiscovered(1), new RunEvent.RoomCleared(1),
                new RunEvent.BossStarted(), new RunEvent.BossPhaseTwo()), events.subList(0, 4));
        RunResult result = ended(events);
        assertEquals(Outcome.VICTORY, result.outcome());
        assertEquals(EndReason.BOSS_KILLED, result.reason());
        assertEquals(7, result.durationTicks());
        assertEquals(1, result.roomsCleared());
        assertEquals(1, result.roomsTotal());
        assertEquals(42, result.seed());
        assertEquals(DUNGEON.id(), result.dungeonId());
        assertEquals(result, run.result().orElseThrow());
        PlayerReward reward = result.rewards().get(ANNA);
        assertEquals(15 + 100 + 50, reward.xp());
        assertEquals(MAGE, reward.classId());
        assertEquals(DUNGEON.rewards().items(), reward.items());
    }

    @Test
    void defaultCountdownAndImmediateStart() {
        Run slow = new Run(DUNGEON, 1, ANNA, MAGE);
        slow.start(ANNA);
        assertEquals(Run.DEFAULT_COUNTDOWN_TICKS, slow.countdownTicks());

        Run fast = new Run(DUNGEON, 1, ANNA, MAGE, 0);
        fast.start(ANNA);
        assertEquals(RunPhase.BUILDING, fast.phase());
        assertEquals(List.of(new RunEvent.CountdownStarted(0), new RunEvent.BuildRequested(1)), fast.drainEvents());
        assertThrows(IllegalArgumentException.class, () -> new Run(DUNGEON, 1, ANNA, MAGE, -1));
    }

    @Test
    void lobbyAcceptsUpToFourPlayers() {
        Run run = lobby();
        assertEquals(Refusal.NONE, run.join(BORIS, GUARDIAN));
        assertEquals(Refusal.ALREADY_MEMBER, run.join(BORIS, MAGE));
        assertEquals(Refusal.NONE, run.join(CARL, GUARDIAN));
        assertEquals(Refusal.NONE, run.join(new UUID(0, 4), GUARDIAN));
        assertEquals(Refusal.FULL, run.join(new UUID(0, 5), GUARDIAN));
        assertEquals(4, run.playerCount());
        assertEquals(ANNA, run.players().getFirst().id());
        assertEquals(3, run.drainEvents().size());
    }

    @Test
    void onlyTheHostStartsWithEnoughPlayers() {
        Run run = lobby();
        run.join(BORIS, GUARDIAN);
        assertEquals(Refusal.NOT_HOST, run.start(BORIS));
        assertEquals(Refusal.NOT_MEMBER, run.start(CARL));
        assertEquals(Refusal.NONE, run.start(ANNA));
        assertEquals(Refusal.NOT_IN_LOBBY, run.start(ANNA));
        assertEquals(Refusal.NOT_IN_LOBBY, run.join(CARL, MAGE));
        assertEquals(Refusal.NOT_IN_LOBBY, run.selectClass(ANNA, GUARDIAN));

        DungeonDefinition duo = TestData.dungeon(TestData.edit(TestData.dungeonJson(),
                "\"min\": 1", "\"min\": 2"));
        Run alone = new Run(duo, 1, ANNA, MAGE);
        assertEquals(Refusal.NOT_ENOUGH_PLAYERS, alone.start(ANNA));
        assertEquals(RunPhase.LOBBY, alone.phase());
    }

    @Test
    void changesClassInTheLobby() {
        Run run = lobby();
        assertEquals(Refusal.NONE, run.selectClass(ANNA, GUARDIAN));
        assertEquals(Refusal.NOT_MEMBER, run.selectClass(BORIS, GUARDIAN));
        assertEquals(GUARDIAN, run.player(ANNA).orElseThrow().classId());
    }

    @Test
    void hostPassesToTheNextPlayer() {
        Run run = lobby();
        run.join(BORIS, GUARDIAN);
        run.drainEvents();
        run.leave(ANNA, LeaveReason.QUIT);
        assertEquals(BORIS, run.host());
        assertEquals(List.of(new RunEvent.PlayerLeft(ANNA, LeaveReason.QUIT), new RunEvent.HostChanged(BORIS)),
                run.drainEvents());
        assertFalse(run.isMember(ANNA));
        run.leave(ANNA, LeaveReason.QUIT);
        assertTrue(run.drainEvents().isEmpty());
    }

    @Test
    void aDepartureCancelsTheCountdown() {
        Run run = lobby();
        run.join(BORIS, GUARDIAN);
        run.start(ANNA);
        run.drainEvents();
        run.leave(BORIS, LeaveReason.DISCONNECT);
        assertEquals(RunPhase.LOBBY, run.phase());
        assertEquals(0, run.countdownTicks());
        assertEquals(List.of(new RunEvent.PlayerLeft(BORIS, LeaveReason.DISCONNECT),
                new RunEvent.CountdownCancelled()), run.drainEvents());
        ticks(run, 10);
        assertEquals(RunPhase.LOBBY, run.phase());
        run.start(ANNA);
        assertEquals(3, run.countdownTicks());
    }

    @Test
    void anEmptyRunIsAbandonedInEveryPhase() {
        for (int steps = 0; steps < 4; steps++) {
            Run run = lobby();
            if (steps >= 1) {
                run.start(ANNA);
            }
            if (steps >= 2) {
                ticks(run, 3);
            }
            if (steps >= 3) {
                run.buildSucceeded(List.of(1));
            }
            run.drainEvents();
            run.leave(ANNA, LeaveReason.DISCONNECT);
            assertEquals(RunPhase.ENDED, run.phase());
            RunResult result = ended(run.drainEvents());
            assertEquals(Outcome.ABANDON, result.outcome());
            assertEquals(EndReason.ABANDONED, result.reason());
            assertTrue(result.rewards().isEmpty());
        }
    }

    @Test
    void aLeaverGetsNoRewardAndTheRunGoesOn() {
        Run run = active();
        run.leave(BORIS, LeaveReason.QUIT);
        assertEquals(RunPhase.ACTIVE, run.phase());
        run.startBoss(ANNA);
        run.defeatBoss();
        assertEquals(List.of(ANNA), List.copyOf(run.result().orElseThrow().rewards().keySet()));
    }

    @Test
    void abortRewardsNothing() {
        Run run = active();
        run.enterRoom(ANNA, 1);
        run.clearRoom(1);
        run.drainEvents();
        run.abort();
        RunResult result = ended(run.drainEvents());
        assertEquals(Outcome.ABANDON, result.outcome());
        assertEquals(2, result.rewards().size());
        assertEquals(0, result.rewards().get(ANNA).xp());
        assertTrue(result.rewards().get(ANNA).items().isEmpty());
        run.abort();
        assertTrue(run.drainEvents().isEmpty());
    }

    @Test
    void aFailedBuildEndsTheRun() {
        Run run = lobby();
        run.buildFailed();
        assertEquals(RunPhase.LOBBY, run.phase());
        run.start(ANNA);
        ticks(run, 3);
        run.drainEvents();
        run.buildFailed();
        RunResult result = ended(run.drainEvents());
        assertEquals(EndReason.BUILD_FAILED, result.reason());
        assertEquals(Outcome.ABANDON, result.outcome());
        run.buildSucceeded(List.of(1));
        assertEquals(RunPhase.ENDED, run.phase());
    }

    @Test
    void aDeathCostsALifeThenThePlayerComesBack() {
        Run run = active();
        run.playerDied(BORIS);
        assertEquals(2, run.livesLeft());
        assertEquals(List.of(new RunEvent.PlayerDowned(BORIS, 2)), run.drainEvents());
        RunPlayer boris = run.player(BORIS).orElseThrow();
        assertTrue(boris.downed());
        assertEquals(100, boris.respawnTicks());
        ticks(run, 99);
        assertTrue(run.drainEvents().isEmpty());
        run.tick();
        assertEquals(List.of(new RunEvent.PlayerRespawned(BORIS)), run.drainEvents());
        assertFalse(run.player(BORIS).orElseThrow().downed());
        assertEquals(0, run.player(BORIS).orElseThrow().respawnTicks());
    }

    @Test
    void aDownedPlayerCannotDieAgainNorAct() {
        Run run = active();
        run.playerDied(BORIS);
        run.drainEvents();
        run.playerDied(BORIS);
        run.enterRoom(BORIS, 1);
        run.startBoss(BORIS);
        assertEquals(2, run.livesLeft());
        assertTrue(run.drainEvents().isEmpty());
    }

    @Test
    void theLastLifeLostIsADefeat() {
        Run run = active();
        run.enterRoom(ANNA, 1);
        run.clearRoom(1);
        run.enterRoom(ANNA, 2);
        run.clearRoom(2);
        run.playerDied(ANNA);
        run.playerDied(BORIS);
        ticks(run, 100);
        run.drainEvents();
        run.playerDied(ANNA);
        List<RunEvent> events = run.drainEvents();
        assertEquals(new RunEvent.PlayerDowned(ANNA, 0), events.getFirst());
        RunResult result = ended(events);
        assertEquals(Outcome.DEFEAT, result.outcome());
        assertEquals(EndReason.NO_LIVES, result.reason());
        // La moitié de l'expérience des deux salles, sans objets.
        assertEquals(15, result.rewards().get(ANNA).xp());
        assertEquals(15, result.rewards().get(BORIS).xp());
        assertTrue(result.rewards().get(ANNA).items().isEmpty());
        assertEquals(0, run.livesLeft());
    }

    @Test
    void theTimeLimitIsADefeat() {
        Run run = active();
        ticks(run, DUNGEON.maxDurationTicks() - 1);
        assertEquals(RunPhase.ACTIVE, run.phase());
        assertEquals(1, run.remainingTicks());
        run.tick();
        RunResult result = ended(run.drainEvents());
        assertEquals(Outcome.DEFEAT, result.outcome());
        assertEquals(EndReason.TIME_UP, result.reason());
        assertEquals(DUNGEON.maxDurationTicks(), result.durationTicks());
        assertEquals(0, run.remainingTicks());
        ticks(run, 5);
        assertEquals(DUNGEON.maxDurationTicks(), run.elapsedTicks());
    }

    @Test
    void roomsAreDiscoveredOnceThenCleared() {
        Run run = active();
        run.clearRoom(1);
        run.enterRoom(CARL, 1);
        run.enterRoom(ANNA, 99);
        assertTrue(run.drainEvents().isEmpty());
        run.enterRoom(ANNA, 1);
        run.enterRoom(BORIS, 1);
        assertTrue(run.isRoomDiscovered(1));
        assertFalse(run.isRoomCleared(1));
        run.clearRoom(1);
        run.clearRoom(1);
        assertTrue(run.isRoomCleared(1));
        assertEquals(1, run.roomsCleared());
        assertEquals(3, run.roomsTotal());
        assertEquals(List.of(new RunEvent.RoomDiscovered(1), new RunEvent.RoomCleared(1)), run.drainEvents());
    }

    @Test
    void theBossStartsOnceAndMustStartBeforeDying() {
        Run run = active();
        run.defeatBoss();
        run.startBossPhaseTwo();
        run.startBoss(CARL);
        assertTrue(run.drainEvents().isEmpty());
        run.startBoss(ANNA);
        run.startBoss(BORIS);
        run.startBossPhaseTwo();
        run.startBossPhaseTwo();
        assertTrue(run.bossStarted());
        assertTrue(run.bossInPhaseTwo());
        assertEquals(List.of(new RunEvent.BossStarted(), new RunEvent.BossPhaseTwo()), run.drainEvents());
    }

    @Test
    void nothingHappensAfterTheEnd() {
        Run run = active();
        run.startBoss(ANNA);
        run.defeatBoss();
        RunResult result = run.result().orElseThrow();
        run.drainEvents();
        run.playerDied(ANNA);
        run.enterRoom(ANNA, 1);
        run.leave(ANNA, LeaveReason.DISCONNECT);
        run.abort();
        run.tick();
        run.defeatBoss();
        assertEquals(Refusal.NOT_IN_LOBBY, run.join(CARL, MAGE));
        assertTrue(run.drainEvents().isEmpty());
        assertEquals(result, run.result().orElseThrow());
        assertThrows(UnsupportedOperationException.class, () -> result.rewards().clear());
    }

    @Test
    void gameActionsAreIgnoredBeforeTheStart() {
        Run run = lobby();
        run.playerDied(ANNA);
        run.enterRoom(ANNA, 1);
        run.startBoss(ANNA);
        run.defeatBoss();
        run.tick();
        assertEquals(3, run.livesLeft());
        assertEquals(RunPhase.LOBBY, run.phase());
        assertTrue(run.drainEvents().isEmpty());
        assertTrue(run.result().isEmpty());
    }

    @Test
    void theSameCallsGiveTheSameEvents() {
        assertEquals(replay(), replay());
    }

    private static List<RunEvent> replay() {
        Run run = lobby();
        List<RunEvent> events = new ArrayList<>();
        run.join(BORIS, GUARDIAN);
        run.join(CARL, GUARDIAN);
        run.start(ANNA);
        ticks(run, 3);
        run.buildSucceeded(List.of(1, 2));
        run.playerDied(CARL);
        run.playerDied(BORIS);
        ticks(run, 100);
        events.addAll(run.drainEvents());
        run.abort();
        events.addAll(run.drainEvents());
        return events;
    }
}
