package com.arcadia.dungeon.run;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.GenerationException;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.core.run.PlayerReward;
import com.arcadia.dungeon.core.run.Run;
import com.arcadia.dungeon.core.run.RunEvent;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.core.run.RunPlayer;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.core.run.RunRooms;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.inventory.InventoryIsolation;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.world.DungeonBuilder;
import com.arcadia.dungeon.world.InstanceChunks;
import com.arcadia.dungeon.world.InstanceCleaner;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lobbies et cycle de vie des parties, sur le thread serveur. Les règles sont dans {@link Run} ;
 * ce service applique ses événements au monde.
 */
public final class RunManager {

    final DataRegistry<ClassDefinition> classes;
    private final DataRegistry<DungeonDefinition> dungeons;
    final KitRegistry kits;
    final DungeonBuilder builder;
    final InstanceCleaner cleaner;
    private final List<RunListener> listeners = new CopyOnWriteArrayList<>();
    /** Site de mesure de chaque écouteur (banc de charge), dans le même ordre. */
    private final List<com.arcadia.dungeon.perf.Probe.Site> listenerSites = new CopyOnWriteArrayList<>();
    private final RunApplier applier = new RunApplier(this);
    final List<RunInstance> runs = new ArrayList<>();
    /** Copie de travail de {@link #runs} pour le tick (réutilisée : aucune allocation par tick). */
    private final List<RunInstance> ticking = new ArrayList<>();
    final Map<UUID, RunInstance> byPlayer = new HashMap<>();
    /** Joueurs hors de la liste du serveur (FakePlayer des tests). */
    private final Map<UUID, ServerPlayer> extraPlayers = new ConcurrentHashMap<>();
    RunSite site = RunSite.DUNGEON_DIMENSION;
    private int countdownTicks = Run.DEFAULT_COUNTDOWN_TICKS;
    MinecraftServer server;
    private RunInstance flushing;
    /** Vrai pendant un déplacement voulu par le mod : la protection le laisse passer. */
    private boolean travelling;
    /** Plafond des parties simultanées et file d'attente des lobbies. */
    private final RunQueue queue = new RunQueue();

    public RunManager(DataRegistry<ClassDefinition> classes, DataRegistry<DungeonDefinition> dungeons,
                      KitRegistry kits, DungeonBuilder builder, InstanceCleaner cleaner) {
        this.classes = classes;
        this.dungeons = dungeons;
        this.kits = kits;
        this.builder = builder;
        this.cleaner = cleaner;
    }

    // ---------------------------------------------------------------- réglages

    public void addListener(RunListener listener) {
        listenerSites.add(com.arcadia.dungeon.perf.Probe.listenerSite(listener));
        listeners.add(listener);
    }

    /** Le niveau où construire ; les GameTests passent le leur. */
    public void useSite(RunSite site) {
        this.site = site;
    }

    public void setCountdownTicks(int ticks) {
        this.countdownTicks = ticks;
    }

    /** Rend un joueur absent de la liste du serveur (FakePlayer) joignable par la partie. */
    public void trackPlayer(ServerPlayer player) {
        extraPlayers.put(player.getUUID(), player);
    }

    public DataRegistry<ClassDefinition> classes() {
        return classes;
    }

    public DataRegistry<DungeonDefinition> dungeons() {
        return dungeons;
    }

    // ---------------------------------------------------------------- lecture

    public Optional<RunInstance> runOf(UUID player) {
        return Optional.ofNullable(byPlayer.get(player));
    }

    public List<RunInstance> runs() {
        return List.copyOf(runs);
    }

    /** Le joueur est dans le donjon d'une partie en cours : la protection s'applique. */
    public boolean isInside(ServerPlayer player) {
        RunInstance run = byPlayer.get(player.getUUID());
        return run != null && run.hasEntered(player.getUUID()) && run.phase() != RunPhase.ENDED;
    }

    public boolean isTravelling() {
        return travelling;
    }

    // ---------------------------------------------------------------- demandes des joueurs

