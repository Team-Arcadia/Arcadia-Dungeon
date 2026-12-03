package com.arcadia.dungeon.run;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.core.run.PlayerReward;
import com.arcadia.dungeon.core.run.RunEvent;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.core.run.RunPlayer;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.core.run.RunRooms;
import com.arcadia.dungeon.inventory.InventoryIsolation;
import com.arcadia.dungeon.world.InstanceChunks;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.Planner;
import com.arcadia.dungeon.world.PreparedDungeon;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.Map;
import java.util.UUID;

/**
 * Applique au monde les événements d'une {@link com.arcadia.dungeon.core.run.Run} : messages, construction de
 * l'instance, entrée des joueurs, réapparition, fin de partie (restauration puis récompenses) et nettoyage.
 * L'état (parties, joueurs, écouteurs) reste dans {@link RunManager}.
 */
final class RunApplier {

    private final RunManager runs;

    RunApplier(RunManager runs) {
        this.runs = runs;
    }

    void apply(RunInstance run, RunEvent event) {
        switch (event) {
            case RunEvent.PlayerJoined joined -> {
                runs.broadcast(run, RunManager.message("joined", runs.name(joined.player())));
                runs.each(listener -> listener.lobbyChanged(run));
            }
            case RunEvent.PlayerLeft left -> playerLeft(run, left);
            case RunEvent.HostChanged changed -> {
                runs.broadcast(run, RunManager.message("host", runs.name(changed.host())));
                runs.each(listener -> listener.lobbyChanged(run));
            }
            case RunEvent.CountdownStarted started -> {
                runs.broadcast(run, RunManager.message("countdown", Math.max(1, started.ticks() / 20)));
                runs.each(listener -> listener.lobbyChanged(run));
            }
            case RunEvent.CountdownCancelled cancelled -> {
                runs.broadcast(run, RunManager.message("countdown_cancelled"));
                runs.each(listener -> listener.lobbyChanged(run));
            }
            case RunEvent.BuildRequested requested -> build(run);
            case RunEvent.Started started -> enterAll(run);
            case RunEvent.PlayerDowned downed -> {
                ServerPlayer player = runs.player(downed.player());
                if (player != null && downed.livesLeft() > 0) {
                    player.setGameMode(GameType.SPECTATOR);
                }
                runs.broadcast(run, RunManager.message("downed", runs.name(downed.player()), downed.livesLeft()));
                runs.each(listener -> listener.playerDowned(run, downed.player()));
            }
            case RunEvent.PlayerRespawned respawned -> respawn(run, respawned.player());
            case RunEvent.RoomDiscovered room -> runs.each(listener -> listener.roomDiscovered(run, room.room()));
            case RunEvent.RoomCleared room -> runs.each(listener -> listener.roomCleared(run, room.room()));
            case RunEvent.BossStarted boss -> runs.each(listener -> listener.bossStarted(run));
            case RunEvent.BossPhaseTwo boss -> runs.each(listener -> listener.bossPhaseTwo(run));
            case RunEvent.Ended ended -> finish(run, ended.result());
        }
    }

    private void playerLeft(RunInstance run, RunEvent.PlayerLeft left) {
        UUID id = left.player();
        runs.byPlayer.remove(id, run);
        ServerPlayer player = runs.player(id);
        boolean entered = run.unmarkEntered(id);
        if (player != null && entered) {
            runs.each(listener -> listener.playerLeaving(run, player));
        }
        // Une déconnexion est rendue à la reconnexion ; un départ volontaire tout de suite.
        if (player != null && left.reason() == LeaveReason.QUIT) {
            runs.restoreNow(player);
            player.sendSystemMessage(RunManager.message("left"));
        }
        runs.broadcast(run, RunManager.message("player_left", runs.name(id)));
        runs.each(listener -> listener.lobbyChanged(run));
    }

    /**
     * Construction : le plan est calculé hors du thread serveur, puis appliqué ici (gabarits, emplacement, prise
     * asynchrone des chunks des pièces) ; la pose avance ensuite dans le budget commun, avec un avancement montré aux
     * joueurs et un délai maximal ({@link com.arcadia.dungeon.world.BuildBudget}).
     */
    private void build(RunInstance run) {
        DungeonDefinition definition = run.definition();
        Kit kit = runs.kits.get(net.minecraft.resources.ResourceLocation.parse(definition.kit())).orElse(null);
        ServerLevel level = runs.server == null ? null : runs.site.level(runs.server);
        if (kit == null || level == null) {
            ArcadiaDungeon.LOGGER.error("Partie : kit {} ou niveau absent (donjon {})", definition.kit(), definition.id());
            buildFailed(run);
            return;
        }
        // Nombre de salles propre au donjon (réglage du monde), sinon celui du kit.
        Kit sized = definition.rooms().isKit() ? kit
                : kit.with(definition.rooms().apply(kit.settings()), kit.pieces());
        net.minecraft.server.MinecraftServer server = runs.server;
        runs.broadcast(run, RunManager.message("building"));
        Planner.compute(com.arcadia.dungeon.creator.CreatorLayouts.planner(definition, sized, run.run().seed()),
                (layout, error) -> server.execute(() -> planned(run, level, layout, error)));
    }

