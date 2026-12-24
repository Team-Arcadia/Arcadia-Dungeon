package com.vyrriox.arcadiadungeon.hub;

import com.vyrriox.arcadiadungeon.config.ConfigManager;
import com.vyrriox.arcadiadungeon.config.DungeonConfig;
import com.vyrriox.arcadiadungeon.config.DungeonSettings;
import com.vyrriox.arcadiadungeon.config.Messages;
import com.vyrriox.arcadiadungeon.dungeon.DungeonInstance;
import com.vyrriox.arcadiadungeon.dungeon.DungeonManager;
import com.vyrriox.arcadiadungeon.dungeon.DungeonState;
import com.vyrriox.arcadiadungeon.dungeon.PlayerProgressManager;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * What a dungeon has for one player right now. The hub list and the chat commands both read it, so
 * they never disagree on a dungeon.
 *
 * <p>It turns down what {@link DungeonManager#startDungeon} and {@link DungeonManager#joinDungeon}
 * turn down. When several reasons hold, the one that will last the longest is shown.</p>
 *
 * @param clickable the manager would accept this player
 * @param accent    stone of the row in the hub list, 0 for the copper of the theme
 * @param state     what to do, or why not, in the language of the player
 *
 * @author vyrriox
 */
public record DungeonOffer(Gate gate, boolean clickable, Item icon, int accent, MutableComponent state) {

    /** In the order of the list: the player's own run, then a team waiting for players. */
    public enum Gate {
        OWN("panel.gate.own"),
        RECRUITING("panel.gate.recruiting"),
        OPEN("panel.gate.open"),
        CLOSED("panel.gate.closed");

        final String heading;

        Gate(String heading) {
            this.heading = heading;
        }
    }

    static final int GOLD = 0xFFD4A847;
    private static final int RED = 0xFFC04040;

    public static DungeonOffer of(DungeonConfig config, ServerPlayer player) {
        DungeonManager manager = DungeonManager.getInstance();
        DungeonInstance running = manager.getInstance(config.id);
        DungeonInstance own = manager.getPlayerDungeon(player.getUUID());

        if (running != null && running.getState() == DungeonState.RECRUITING) {
            int count = running.getPlayerCount();
            int max = running.getConfig().settings.maxPlayers;
            String time = DungeonManager.formatTime(running.getRecruitmentRemainingSeconds());
            if (running == own) {
                return new DungeonOffer(Gate.OWN, false, Items.BELL, GOLD,
                        Messages.get(player, "panel.joined", "time", time));
            }
            if (count >= max) {
                return new DungeonOffer(Gate.RECRUITING, false, Items.BELL, 0,
                        Messages.get(player, "panel.full", "count", count, "max", max));
            }
            if (own != null) {
                return new DungeonOffer(Gate.RECRUITING, false, Items.BELL, 0, leaveFirst(own, player));
            }
            long wait = manager.getAntiMonopoleWaitSeconds(running, player.getUUID());
            if (wait > 0) {
                return new DungeonOffer(Gate.RECRUITING, false, Items.BELL, 0,
                        Messages.get(player, "panel.new_players_first", "time", DungeonManager.formatTime(wait)));
            }
            return new DungeonOffer(Gate.RECRUITING, true, Items.BELL, GOLD,
                    Messages.get(player, "panel.join", "count", count, "max", max, "time", time));
        }
        if (running != null) {
            String time = DungeonManager.formatTime(running.getElapsedSeconds());
            return running == own
                    ? new DungeonOffer(Gate.OWN, false, Items.IRON_DOOR, GOLD,
                            Messages.get(player, "panel.playing", "time", time))
                    : closed(Items.IRON_DOOR, RED, Messages.get(player, "panel.running_for", "time", time));
        }

        if (config.bosses.isEmpty() && config.waves.isEmpty()) {
            return closed(Items.IRON_BARS, 0, Messages.get(player, "panel.nothing_inside"));
        }
        if (manager.isStoppedByPeaceful(config)) {
            return closed(Items.IRON_BARS, 0, Messages.get(player, "panel.peaceful"));
        }
        String locked = lockedBy(config, player.getUUID().toString());
        if (locked != null) {
            return closed(Items.IRON_BARS, 0, Messages.get(player, "panel.clear_first", "dungeon", locked));
        }
        long availability = manager.getAvailabilityRemainingSeconds(config.id);
        if (availability > 0) {
            return closed(Items.CLOCK, 0,
                    Messages.get(player, "panel.available_in", "time", DungeonManager.formatTime(availability)));
        }
        long cooldown = manager.getCooldownRemainingSeconds(player.getUUID(), config.id);
        if (cooldown > 0) {
            return closed(Items.CLOCK, 0,
                    Messages.get(player, "panel.cooldown", "time", DungeonManager.formatTime(cooldown)));
        }
        DungeonInstance neighbour = manager.getRunInSameArea(config);
        if (neighbour != null) {
            return closed(Items.IRON_DOOR, 0,
                    Messages.get(player, "panel.same_area", "dungeon", nameOf(neighbour.getConfig())));
        }

        if (own != null) return closed(Items.IRON_DOOR, 0, leaveFirst(own, player));

        Item sword = PlayerProgressManager.getInstance().hasCompleted(player.getUUID().toString(), config.id)
                ? Items.GOLDEN_SWORD : Items.IRON_SWORD;
        return new DungeonOffer(Gate.OPEN, true, sword, 0, config.settings.maxPlayers <= 1
                ? Messages.get(player, "panel.start_solo")
                : Messages.get(player, "panel.start_team", "players", teamSize(config.settings)));
    }

    /**
     * Joins the team that recruits, or starts the dungeon. The manager checks every rule and tells
     * the player when it refuses.
     */
    static boolean take(String dungeonId, ServerPlayer player) {
        DungeonManager manager = DungeonManager.getInstance();
        DungeonInstance running = manager.getInstance(dungeonId);
        if (running == null) return manager.startDungeon(dungeonId, player) != null;
        return running.getState() == DungeonState.RECRUITING && manager.joinDungeon(dungeonId, player);
    }

    private static DungeonOffer closed(Item icon, int accent, MutableComponent state) {
        return new DungeonOffer(Gate.CLOSED, false, icon, accent, state);
    }

    private static MutableComponent leaveFirst(DungeonInstance own, ServerPlayer player) {
        return Messages.get(player, own.getState() == DungeonState.RECRUITING ? "panel.in_team" : "panel.in_another");
    }

    /** The dungeon this one is gated behind, by name, or null when it is open. */
    private static String lockedBy(DungeonConfig config, String uuid) {
        if (config.requiredDungeon == null || config.requiredDungeon.isEmpty()) return null;
        if (PlayerProgressManager.getInstance().hasCompleted(uuid, config.requiredDungeon)) return null;
        DungeonConfig required = ConfigManager.getInstance().getDungeon(config.requiredDungeon);
        return required != null ? nameOf(required) : config.requiredDungeon;
    }

    static String teamSize(DungeonSettings settings) {
        return settings.minPlayers >= settings.maxPlayers
                ? String.valueOf(settings.maxPlayers) : settings.minPlayers + "-" + settings.maxPlayers;
    }

    /** Without its colour codes: a white or a dark blue name would vanish on some of the hub's themes. */
    static String nameOf(DungeonConfig config) {
        return config.name == null || config.name.isEmpty()
                ? config.id : DungeonManager.parseColorCodes(config.name).getString();
    }
}