    public RunAnswer selectClass(ServerPlayer player, String classId) {
        if (classes.get(classId).isEmpty()) {
            return RunAnswer.UNKNOWN_CLASS;
        }
        RunInstance run = byPlayer.get(player.getUUID());
        if (run != null) {
            RunAnswer answer = RunAnswer.of(run.run().selectClass(player.getUUID(), classId));
            if (!answer.ok()) {
                return answer;
            }
            each(listener -> listener.lobbyChanged(run));
        }
        ProfileStore.get(player.server).update(player.getUUID(), progress -> progress.select(classId));
        return RunAnswer.OK;
    }

    public RunAnswer create(ServerPlayer host, String dungeonId, long seed) {
        server = host.server;
        Optional<DungeonDefinition> dungeon = dungeons.get(dungeonId).filter(DungeonDefinition::enabled);
        return dungeon.isEmpty() ? RunAnswer.UNKNOWN_DUNGEON : create(host, dungeon.get(), seed);
    }

    /** Partie sur une définition hors du registre (partie test du Créateur). */
    public RunAnswer create(ServerPlayer host, DungeonDefinition definition, long seed) {
        server = host.server;
        String dungeonId = definition.id();
        Optional<DungeonDefinition> dungeon = Optional.of(definition);
        RunAnswer ready = readyToJoin(host);
        if (!ready.ok()) {
            return ready;
        }
        String classId = selectedClass(host).orElseThrow();
        RunInstance run = new RunInstance(this, new Run(dungeon.get(), seed, host.getUUID(), classId, countdownTicks));
        runs.add(run);
        byPlayer.put(host.getUUID(), run);
        ArcadiaDungeon.LOGGER.info("Partie créée : donjon={} seed={} hôte={}", dungeonId, seed,
                host.getGameProfile().getName());
        flush(run);
        each(listener -> listener.lobbyChanged(run));
        return RunAnswer.OK;
    }

    public RunAnswer join(ServerPlayer player, UUID memberOfLobby) {
        RunInstance run = byPlayer.get(memberOfLobby);
        if (run == null) {
            return RunAnswer.NO_LOBBY;
        }
        RunAnswer ready = readyToJoin(player);
        if (!ready.ok()) {
            return ready;
        }
        RunAnswer answer = RunAnswer.of(run.run().join(player.getUUID(), selectedClass(player).orElseThrow()));
        if (answer.ok()) {
            run.unready(player.getUUID());
            byPlayer.put(player.getUUID(), run);
            flush(run);
        }
        return answer;
    }

    public RunAnswer start(ServerPlayer player) {
        RunInstance run = byPlayer.get(player.getUUID());
        if (run == null) {
            return RunAnswer.NOT_IN_RUN;
        }
        if (RunApplier.unableToEnter(player)) {
            return RunAnswer.DEAD;
        }
        if (player.level().getDifficulty() == Difficulty.PEACEFUL) {
            return RunAnswer.PEACEFUL;
        }
        // Toutes les parties sont prises : le lobby prêt à partir attend son tour (RunQueue).
        if (run.phase() == RunPhase.LOBBY && player.getUUID().equals(run.run().host())
                && run.run().playerCount() >= run.definition().players().min() && queue.full(runs, player.server)) {
            RunAnswer queued = queue.enqueue(run);
            if (queued == RunAnswer.QUEUED) {
                broadcast(run, message("queued", queue.position(run)));
            }
            return queued;
        }
        queue.remove(run);
        RunAnswer answer = RunAnswer.of(run.run().start(player.getUUID()));
        flush(run);
        return answer;
    }

    /** Un membre du lobby (hors hôte, toujours prêt) se dit prêt ou ne l'est plus. */
    public RunAnswer toggleReady(ServerPlayer player) {
        RunInstance run = byPlayer.get(player.getUUID());
        if (run == null) {
            return RunAnswer.NOT_IN_RUN;
        }
        if (run.phase() != RunPhase.LOBBY) {
            return RunAnswer.NOT_IN_LOBBY;
        }
        if (player.getUUID().equals(run.run().host())) {
            return RunAnswer.OK;
        }
        run.toggleReady(player.getUUID());
        each(listener -> listener.lobbyChanged(run));
        return RunAnswer.OK;
    }

    /** Vrai hors partie (le lancement donnera alors son propre refus) ou si tous les membres sont prêts. */
    public boolean everyoneReady(ServerPlayer player) {
        RunInstance run = byPlayer.get(player.getUUID());
        return run == null || run.everyoneReady();
    }

