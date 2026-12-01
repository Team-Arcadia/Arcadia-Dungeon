package com.arcadia.dungeon.player;

import com.arcadia.dungeon.dialogue.DialogueService;
import com.arcadia.dungeon.economy.EconomyService;
import com.arcadia.dungeon.gear.ChestLootService;
import com.arcadia.dungeon.gear.LootService;
import com.arcadia.dungeon.marker.ChestReveal;
import com.arcadia.dungeon.marker.MarkerService;
import com.arcadia.dungeon.net.RateLimiter;
import com.arcadia.dungeon.quest.QuestService;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Cycle de vie des données des joueurs : ouverture (et migration) avant le démarrage, écriture à chaque sauvegarde
 * du monde, libération à la déconnexion (après tous les autres écouteurs), fermeture à l'arrêt. Balaye aussi les
 * tables par partie des services ({@value #RUN_SWEEP_TICKS} ticks) et répond à {@code /arcadia_dungeon perf}.
 */
public final class PlayerDataSetup {

    static final int RUN_SWEEP_TICKS = 6000;

    /** Services dont les tables sont suivies et balayées. */
    public record Services(RunManager runs, QuestService quests, DialogueService dialogues, EconomyService economy,
                           LootService loot, ChestLootService chestLoot, ChestReveal chests, MarkerService markers,
                           com.arcadia.dungeon.combat.CombatTracker combat) {
    }

    private PlayerDataSetup() {}

    public static void install(IEventBus modBus, IEventBus gameBus, Services services) {
        PlayerAttachments.register(modBus);
        gameBus.addListener((ServerAboutToStartEvent event) -> PlayerData.get(event.getServer()));
        gameBus.addListener(EventPriority.LOWEST, (PlayerEvent.PlayerLoggedOutEvent event) -> {
            PlayerData data = PlayerData.peek();
            if (data != null && !event.getEntity().level().isClientSide()) {
                data.release(event.getEntity().getUUID());
            }
        });
        gameBus.addListener((LevelEvent.Save event) -> {
            PlayerData data = PlayerData.peek();
            if (data != null && event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
                data.flush();
            }
        });
        gameBus.addListener((ServerTickEvent.Post event) -> {
            PlayerData data = PlayerData.peek();
            if (data != null) {
                data.tick();
            }
            if (event.getServer().getTickCount() % RUN_SWEEP_TICKS == 0) {
                sweepRuns(services);
            }
        });
        // Seul arrêt propre des fichiers : écritures admin différées d'abord, puis fichiers de joueurs (file hors
        // thread vidée et attendue). Ordre fixe, une seule écriture par fichier.
        gameBus.addListener(EventPriority.LOWEST, (ServerStoppedEvent event) -> {
            com.arcadia.dungeon.archive.DeferredFiles.flush();
            PlayerData data = PlayerData.peek();
            if (data != null) {
                data.close();
            }
        });
        gameBus.addListener((RegisterCommandsEvent event) -> event.getDispatcher().register(
                Commands.literal("arcadia_dungeon").then(Commands.literal("perf")
                        .requires(com.arcadia.dungeon.server.ModPermissions.command(
                                com.arcadia.dungeon.server.ModPermissions.ADMIN))
                        .executes(context -> {
                            Map<String, Integer> sizes = Diagnostics.sizes();
                            context.getSource().sendSuccess(() -> Component.literal("Arcadia Dungeon : tables"
                                    + " internes"), false);
                            sizes.forEach((name, size) -> context.getSource().sendSuccess(
                                    () -> Component.literal("  " + name + " = " + size), false));
                            return sizes.size();
                        }))));
        track(services);
    }

    /** Retire des services les parties qui ne sont plus en cours (écouteur de fin en échec). */
    public static void sweepRuns(Services services) {
        Set<RunInstance> live = new HashSet<>(services.runs().runs());
        services.quests().retainRuns(live::contains);
        services.loot().retainRuns(live::contains);
        services.chestLoot().retainRuns(live::contains);
        services.chests().retainRuns(live::contains);
        services.markers().retainRuns(live::contains);
        services.combat().retainRuns(live::contains);
    }

    private static void track(Services services) {
        Diagnostics.track("players.loaded", () -> count(PlayerData.peek(), PlayerData::loadedCount));
        Diagnostics.track("players.pending_writes", () -> count(PlayerData.peek(), PlayerData::pendingCount));
        Diagnostics.track("players.recent", () -> count(PlayerData.peek(), PlayerData::recentCount));
        Diagnostics.track("rate_limiters.entries", RateLimiter::totalEntries);
        Diagnostics.track("runs.active", () -> services.runs().runs().size());
        Diagnostics.track("dialogue.sessions", services.dialogues()::sessionCount);
        Diagnostics.track("quest.pending", services.quests()::pendingCount);
        Diagnostics.track("quest.downed_runs", services.quests()::trackedRuns);
        Diagnostics.track("economy.last_gain", services.economy()::lastGainCount);
        Diagnostics.track("loot.runs", services.loot()::trackedRuns);
        Diagnostics.track("loot.last_run", services.loot()::lastRunCount);
        Diagnostics.track("chest_loot.runs", services.chestLoot()::trackedRuns);
        Diagnostics.track("chest_reveal.runs", services.chests()::trackedRuns);
        Diagnostics.track("markers.runs", services.markers()::trackedRuns);
        Diagnostics.track("combat.runs", services.combat()::trackedRuns);
    }

    private static int count(PlayerData data, java.util.function.ToIntFunction<PlayerData> size) {
        return data == null ? 0 : size.applyAsInt(data);
    }
}
