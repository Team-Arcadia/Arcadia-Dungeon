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
import net.minecraft.world.item.ItemStack;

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

    /**
     * A shorter list shows whole under the castle that Arcadia Lib draws in the head of the panel.
     * Headings would take the height of that picture, and the order and the icons are enough.
     */
    private static final int HEADINGS_FROM = 7;

    private record Row(DungeonOffer offer, PanelEntry entry) {}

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
                .sorted(Comparator.comparing(row -> row.offer().gate())).toList();
        boolean headed = rows.size() >= HEADINGS_FROM
                && rows.stream().map(row -> row.offer().gate()).distinct().count() > 1;

        // Resolved here, not by the client: without this mod on the client a translation key has
        // no language file to be looked up in, and the player reads the key itself.
        PanelSpec.Builder builder = PanelSpec.builder(Messages.get(player, "panel.title"))
                .empty(Messages.get(player, "panel.empty"));
        if (!configs.isEmpty()) {
            builder.subtitle(Messages.get(player, "panel.cleared", "done", cleared, "total", configs.size()));
        }
        for (Row row : rows) {
            builder.entry(headed ? row.entry().inGroup(Messages.get(player, row.offer().gate().heading)) : row.entry());
        }
        return builder.build();
    }

    /** Only the first line of the lore shows on the row, the others are its tooltip. */
    private Row rowFor(DungeonConfig config, ServerPlayer player) {
        DungeonOffer offer = DungeonOffer.of(config, player);
        List<Component> lore = new ArrayList<>();
        lore.add(offer.clickable() ? offer.state().withStyle(ChatFormatting.GOLD) : offer.state());

        DungeonInstance running = DungeonManager.getInstance().getInstance(config.id);
        String team = running == null ? "" : running.getPlayerNames(DungeonManager.getInstance().getServer());
        if (!team.isEmpty()) lore.add(Messages.get(player, "panel.team", "players", team));

        DungeonSettings settings = config.settings;
        if (offer.gate() != DungeonOffer.Gate.OPEN) {
            lore.add(Messages.get(player, "panel.team_size", "players", DungeonOffer.teamSize(settings)));
        }
        if (settings.maxDeaths > 0) lore.add(Messages.get(player, "panel.lives", "lives", settings.maxDeaths));
        if (settings.timeLimitSeconds > 0) {
            lore.add(Messages.get(player, "panel.time_limit",
                    "time", DungeonManager.formatTime(settings.timeLimitSeconds)));
        }

        MutableComponent title = Component.literal(DungeonOffer.nameOf(config));
        PlayerProgress progress = PlayerProgressManager.getInstance().get(player.getUUID().toString());
        if (progress != null && progress.hasCompleted(config.id)) {
            title.append(Component.literal(" \u2714").withStyle(ChatFormatting.GREEN));
            PlayerProgress.DungeonProgress record = progress.completedDungeons.get(config.id);
            lore.add(Messages.get(player, "panel.record", "count", record.completions,
                    "time", DungeonManager.formatTime(record.bestTimeSeconds)));
        }
        boolean own = offer.gate() == DungeonOffer.Gate.OWN;
        if (own) lore.add(Messages.get(player, "panel.leave_hint").withStyle(ChatFormatting.GRAY));

        // The own run stays lit: greyed out, it would read as one more closed dungeon.
        return new Row(offer, new PanelEntry(refOf(config.id), new ItemStack(offer.icon()), title,
                List.copyOf(lore), Component.empty(), offer.accent(), offer.clickable() || own));
    }

    private int refOf(String dungeonId) {
        int ref = refs.indexOf(dungeonId);
        if (ref >= 0) return ref;
        refs.add(dungeonId);
        return refs.size() - 1;
    }

    @Override
    public void onEntry(ServerPlayer player, int ref, int button, Runnable refresh) {
        if (ref < 0 || ref >= refs.size()) return;
        String dungeonId = refs.get(ref);
        DungeonManager manager = DungeonManager.getInstance();
        DungeonInstance running = manager.getInstance(dungeonId);

        if (running != null && running == manager.getPlayerDungeon(player.getUUID())) {
            PanelService.close(player);
            return;
        }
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
