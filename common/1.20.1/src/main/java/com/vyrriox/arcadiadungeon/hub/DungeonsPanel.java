package com.vyrriox.arcadiadungeon.hub;

import com.arcadia.lib.ui.PanelEntry;
import com.arcadia.lib.ui.PanelProvider;
import com.arcadia.lib.ui.PanelService;
import com.arcadia.lib.ui.PanelSpec;
import com.vyrriox.arcadiadungeon.config.ConfigManager;
import com.vyrriox.arcadiadungeon.config.DungeonConfig;
import com.vyrriox.arcadiadungeon.config.DungeonSettings;
import com.vyrriox.arcadiadungeon.config.Messages;
import com.vyrriox.arcadiadungeon.dungeon.DungeonInstance;
import com.vyrriox.arcadiadungeon.dungeon.DungeonManager;
import com.vyrriox.arcadiadungeon.dungeon.DungeonState;
import com.vyrriox.arcadiadungeon.dungeon.PlayerProgress;
import com.vyrriox.arcadiadungeon.dungeon.PlayerProgressManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The dungeon list in the Arcadia hub.
 *
 * <p><b>The point of this class.</b> Arcadia Dungeon has no client half and is not getting one:
 * it ships no screen, no renderer, no key binding, and nothing here imports a client type. What
 * it does is describe a panel, which the connected client draws with whatever Arcadia Lib it
 * has. The rules stay where they belong: this builds a description and routes a click, and
 * {@link DungeonManager#startDungeon} and {@link DungeonManager#joinDungeon} decide what
 * actually happens and tell the player when they refuse.</p>
 *
 * <p>The listing therefore never enforces anything. It greys out a row the manager is going to
 * turn down so a player is not invited to click for nothing, and that is a courtesy, not a
 * check: clicking a stale row reaches the manager and the manager says no.</p>
 *
 * @author vyrriox
 */
public final class DungeonsPanel implements PanelProvider {

    /** Card id and server action id the hub knows this panel by. */
    public static final String CARD_ID = "dungeon";
    public static final String OPEN_ACTION = "dungeon.open";

    /** Stones of the two rows that stand out; 0 leaves the others to the copper of the theme. */
    private static final int GOLD = 0xFFD4A847;
    private static final int RED = 0xFFC04040;

    /**
     * A shorter list shows whole under the castle that Arcadia Lib draws in the head of the panel.
     * Headings would take the height of that picture, and the order and the icons are enough.
     */
    private static final int HEADINGS_FROM = 7;

    /** The headings of the list, a team waiting for players first. */
    private enum Gate {
        RECRUITING("panel.gate.recruiting"),
        OPEN("panel.gate.open"),
        CLOSED("panel.gate.closed");

        private final String heading;

        Gate(String heading) {
            this.heading = heading;
        }
    }

    private record Row(Gate gate, PanelEntry entry) {}

    /** Who has the list open: its timers and teams move while they read it. Server thread only. */
    private static final Set<UUID> VIEWERS = new HashSet<>();

    /**
     * Dungeon ids by entry ref. A ref keeps its dungeon until the panel closes: rows change place
     * under the cursor, and a click may arrive after the one it was meant for has moved.
     */
    private final List<String> refs = new ArrayList<>();

    @Override
    public String cardId() {
        return CARD_ID;
    }

    /** Opens the dungeon list for this player. */
    public static void open(ServerPlayer player) {
        PanelService.open(player, new DungeonsPanel());
        VIEWERS.add(player.getUUID());
    }

    @Override
    public void onClose(ServerPlayer player) {
        VIEWERS.remove(player.getUUID());
    }

    /** Called once a second. */
    public static void refreshOpen(MinecraftServer server) {
        VIEWERS.removeIf(id -> !mayBeReading(server.getPlayerList().getPlayer(id)));
        for (UUID id : List.copyOf(VIEWERS)) {
            PanelService.refresh(server.getPlayerList().getPlayer(id));
        }
    }

    /** The death screen and containers take the place of the list without the client closing it. */
    private static boolean mayBeReading(ServerPlayer player) {
        return player != null && player.isAlive() && player.containerMenu == player.inventoryMenu;
    }

    @Override
    public PanelSpec build(ServerPlayer player) {
        List<DungeonConfig> configs = new ArrayList<>(
                ConfigManager.getInstance().getDungeonConfigs().values());
        configs.removeIf(config -> !config.enabled);
        configs.sort(Comparator.comparingInt((DungeonConfig c) -> c.order)
                .thenComparing(c -> c.name == null ? "" : c.name));

        String uuid = player.getUUID().toString();
        long cleared = configs.stream()
                .filter(config -> PlayerProgressManager.getInstance().hasCompleted(uuid, config.id)).count();
        List<Row> rows = configs.stream().map(config -> rowFor(config, player))
                .sorted(Comparator.comparing(Row::gate)).toList();
        boolean headed = rows.size() >= HEADINGS_FROM && rows.stream().map(Row::gate).distinct().count() > 1;

        // Resolved here, not by the client: without this mod on the client a translation key has
        // no language file to be looked up in, and the player reads the key itself.
        PanelSpec.Builder builder = PanelSpec.builder(Messages.get(player, "panel.title"))
                .empty(Messages.get(player, "panel.empty"));
        if (!configs.isEmpty()) {
            builder.subtitle(Messages.get(player, "panel.cleared", "done", cleared, "total", configs.size()));
        }
        for (Row row : rows) {
            builder.entry(headed ? row.entry().inGroup(Messages.get(player, row.gate().heading)) : row.entry());
        }
        return builder.build();
    }

    private Row rowFor(DungeonConfig config, ServerPlayer player) {
        DungeonManager manager = DungeonManager.getInstance();
        DungeonInstance running = manager.getInstance(config.id);
        DungeonInstance own = manager.getPlayerDungeon(player.getUUID());

        if (running != null && running.getState() == DungeonState.RECRUITING) {
            int count = running.getPlayerCount();
            int max = running.getConfig().settings.maxPlayers;
            long time = running.getRecruitmentRemainingSeconds();
            if (running == own) {
                return row(Gate.RECRUITING, config, player, Items.BELL, GOLD,
                        Messages.get(player, "panel.joined", "time", time));
            }
            if (count >= max) {
                return row(Gate.RECRUITING, config, player, Items.BELL, 0,
                        Messages.get(player, "panel.full", "count", count, "max", max));
            }
            if (own != null) {
                return row(Gate.RECRUITING, config, player, Items.BELL, 0, Messages.get(player, "panel.in_another"));
            }
            long wait = manager.getAntiMonopoleWaitSeconds(running, player.getUUID());
            if (wait > 0) {
                return row(Gate.RECRUITING, config, player, Items.BELL, 0,
                        Messages.get(player, "panel.new_players_first", "time", DungeonManager.formatTime(wait)));
            }
            return clickable(Gate.RECRUITING, config, player, Items.BELL, GOLD,
                    Messages.get(player, "panel.join", "count", count, "max", max, "time", time));
        }
        if (running != null) {
            String time = DungeonManager.formatTime(running.getElapsedSeconds());
            return row(Gate.CLOSED, config, player, Items.IRON_DOOR, RED,
                    Messages.get(player, running == own ? "panel.playing" : "panel.running_for", "time", time));
        }

        if (config.bosses.isEmpty() && config.waves.isEmpty()) {
            return row(Gate.CLOSED, config, player, Items.IRON_BARS, 0, Messages.get(player, "panel.nothing_inside"));
        }
        if (manager.isStoppedByPeaceful(config)) {
            return row(Gate.CLOSED, config, player, Items.IRON_BARS, 0, Messages.get(player, "panel.peaceful"));
        }
        String locked = lockedBy(config, player.getUUID().toString());
        if (locked != null) {
            return row(Gate.CLOSED, config, player, Items.IRON_BARS, 0,
                    Messages.get(player, "panel.clear_first", "dungeon", locked));
        }
        long availability = manager.getAvailabilityRemainingSeconds(config.id);
        if (availability > 0) {
            return row(Gate.CLOSED, config, player, Items.CLOCK, 0,
                    Messages.get(player, "panel.available_in", "time", DungeonManager.formatTime(availability)));
        }
        long cooldown = manager.getCooldownRemainingSeconds(player.getUUID(), config.id);
        if (cooldown > 0) {
            return row(Gate.CLOSED, config, player, Items.CLOCK, 0,
                    Messages.get(player, "panel.cooldown", "time", DungeonManager.formatTime(cooldown)));
        }
        DungeonInstance neighbour = manager.getRunInSameArea(config);
        if (neighbour != null) {
            return row(Gate.CLOSED, config, player, Items.IRON_DOOR, 0,
                    Messages.get(player, "panel.same_area", "dungeon", nameOf(neighbour.getConfig())));
        }

        boolean cleared = PlayerProgressManager.getInstance().hasCompleted(player.getUUID().toString(), config.id);
        Item sword = cleared ? Items.GOLDEN_SWORD : Items.IRON_SWORD;
        if (own != null) {
            return row(Gate.CLOSED, config, player, sword, 0, Messages.get(player, "panel.in_another"));
        }
        return clickable(Gate.OPEN, config, player, sword, 0, Messages.get(player, "panel.click_start"));
    }

    private Row clickable(Gate gate, DungeonConfig config, ServerPlayer player, Item icon, int accent,
                          MutableComponent state) {
        return new Row(gate, entryFor(config, player, icon, accent, state.withStyle(ChatFormatting.GOLD)));
    }

    private Row row(Gate gate, DungeonConfig config, ServerPlayer player, Item icon, int accent, Component state) {
        return new Row(gate, entryFor(config, player, icon, accent, state).disabled());
    }

    /** Only the first line shows on the row, the others are its tooltip. */
    private PanelEntry entryFor(DungeonConfig config, ServerPlayer player, Item icon, int accent, Component state) {
        List<Component> lore = new ArrayList<>();
        lore.add(state);

        DungeonInstance running = DungeonManager.getInstance().getInstance(config.id);
        String team = running == null ? "" : running.getPlayerNames(DungeonManager.getInstance().getServer());
        if (!team.isEmpty()) lore.add(Messages.get(player, "panel.team", "players", team));

        DungeonSettings settings = config.settings;
        lore.add(Messages.get(player, "panel.players", "players", settings.minPlayers >= settings.maxPlayers
                ? settings.maxPlayers : settings.minPlayers + "-" + settings.maxPlayers));
        if (settings.maxDeaths > 0) lore.add(Messages.get(player, "panel.lives", "lives", settings.maxDeaths));
        if (settings.timeLimitSeconds > 0) {
            lore.add(Messages.get(player, "panel.time_limit",
                    "time", DungeonManager.formatTime(settings.timeLimitSeconds)));
        }

        PlayerProgress progress = PlayerProgressManager.getInstance().get(player.getUUID().toString());
        if (progress != null && progress.hasCompleted(config.id)) {
            PlayerProgress.DungeonProgress record = progress.completedDungeons.get(config.id);
            lore.add(Messages.get(player, "panel.record", "count", record.completions,
                    "time", DungeonManager.formatTime(record.bestTimeSeconds)));
        }
        return new PanelEntry(refOf(config.id), new ItemStack(icon),
                DungeonManager.parseColorCodes(nameOf(config)), List.copyOf(lore), Component.empty(), accent, true);
    }

    private int refOf(String dungeonId) {
        int ref = refs.indexOf(dungeonId);
        if (ref >= 0) return ref;
        refs.add(dungeonId);
        return refs.size() - 1;
    }

    /** The dungeon this one is gated behind, by name, or null when it is open. */
    private static String lockedBy(DungeonConfig config, String uuid) {
        if (config.requiredDungeon == null || config.requiredDungeon.isEmpty()) return null;
        if (PlayerProgressManager.getInstance().hasCompleted(uuid, config.requiredDungeon)) return null;
        DungeonConfig required = ConfigManager.getInstance().getDungeon(config.requiredDungeon);
        return required != null ? nameOf(required) : config.requiredDungeon;
    }

    private static String nameOf(DungeonConfig config) {
        return config.name == null || config.name.isEmpty() ? config.id : config.name;
    }

    @Override
    public void onEntry(ServerPlayer player, int ref, int button, Runnable refresh) {
        if (ref < 0 || ref >= refs.size()) return;
        String dungeonId = refs.get(ref);
        DungeonManager manager = DungeonManager.getInstance();
        DungeonInstance running = manager.getInstance(dungeonId);

        // The manager owns every rule and messages the player itself when it refuses, so this
        // does not re-check anything: it picks join or start and lets the manager answer.
        if (running != null && running.getState() == DungeonState.RECRUITING) {
            if (manager.joinDungeon(dungeonId, player)) {
                PanelService.close(player);
                return;
            }
        } else if (running == null) {
            if (manager.startDungeon(dungeonId, player) != null) {
                PanelService.close(player);
                return;
            }
        }
        // Refused, and the player has been told why: show them the list as it is now.
        refresh.run();
    }
}