    /** Quitter, abandonner ou se déconnecter : aucune récompense. */
    public RunAnswer leave(ServerPlayer player, LeaveReason reason) {
        RunInstance run = byPlayer.get(player.getUUID());
        if (run == null) {
            return RunAnswer.NOT_IN_RUN;
        }
        run.run().leave(player.getUUID(), reason);
        flush(run);
        return RunAnswer.OK;
    }

    /** Arrêt par un opérateur : la partie du joueur finit en abandon pour tous. */
    public boolean stop(UUID player) {
        RunInstance run = byPlayer.get(player);
        if (run == null) {
            return false;
        }
        ArcadiaDungeon.LOGGER.info("Partie arrêtée par un opérateur : donjon={} seed={}",
                run.definition().id(), run.run().seed());
        run.run().abort();
        flush(run);
        return true;
    }

    /** Moyen de test : la partie active est gagnée comme si le boss était tombé. */
    public boolean forceVictory(UUID player) {
        RunInstance run = byPlayer.get(player);
        if (run == null || run.phase() != RunPhase.ACTIVE) {
            return false;
        }
        run.run().players().stream().filter(member -> !member.downed()).findFirst()
                .ifPresent(member -> run.run().startBoss(member.id()));
        run.run().defeatBoss();
        flush(run);
        return true;
    }

    private RunAnswer readyToJoin(ServerPlayer player) {
        if (byPlayer.containsKey(player.getUUID())) {
            return RunAnswer.ALREADY_IN_RUN;
        }
        if (InventoryIsolation.hasPending(player) && !InventoryIsolation.restore(player, this::teleport)) {
            return RunAnswer.PENDING_RESTORE;
        }
        return selectedClass(player).isPresent() ? RunAnswer.OK : RunAnswer.NO_CLASS;
    }

    private Optional<String> selectedClass(ServerPlayer player) {
        return ProfileStore.get(player.server).get(player.getUUID()).selected()
                .filter(id -> classes.get(id).isPresent());
    }

    // ---------------------------------------------------------------- événements du jeu

    /**
     * Mort d'un joueur.
     *
     * @return vrai si la mort doit être annulée : le joueur est dans un donjon actif
     */
    public boolean onDeath(ServerPlayer player) {
        RunInstance run = byPlayer.get(player.getUUID());
        if (run == null || !run.hasEntered(player.getUUID()) || run.phase() != RunPhase.ACTIVE) {
            return false;
        }
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        player.removeAllEffects();
        run.run().playerDied(player.getUUID());
        flush(run);
        return true;
    }

    public void onLogout(ServerPlayer player) {
        leave(player, LeaveReason.DISCONNECT);
        extraPlayers.remove(player.getUUID());
    }

    /** Rend l'état mis de côté : départ par déconnexion, arrêt ou crash du serveur. */
    public void onLogin(ServerPlayer player) {
        if (!byPlayer.containsKey(player.getUUID()) && InventoryIsolation.hasPending(player)) {
            if (InventoryIsolation.restore(player, this::teleport)) {
                player.sendSystemMessage(message("restored"));
            } else {
                player.sendSystemMessage(message("restore_failed"));
            }
        }
    }

    public void tick(MinecraftServer server) {
        int probe = com.arcadia.dungeon.perf.Probe.enter(com.arcadia.dungeon.perf.Probe.Site.RUNS_TICK);
        try {
            tickRuns(server);
        } finally {
            com.arcadia.dungeon.perf.Probe.exit(probe);
        }
    }

    private void tickRuns(MinecraftServer server) {
        this.server = server;
        queue.tick(this, runs, server);
        ticking.clear();
        ticking.addAll(runs);
        for (int r = 0; r < ticking.size(); r++) {
            RunInstance run = ticking.get(r);
            if (run.phase() == RunPhase.ACTIVE) {
                for (int i = 0; i < listeners.size(); i++) {
                    RunListener listener = listeners.get(i);
                    int probe = com.arcadia.dungeon.perf.Probe.enter(listenerSites.get(i));
                    try {
                        listener.tick(run);
                    } catch (RuntimeException e) {
                        failed(listener, e);
                    } finally {
                        com.arcadia.dungeon.perf.Probe.exit(probe);
                    }
                }
            }
            if (run.phase() == RunPhase.ACTIVE && run.run().elapsedTicks() % 20 == 0) {
                applier.keepSpectatorsHome(run);
            }
            int before = run.run().countdownTicks();
            run.run().tick();
            int after = run.run().countdownTicks();
            if (after > 0 && after % 20 == 0 && after != before) {
                broadcast(run, message("countdown", after / 20));
            }
            flush(run);
        }
        ticking.clear();
    }