    private void planned(RunInstance run, ServerLevel level, Layout layout, RuntimeException error) {
        if (run.phase() != RunPhase.BUILDING || !runs.runs.contains(run)) {
            return;
        }
        PreparedDungeon dungeon = null;
        if (error == null) {
            try {
                int probe = com.arcadia.dungeon.perf.Probe.enter(com.arcadia.dungeon.perf.Probe.Site.BUILD_PREPARE);
                try {
                    dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(), layout);
                } finally {
                    com.arcadia.dungeon.perf.Probe.exit(probe);
                }
            } catch (IllegalStateException e) {
                error = e;
            }
        }
        if (dungeon == null) {
            ArcadiaDungeon.LOGGER.error("Partie : génération impossible (donjon {}, seed {})",
                    run.definition().id(), run.run().seed(), error);
            buildFailed(run);
            return;
        }
        PreparedDungeon prepared = dungeon;
        InstanceSlots.Slot slot = InstanceSlots.claim(level, runs.site.base(), prepared::bounds);
        run.setInstance(level, prepared, slot);
        int probe = com.arcadia.dungeon.perf.Probe.enter(com.arcadia.dungeon.perf.Probe.Site.BUILD_FORCE);
        InstanceChunks.Hold chunks;
        try {
            chunks = InstanceChunks.hold(level, prepared.occupiedChunks(slot.origin()));
        } finally {
            com.arcadia.dungeon.perf.Probe.exit(probe);
        }
        run.holdChunks(chunks);
        runs.builder.submit(level, prepared, slot.origin(), chunks,
                () -> {
                    run.buildFinished();
                    run.run().buildSucceeded(RunRooms.combatRooms(prepared.layout()));
                    runs.flush(run);
                    cleanupIfEnded(run);
                },
                message -> {
                    run.buildFinished();
                    buildFailed(run);
                    cleanupIfEnded(run);
                },
                percent -> progress(run, percent));
    }

    private void buildFailed(RunInstance run) {
        runs.broadcast(run, RunManager.message("build_failed"));
        run.run().buildFailed();
        runs.flush(run);
    }

    /** Avancement de la pose, dans la barre d'action des joueurs de la partie. */
    private void progress(RunInstance run, int percent) {
        Component text = Component.translatableWithFallback("arcadia_dungeon.run.building_progress",
                "Construction du donjon… %s %%", percent);
        for (RunPlayer member : run.run().players()) {
            ServerPlayer player = runs.player(member.id());
            if (player != null) {
                player.displayClientMessage(text, true);
            }
        }
    }

    private void enterAll(RunInstance run) {
        ArcadiaDungeon.LOGGER.info("Partie commencée : donjon={} seed={} joueurs={} salles={}",
                run.definition().id(), run.run().seed(), run.run().playerCount(), run.run().roomsTotal());
        for (RunPlayer member : run.run().players()) {
            ServerPlayer player = runs.player(member.id());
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
            int probe = com.arcadia.dungeon.perf.Probe.enter(com.arcadia.dungeon.perf.Probe.Site.RUN_ENTER);
            try {
                // Un ancien état non rendu passe avant tout : jamais d'écrasement.
                if (InventoryIsolation.hasPending(player) && !InventoryIsolation.restore(player, runs::teleport)
                        || !InventoryIsolation.isolate(player)) {
                    player.sendSystemMessage(RunAnswer.PENDING_RESTORE.message());
                    run.run().leave(member.id(), LeaveReason.QUIT);
                    continue;
                }
                run.markEntered(member.id());
                player.setGameMode(GameType.ADVENTURE);
                runs.toSpawn(run, player);
            } finally {
                com.arcadia.dungeon.perf.Probe.exit(probe);
            }
            runs.each(listener -> listener.playerEntered(run, player));
        }
        if (run.phase() == RunPhase.ACTIVE) {
            runs.each(listener -> listener.started(run));
            runs.broadcast(run, RunManager.message("started"));
        }
    }

    private void respawn(RunInstance run, UUID id) {
        ServerPlayer player = runs.player(id);
        if (player == null) {
            return;
        }
        player.setGameMode(GameType.ADVENTURE);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5);
        runs.toSpawn(run, player);
        runs.each(listener -> listener.playerRespawned(run, player));
    }

    static boolean unableToEnter(ServerPlayer player) {
        return player.isDeadOrDying() || player.isRemoved();
    }

    private void finish(RunInstance run, RunResult result) {
        ArcadiaDungeon.LOGGER.info("Partie finie : donjon={} seed={} issue={} raison={} durée={} salles={}/{}",
                result.dungeonId(), result.seed(), result.outcome(), result.reason(), result.durationTicks(),
                result.roomsCleared(), result.roomsTotal());
        runs.each(listener -> listener.ended(run, result));
        runs.runs.remove(run);
        for (Map.Entry<UUID, PlayerReward> entry : result.rewards().entrySet()) {
            UUID id = entry.getKey();
            runs.byPlayer.remove(id, run);
            ServerPlayer player = runs.player(id);
            if (player != null && run.unmarkEntered(id)) {
                runs.each(listener -> listener.playerLeaving(run, player));
            }
            // Restauration d'abord, récompenses ensuite.
            int probe = com.arcadia.dungeon.perf.Probe.enter(com.arcadia.dungeon.perf.Probe.Site.RUN_FINISH);
            RewardSummary summary;
            try {
                boolean restored = player != null && runs.restoreNow(player);
                summary = RunRewards.give(runs.server, id, restored ? player : null, result, entry.getValue(),
                        run.debugForced());
            } finally {
                com.arcadia.dungeon.perf.Probe.exit(probe);
            }
            if (player != null) {
                player.sendSystemMessage(resultMessage(result, summary));
                runs.each(listener -> listener.rewarded(run, player, result, summary));
            }
        }
        cleanupIfEnded(run);
    }

    private void cleanupIfEnded(RunInstance run) {
        if (run.phase() != RunPhase.ENDED || run.building() || run.slot() == null || !run.queueCleanup()) {
            return;
        }
        ServerLevel level = run.level().orElse(null);
        if (level == null) {
            InstanceChunks.Hold chunks = run.takeChunks();
            if (chunks != null) {
                chunks.release();
            }
            return;
        }
        long[] occupied = run.dungeon().map(d -> d.occupiedChunks(run.slot().origin()))
                .orElseGet(() -> InstanceChunks.chunksOf(run.slot().bounds()));
        runs.cleaner.submit(level, run.slot().index(), run.slot().bounds(), occupied, run.takeChunks());
    }

    Component resultMessage(RunResult result, RewardSummary summary) {
        String outcome = result.outcome().name().toLowerCase(java.util.Locale.ROOT);
        Component className = runs.classes.get(summary.classId())
                .<Component>map(definition -> Component.translatable(definition.nameKey()))
                .orElse(Component.literal(summary.classId()));
        Component text = RunManager.message("result." + outcome, RunTime.format(result.durationTicks()),
                result.roomsCleared(), result.roomsTotal(), summary.xp(), className, summary.levelAfter());
        if (summary.newRecord()) {
            text = text.copy().append(" ").append(RunManager.message("result.record"));
        }
        return text;
    }

    /** Marge autour de l'instance avant qu'un joueur à terre (spectateur) soit ramené. */
    static final int SPECTATOR_LEASH = 8;

    /**
     * Les joueurs à terre sont spectateurs : le menu spectateur peut les téléporter vers n'importe quel joueur du
     * niveau, donc dans l'instance d'une autre partie. Hors de leur instance (marge {@value #SPECTATOR_LEASH}), ils
     * reviennent au départ de la leur.
     */
    void keepSpectatorsHome(RunInstance run) {
        net.minecraft.world.level.levelgen.structure.BoundingBox box = run.bounds().orElse(null);
        ServerLevel level = run.level().orElse(null);
        if (box == null || level == null) {
            return;
        }
        for (RunPlayer member : run.run().players()) {
            if (!member.downed() || !run.hasEntered(member.id())) {
                continue;
            }
            ServerPlayer player = runs.player(member.id());
            if (player != null && (player.level() != level
                    || !box.inflatedBy(SPECTATOR_LEASH).isInside(player.blockPosition()))) {
                runs.toSpawn(run, player);
            }
        }
    }
}
