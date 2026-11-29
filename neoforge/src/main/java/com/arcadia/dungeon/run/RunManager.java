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

    private final DataRegistry<ClassDefinition> classes;
    private final DataRegistry<DungeonDefinition> dungeons;
    private final KitRegistry kits;
    private final DungeonBuilder builder;
    private final InstanceCleaner cleaner;
    private final List<RunListener> listeners = new CopyOnWriteArrayList<>();
    private final List<RunInstance> runs = new ArrayList<>();
    private final Map<UUID, RunInstance> byPlayer = new HashMap<>();
    /** Joueurs hors de la liste du serveur (FakePlayer des tests). */
    private final Map<UUID, ServerPlayer> extraPlayers = new ConcurrentHashMap<>();
    private RunSite site = RunSite.DUNGEON_DIMENSION;
    private int countdownTicks = Run.DEFAULT_COUNTDOWN_TICKS;
    private MinecraftServer server;
    private RunInstance flushing;
    /** Vrai pendant un déplacement voulu par le mod : la protection le laisse passer. */
    private boolean travelling;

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
            listeners.forEach(listener -> listener.lobbyChanged(run));
        }
        ProfileStore.get(player.server).update(player.getUUID(), progress -> progress.select(classId));
        return RunAnswer.OK;
    }

    public RunAnswer create(ServerPlayer host, String dungeonId, long seed) {
        server = host.server;
        Optional<DungeonDefinition> dungeon = dungeons.get(dungeonId);
        if (dungeon.isEmpty()) {
            return RunAnswer.UNKNOWN_DUNGEON;
        }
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
        listeners.forEach(listener -> listener.lobbyChanged(run));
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
        if (unableToEnter(player)) {
            return RunAnswer.DEAD;
        }
        if (player.level().getDifficulty() == Difficulty.PEACEFUL) {
            return RunAnswer.PEACEFUL;
        }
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
        listeners.forEach(listener -> listener.lobbyChanged(run));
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
        this.server = server;
        for (RunInstance run : List.copyOf(runs)) {
            if (run.phase() == RunPhase.ACTIVE) {
                listeners.forEach(listener -> listener.tick(run));
            }
            int before = run.run().countdownTicks();
            run.run().tick();
            int after = run.run().countdownTicks();
            if (after > 0 && after % 20 == 0 && after != before) {
                broadcast(run, message("countdown", after / 20));
            }
            flush(run);
        }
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
                for (RunEvent event : events) {
                    apply(run, event);
                }
            }
        } finally {
            flushing = outer;
        }
    }

    private void apply(RunInstance run, RunEvent event) {
        switch (event) {
            case RunEvent.PlayerJoined joined -> {
                broadcast(run, message("joined", name(joined.player())));
                listeners.forEach(listener -> listener.lobbyChanged(run));
            }
            case RunEvent.PlayerLeft left -> playerLeft(run, left);
            case RunEvent.HostChanged changed -> {
                broadcast(run, message("host", name(changed.host())));
                listeners.forEach(listener -> listener.lobbyChanged(run));
            }
            case RunEvent.CountdownStarted started -> {
                broadcast(run, message("countdown", Math.max(1, started.ticks() / 20)));
                listeners.forEach(listener -> listener.lobbyChanged(run));
            }
            case RunEvent.CountdownCancelled cancelled -> {
                broadcast(run, message("countdown_cancelled"));
                listeners.forEach(listener -> listener.lobbyChanged(run));
            }
            case RunEvent.BuildRequested requested -> build(run);
            case RunEvent.Started started -> enterAll(run);
            case RunEvent.PlayerDowned downed -> {
                ServerPlayer player = player(downed.player());
                if (player != null && downed.livesLeft() > 0) {
                    player.setGameMode(GameType.SPECTATOR);
                }
                broadcast(run, message("downed", name(downed.player()), downed.livesLeft()));
            }
            case RunEvent.PlayerRespawned respawned -> respawn(run, respawned.player());
            case RunEvent.RoomDiscovered room -> listeners.forEach(listener -> listener.roomDiscovered(run, room.room()));
            case RunEvent.RoomCleared room -> listeners.forEach(listener -> listener.roomCleared(run, room.room()));
            case RunEvent.BossStarted boss -> listeners.forEach(listener -> listener.bossStarted(run));
            case RunEvent.BossPhaseTwo boss -> listeners.forEach(listener -> listener.bossPhaseTwo(run));
            case RunEvent.Ended ended -> finish(run, ended.result());
        }
    }

    private void playerLeft(RunInstance run, RunEvent.PlayerLeft left) {
        UUID id = left.player();
        byPlayer.remove(id, run);
        ServerPlayer player = player(id);
        boolean entered = run.unmarkEntered(id);
        if (player != null && entered) {
            listeners.forEach(listener -> listener.playerLeaving(run, player));
        }
        // Une déconnexion est rendue à la reconnexion ; un départ volontaire tout de suite.
        if (player != null && left.reason() == LeaveReason.QUIT) {
            restoreNow(player);
            player.sendSystemMessage(message("left"));
        }
        broadcast(run, message("player_left", name(id)));
        listeners.forEach(listener -> listener.lobbyChanged(run));
    }

    private void build(RunInstance run) {
        DungeonDefinition definition = run.definition();
        Kit kit = kits.get(net.minecraft.resources.ResourceLocation.parse(definition.kit())).orElse(null);
        ServerLevel level = server == null ? null : site.level(server);
        PreparedDungeon dungeon = null;
        if (kit != null && level != null) {
            try {
                Layout layout = DungeonAssembler.assemble(kit, run.run().seed());
                dungeon = PreparedDungeon.prepare(server.getStructureManager(), layout);
            } catch (GenerationException | IllegalStateException e) {
                ArcadiaDungeon.LOGGER.error("Partie : génération impossible (donjon {}, seed {})",
                        definition.id(), run.run().seed(), e);
            }
        } else {
            ArcadiaDungeon.LOGGER.error("Partie : kit {} ou niveau absent (donjon {})", definition.kit(), definition.id());
        }
        if (dungeon == null) {
            broadcast(run, message("build_failed"));
            run.run().buildFailed();
            return;
        }
        PreparedDungeon prepared = dungeon;
        InstanceSlots.Slot slot = InstanceSlots.claim(level, site.base(), prepared::bounds);
        run.setInstance(level, prepared, slot);
        InstanceChunks.force(level, slot.bounds());
        broadcast(run, message("building"));
        builder.submit(level, prepared, slot.origin(),
                () -> {
                    run.buildFinished();
                    run.run().buildSucceeded(RunRooms.combatRooms(prepared.layout()));
                    flush(run);
                    cleanupIfEnded(run);
                },
                error -> {
                    run.buildFinished();
                    broadcast(run, message("build_failed"));
                    run.run().buildFailed();
                    flush(run);
                    cleanupIfEnded(run);
                });
    }

    private void enterAll(RunInstance run) {
        ArcadiaDungeon.LOGGER.info("Partie commencée : donjon={} seed={} joueurs={} salles={}",
                run.definition().id(), run.run().seed(), run.run().playerCount(), run.run().roomsTotal());
        for (RunPlayer member : run.run().players()) {
            ServerPlayer player = player(member.id());
            if (player == null) {
                run.run().leave(member.id(), LeaveReason.DISCONNECT);
                continue;
            }
            // Mort hors du donjon pendant le décompte : rien n'est isolé, il quitte la partie.
            if (unableToEnter(player)) {
                player.sendSystemMessage(RunAnswer.DEAD.message());
                run.run().leave(member.id(), LeaveReason.QUIT);
                continue;
            }
            // Un ancien état non rendu passe avant tout : jamais d'écrasement.
            if (InventoryIsolation.hasPending(player) && !InventoryIsolation.restore(player, this::teleport)
                    || !InventoryIsolation.isolate(player)) {
                player.sendSystemMessage(RunAnswer.PENDING_RESTORE.message());
                run.run().leave(member.id(), LeaveReason.QUIT);
                continue;
            }
            run.markEntered(member.id());
            player.setGameMode(GameType.ADVENTURE);
            toSpawn(run, player);
            listeners.forEach(listener -> listener.playerEntered(run, player));
        }
        if (run.phase() == RunPhase.ACTIVE) {
            listeners.forEach(listener -> listener.started(run));
            broadcast(run, message("started"));
        }
    }

    private void respawn(RunInstance run, UUID id) {
        ServerPlayer player = player(id);
        if (player == null) {
            return;
        }
        player.setGameMode(GameType.ADVENTURE);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5);
        toSpawn(run, player);
        listeners.forEach(listener -> listener.playerRespawned(run, player));
    }

    private static boolean unableToEnter(ServerPlayer player) {
        return player.isDeadOrDying() || player.isRemoved();
    }

    private void finish(RunInstance run, RunResult result) {
        ArcadiaDungeon.LOGGER.info("Partie finie : donjon={} seed={} issue={} raison={} durée={} salles={}/{}",
                result.dungeonId(), result.seed(), result.outcome(), result.reason(), result.durationTicks(),
                result.roomsCleared(), result.roomsTotal());
        listeners.forEach(listener -> listener.ended(run, result));
        runs.remove(run);
        for (Map.Entry<UUID, PlayerReward> entry : result.rewards().entrySet()) {
            UUID id = entry.getKey();
            byPlayer.remove(id, run);
            ServerPlayer player = player(id);
            if (player != null && run.unmarkEntered(id)) {
                listeners.forEach(listener -> listener.playerLeaving(run, player));
            }
            // Restauration d'abord, récompenses ensuite.
            boolean restored = player != null && restoreNow(player);
            RewardSummary summary = RunRewards.give(server, id, restored ? player : null, result, entry.getValue());
            if (player != null) {
                player.sendSystemMessage(resultMessage(result, summary));
                listeners.forEach(listener -> listener.rewarded(run, player, result, summary));
            }
        }
        cleanupIfEnded(run);
    }

    private void cleanupIfEnded(RunInstance run) {
        if (run.phase() != RunPhase.ENDED || run.building() || run.slot() == null || !run.queueCleanup()) {
            return;
        }
        run.level().ifPresent(level -> cleaner.submit(level, run.slot().index(), run.slot().bounds()));
    }

    // ---------------------------------------------------------------- joueurs

    private boolean restoreNow(ServerPlayer player) {
        if (InventoryIsolation.restore(player, this::teleport)) {
            return true;
        }
        player.sendSystemMessage(message("restore_failed"));
        return false;
    }

    private void toSpawn(RunInstance run, ServerPlayer player) {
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

    private Component name(UUID id) {
        ServerPlayer player = player(id);
        return player == null ? Component.literal(id.toString().substring(0, 8)) : player.getDisplayName();
    }

    private void broadcast(RunInstance run, Component text) {
        for (RunPlayer member : run.run().players()) {
            ServerPlayer player = player(member.id());
            if (player != null) {
                player.sendSystemMessage(text);
            }
        }
    }

    private Component resultMessage(RunResult result, RewardSummary summary) {
        String outcome = result.outcome().name().toLowerCase(java.util.Locale.ROOT);
        Component className = classes.get(summary.classId())
                .<Component>map(definition -> Component.translatable(definition.nameKey()))
                .orElse(Component.literal(summary.classId()));
        Component text = message("result." + outcome, RunTime.format(result.durationTicks()),
                result.roomsCleared(), result.roomsTotal(), summary.xp(), className, summary.levelAfter());
        if (summary.newRecord()) {
            text = text.copy().append(" ").append(message("result.record"));
        }
        return text;
    }

    static Component message(String key, Object... arguments) {
        return Component.translatable(ArcadiaDungeon.MOD_ID + ".run." + key, arguments);
    }
}