    /** Démarrage : les instances restées occupées sont des parties perdues. */
    public void onServerStarted(MinecraftServer server) {
        this.server = server;
        ServerLevel level = site.level(server);
        if (level != null) {
            cleaner.submitLeftovers(level);
        }
    }

    /** Arrêt : les parties sont perdues ; les états restent enregistrés jusqu'à la reconnexion. */
    public void onServerStopped() {
        for (RunInstance run : runs) {
            ArcadiaDungeon.LOGGER.info("Partie perdue à l'arrêt : donjon={} seed={} joueurs={}",
                    run.definition().id(), run.run().seed(), run.run().playerCount());
        }
        runs.clear();
        queue.clear();
        byPlayer.clear();
        extraPlayers.clear();
        flushing = null;
        travelling = false;
        server = null;
    }

    // ---------------------------------------------------------------- application des événements

    /** Applique tous les événements en attente ; sûr si un écouteur rappelle la partie. */
    void flush(RunInstance run) {
        if (flushing == run) {
            return;
        }
        RunInstance outer = flushing;
        flushing = run;
        try {
            List<RunEvent> events;
            while (!(events = run.run().drainEvents()).isEmpty()) {
                for (int i = 0; i < events.size(); i++) {
                    applier.apply(run, events.get(i));
                }
            }
        } finally {
            flushing = outer;
        }
    }

    // ---------------------------------------------------------------- joueurs

    boolean restoreNow(ServerPlayer player) {
        if (InventoryIsolation.restore(player, this::teleport)) {
            return true;
        }
        player.sendSystemMessage(message("restore_failed"));
        return false;
    }

    void toSpawn(RunInstance run, ServerPlayer player) {
        BlockPos spawn = run.playerSpawn();
        teleport(player, run.level().orElseThrow(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
    }

    /** Déplacement voulu par le mod, laissé passer par la protection. */
    public void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        boolean wasTravelling = travelling;
        travelling = true;
        try {
            boolean sameLevel = player.level() == level;
            player.teleportTo(level, x, y, z, yaw, pitch);
            if (sameLevel && player.isFakePlayer()) {
                // Un FakePlayer ignore le paquet de téléportation.
                player.absMoveTo(x, y, z, yaw, pitch);
            }
            player.fallDistance = 0;
        } finally {
            travelling = wasTravelling;
        }
    }

    /** Joueur connecté (ou suivi par les tests), {@code null} sinon. */
    public ServerPlayer player(UUID id) {
        ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(id);
        return player != null ? player : extraPlayers.get(id);
    }

    Component name(UUID id) {
        ServerPlayer player = player(id);
        return player == null ? Component.literal(id.toString().substring(0, 8)) : player.getDisplayName();
    }

    void broadcast(RunInstance run, Component text) {
        for (RunPlayer member : run.run().players()) {
            ServerPlayer player = player(member.id());
            if (player != null) {
                player.sendSystemMessage(text);
            }
        }
    }

    /**
     * Prévient chaque écouteur ; une exception d'un écouteur est journalisée et n'empêche ni les suivants ni le
     * tick du serveur (sinon une erreur d'un service ferait tomber toutes les parties).
     */
    void each(java.util.function.Consumer<RunListener> call) {
        for (int i = 0; i < listeners.size(); i++) {
            RunListener listener = listeners.get(i);
            int probe = com.arcadia.dungeon.perf.Probe.enter(listenerSites.get(i));
            try {
                call.accept(listener);
            } catch (RuntimeException e) {
                failed(listener, e);
            } finally {
                com.arcadia.dungeon.perf.Probe.exit(probe);
            }
        }
    }

    private static void failed(RunListener listener, RuntimeException e) {
        ArcadiaDungeon.LOGGER.error("Écouteur de partie en échec : {}", listener.getClass().getName(), e);
    }

    static Component message(String key, Object... arguments) {
        return Component.translatable(ArcadiaDungeon.MOD_ID + ".run." + key, arguments);
    }
}
