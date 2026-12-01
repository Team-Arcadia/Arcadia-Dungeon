package com.arcadia.dungeon.core.run;

import com.arcadia.dungeon.core.dungeon.DungeonDefinition;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Machine d'état d'une partie : {@code LOBBY → COUNTDOWN → BUILDING → ACTIVE → ENDED}.
 *
 * <p>Elle ne lit aucune horloge : le temps avance d'un tick à chaque {@link #tick()}. Elle ne touche
 * à rien : ce que le serveur doit faire est décrit par des {@link RunEvent}, à retirer avec
 * {@link #drainEvents()} après chaque appel. Un appel qui ne convient pas à la phase courante est
 * sans effet. Pas utilisable depuis plusieurs threads.
 */
public final class Run {

    /** Décompte par défaut : 5 secondes. */
    public static final int DEFAULT_COUNTDOWN_TICKS = 100;

    private final DungeonDefinition dungeon;
    private final long seed;
    private final int countdownDuration;
    /** Dans l'ordre d'arrivée. */
    private final Map<UUID, Member> members = new LinkedHashMap<>();
    private final Set<Integer> rooms = new HashSet<>();
    private final Set<Integer> discovered = new HashSet<>();
    private final Set<Integer> cleared = new HashSet<>();
    private final List<RunEvent> events = new ArrayList<>();

    private RunPhase phase = RunPhase.LOBBY;
    private UUID host;
    private int countdownLeft;
    private int elapsed;
    private int lives;
    private boolean bossStarted;
    private boolean bossPhaseTwo;
    private RunResult result;

    private static final class Member {
        private String classId;
        private boolean downed;
        private int respawnLeft;

        private Member(String classId) {
            this.classId = classId;
        }
    }

    public Run(DungeonDefinition dungeon, long seed, UUID host, String hostClass) {
        this(dungeon, seed, host, hostClass, DEFAULT_COUNTDOWN_TICKS);
    }

    /** @param countdownTicks durée du décompte ; 0 demande la construction dès le lancement */
    public Run(DungeonDefinition dungeon, long seed, UUID host, String hostClass, int countdownTicks) {
        if (countdownTicks < 0) {
            throw new IllegalArgumentException("Décompte négatif");
        }
        this.dungeon = Objects.requireNonNull(dungeon);
        this.seed = seed;
        this.countdownDuration = countdownTicks;
        this.lives = dungeon.lives();
        this.host = Objects.requireNonNull(host);
        members.put(host, new Member(Objects.requireNonNull(hostClass)));
    }

    // ---------------------------------------------------------------- lobby

    public Refusal join(UUID player, String classId) {
        Objects.requireNonNull(classId);
        if (phase != RunPhase.LOBBY) {
            return Refusal.NOT_IN_LOBBY;
        }
        if (members.containsKey(player)) {
            return Refusal.ALREADY_MEMBER;
        }
        if (members.size() >= dungeon.players().max()) {
            return Refusal.FULL;
        }
        members.put(player, new Member(classId));
        events.add(new RunEvent.PlayerJoined(player));
        return Refusal.NONE;
    }

    public Refusal selectClass(UUID player, String classId) {
        Objects.requireNonNull(classId);
        if (phase != RunPhase.LOBBY) {
            return Refusal.NOT_IN_LOBBY;
        }
        Member member = members.get(player);
        if (member == null) {
            return Refusal.NOT_MEMBER;
        }
        member.classId = classId;
        return Refusal.NONE;
    }

    /** Lance le décompte ; réservé à l'hôte. */
    public Refusal start(UUID requester) {
        if (phase != RunPhase.LOBBY) {
            return Refusal.NOT_IN_LOBBY;
        }
        if (!members.containsKey(requester)) {
            return Refusal.NOT_MEMBER;
        }
        if (!requester.equals(host)) {
            return Refusal.NOT_HOST;
        }
        if (members.size() < dungeon.players().min()) {
            return Refusal.NOT_ENOUGH_PLAYERS;
        }
        phase = RunPhase.COUNTDOWN;
        countdownLeft = countdownDuration;
        events.add(new RunEvent.CountdownStarted(countdownLeft));
        if (countdownLeft == 0) {
            requestBuild();
        }
        return Refusal.NONE;
    }

    // ---------------------------------------------------------------- départs et fin

    /**
     * Retire un joueur, qui ne touchera aucune récompense. Une partie vide finit en abandon ; un
     * départ pendant le décompte ramène au lobby.
     */
    public void leave(UUID player, LeaveReason reason) {
        if (phase == RunPhase.ENDED || members.remove(player) == null) {
            return;
        }
        events.add(new RunEvent.PlayerLeft(player, reason));
        if (members.isEmpty()) {
            end(Outcome.ABANDON, EndReason.ABANDONED);
            return;
        }
        if (player.equals(host)) {
            host = members.keySet().iterator().next();
            events.add(new RunEvent.HostChanged(host));
        }
        if (phase == RunPhase.COUNTDOWN) {
            phase = RunPhase.LOBBY;
            countdownLeft = 0;
            events.add(new RunEvent.CountdownCancelled());
        }
    }

    /** Arrête la partie pour tout le monde : arrêt par un opérateur ou par le serveur. */
    public void abort() {
        end(Outcome.ABANDON, EndReason.ABANDONED);
    }

    // ---------------------------------------------------------------- construction

    /**
     * Le donjon est posé : la partie commence.
     *
     * @param combatRooms identifiants des salles à vider, boss non compris (voir {@link RunRooms})
     */
    public void buildSucceeded(Collection<Integer> combatRooms) {
        if (phase != RunPhase.BUILDING) {
            return;
        }
        rooms.addAll(combatRooms);
        phase = RunPhase.ACTIVE;
        events.add(new RunEvent.Started());
    }

    public void buildFailed() {
        if (phase == RunPhase.BUILDING) {
            end(Outcome.ABANDON, EndReason.BUILD_FAILED);
        }
    }

    // ---------------------------------------------------------------- temps

    /** Avance d'un tick. Le chrono ne court que pendant la phase active. */
    public void tick() {
        if (phase == RunPhase.COUNTDOWN) {
            if (--countdownLeft <= 0) {
                requestBuild();
            }
        } else if (phase == RunPhase.ACTIVE) {
            elapsed++;
            if (elapsed >= dungeon.maxDurationTicks()) {
                end(Outcome.DEFEAT, EndReason.TIME_UP);
                return;
            }
            members.forEach((player, member) -> {
                if (member.downed && --member.respawnLeft <= 0) {
                    member.downed = false;
                    member.respawnLeft = 0;
                    events.add(new RunEvent.PlayerRespawned(player));
                }
            });
        }
    }

    // ---------------------------------------------------------------- jeu

    /**
     * Un joueur est mort : le groupe perd une vie. S'il n'en reste aucune, c'est la défaite ; sinon
     * le joueur réapparaît après le délai du donjon. Sans effet sur un joueur déjà à terre.
     */
    public void playerDied(UUID player) {
        Member member = alive(player);
        if (member == null) {
            return;
        }
        lives--;
        member.downed = true;
        member.respawnLeft = dungeon.respawnDelayTicks();
        events.add(new RunEvent.PlayerDowned(player, lives));
        if (lives <= 0) {
            end(Outcome.DEFEAT, EndReason.NO_LIVES);
        }
    }

    /** Un joueur est dans une salle. La première entrée la découvre. */
    public void enterRoom(UUID player, int room) {
        if (alive(player) != null && rooms.contains(room) && discovered.add(room)) {
            events.add(new RunEvent.RoomDiscovered(room));
        }
    }

    /** Il ne reste plus aucun mob dans une salle découverte. */
    public void clearRoom(int room) {
        if (phase == RunPhase.ACTIVE && discovered.contains(room) && cleared.add(room)) {
            events.add(new RunEvent.RoomCleared(room));
        }
    }

    /** Un joueur est entré dans la salle du boss. */
    public void startBoss(UUID player) {
        if (alive(player) != null && !bossStarted) {
            bossStarted = true;
            events.add(new RunEvent.BossStarted());
        }
    }

    /** Le boss a franchi son seuil de seconde phase. */
    public void startBossPhaseTwo() {
        if (phase == RunPhase.ACTIVE && bossStarted && !bossPhaseTwo) {
            bossPhaseTwo = true;
            events.add(new RunEvent.BossPhaseTwo());
        }
    }

    /** Le boss est mort : victoire. */
    public void defeatBoss() {
        if (phase == RunPhase.ACTIVE && bossStarted) {
            end(Outcome.VICTORY, EndReason.BOSS_KILLED);
        }
    }

    // ---------------------------------------------------------------- lecture

    /** Rend les événements en attente, dans l'ordre, et les oublie. */
    public List<RunEvent> drainEvents() {
        if (events.isEmpty()) {
            // Cas de chaque tick : liste vide partagée, aucune allocation.
            return List.of();
        }
        List<RunEvent> drained = List.copyOf(events);
        events.clear();
        return drained;
    }

    public DungeonDefinition dungeon() {
        return dungeon;
    }

    public long seed() {
        return seed;
    }

    public RunPhase phase() {
        return phase;
    }

    public UUID host() {
        return host;
    }

    public boolean isMember(UUID player) {
        return members.containsKey(player);
    }

    public int playerCount() {
        return members.size();
    }

    /** Joueurs présents, dans l'ordre d'arrivée. */
    public List<RunPlayer> players() {
        List<RunPlayer> players = new ArrayList<>(members.size());
        members.forEach((id, member) -> players.add(snapshot(id, member)));
        return List.copyOf(players);
    }

    public Optional<RunPlayer> player(UUID id) {
        return Optional.ofNullable(members.get(id)).map(member -> snapshot(id, member));
    }

    public int livesLeft() {
        return lives;
    }

    /** Ticks restants avant la construction, 0 hors du décompte. */
    public int countdownTicks() {
        return phase == RunPhase.COUNTDOWN ? countdownLeft : 0;
    }

    /** Durée de la phase active, en ticks. */
    public int elapsedTicks() {
        return elapsed;
    }

    public int remainingTicks() {
        return Math.max(0, dungeon.maxDurationTicks() - elapsed);
    }

    public int roomsTotal() {
        return rooms.size();
    }

    public int roomsCleared() {
        return cleared.size();
    }

    public boolean isRoomDiscovered(int room) {
        return discovered.contains(room);
    }

    public boolean isRoomCleared(int room) {
        return cleared.contains(room);
    }

    public boolean bossStarted() {
        return bossStarted;
    }

    public boolean bossInPhaseTwo() {
        return bossPhaseTwo;
    }

    /** Présent une fois la partie finie. */
    public Optional<RunResult> result() {
        return Optional.ofNullable(result);
    }

    // ---------------------------------------------------------------- interne

    private Member alive(UUID player) {
        if (phase != RunPhase.ACTIVE) {
            return null;
        }
        Member member = members.get(player);
        return member == null || member.downed ? null : member;
    }

    private static RunPlayer snapshot(UUID id, Member member) {
        return new RunPlayer(id, member.classId, member.downed, member.respawnLeft);
    }

    private void requestBuild() {
        phase = RunPhase.BUILDING;
        countdownLeft = 0;
        events.add(new RunEvent.BuildRequested(seed));
    }

    private void end(Outcome outcome, EndReason reason) {
        if (phase == RunPhase.ENDED) {
            return;
        }
        phase = RunPhase.ENDED;
        countdownLeft = 0;
        Map<UUID, PlayerReward> rewards = new LinkedHashMap<>();
        members.forEach((id, member) -> rewards.put(id, Rewards.compute(
                dungeon.scaledRewards(), member.classId, outcome, cleared.size(),
                outcome == Outcome.VICTORY)));
        result = new RunResult(dungeon.id(), seed, outcome, reason, elapsed, cleared.size(), rooms.size(), rewards);
        events.add(new RunEvent.Ended(result));
    }
}
