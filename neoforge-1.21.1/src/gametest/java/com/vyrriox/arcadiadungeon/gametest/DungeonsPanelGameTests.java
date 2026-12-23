package com.vyrriox.arcadiadungeon.gametest;

import com.arcadia.lib.ui.PanelEntry;
import com.vyrriox.arcadiadungeon.config.ConfigManager;
import com.vyrriox.arcadiadungeon.config.DungeonConfig;
import com.vyrriox.arcadiadungeon.config.MobSpawnConfig;
import com.vyrriox.arcadiadungeon.config.SpawnPointConfig;
import com.vyrriox.arcadiadungeon.config.WaveConfig;
import com.vyrriox.arcadiadungeon.dungeon.DungeonManager;
import com.vyrriox.arcadiadungeon.dungeon.PlayerProgressManager;
import com.vyrriox.arcadiadungeon.dungeon.WeeklyLeaderboard;
import com.vyrriox.arcadiadungeon.hub.DungeonsPanel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * The dungeon list a player opens from the hub: what it offers, and where a click lands.
 *
 * <p>Other tests add and remove dungeons on the same server at the same time, so each test only
 * reads the rows of its own.</p>
 *
 * @author vyrriox
 */
@GameTestHolder("arcadia_dungeon")
@PrefixGameTestTemplate(false)
public class DungeonsPanelGameTests {

    private static final String T = "floor";

    private static DungeonConfig dungeon(GameTestHelper h) {
        String id = "gametest_list_" + UUID.randomUUID().toString().substring(0, 8);
        BlockPos pos = h.absolutePos(new BlockPos(1, 2, 1));
        DungeonConfig config = new DungeonConfig(id, id);
        config.announceStart = false;
        config.teleportBackOnComplete = false;
        config.spawnPoint = new SpawnPointConfig(RunTestKit.dimension(h),
                pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        WaveConfig wave = new WaveConfig(1);
        wave.mobs.add(new MobSpawnConfig("minecraft:pig", 1, config.spawnPoint));
        config.waves.add(wave);
        ConfigManager.getInstance().saveDungeon(config);
        return config;
    }

    /** An area in the sky, wide enough for two dungeons of the same test to share it. */
    private static void area(GameTestHelper h, DungeonConfig config, BlockPos corner) {
        config.areaPos1 = new DungeonConfig.AreaPos(RunTestKit.dimension(h), corner.getX(), corner.getY(), corner.getZ());
        config.areaPos2 = new DungeonConfig.AreaPos(RunTestKit.dimension(h),
                corner.getX() + 8, corner.getY() + 8, corner.getZ() + 8);
    }

    private static PanelEntry row(GameTestHelper h, List<PanelEntry> list, DungeonConfig config) {
        String title = DungeonManager.parseColorCodes(config.name).getString();
        return list.stream().filter(entry -> entry.title().getString().startsWith(title)).findFirst()
                .orElseThrow(() -> RunTestKit.waiting(h, config.id + " is not in the list"));
    }

    private static void check(GameTestHelper h, boolean ok, String message) {
        if (!ok) h.fail(message);
    }

    private static void end(DungeonConfig... configs) {
        for (DungeonConfig config : configs) {
            DungeonManager.getInstance().forceReset(config.id);
            ConfigManager.getInstance().deleteDungeon(config.id);
        }
    }

    @GameTest(template = T)
    public static void aTeamThatRecruitsComesFirstAndALockedDungeonLast(GameTestHelper h) {
        ServerPlayer reader = RunTestKit.fakePlayer(h, "reader");
        ServerPlayer host = RunTestKit.fakePlayer(h, "host");
        DungeonConfig ready = dungeon(h);
        DungeonConfig locked = dungeon(h);
        locked.requiredDungeon = ready.id;
        DungeonConfig recruiting = dungeon(h);
        DungeonManager.getInstance().startDungeon(recruiting.id, host);

        List<PanelEntry> list = new DungeonsPanel().build(reader).entries();
        PanelEntry first = row(h, list, recruiting);
        PanelEntry second = row(h, list, ready);
        PanelEntry last = row(h, list, locked);
        end(ready, locked, recruiting);

        check(h, list.indexOf(first) < list.indexOf(second), "a team that recruits is under a dungeon nobody plays");
        check(h, list.indexOf(second) < list.indexOf(last), "a locked dungeon is over one that can be started");
        check(h, first.enabled() && second.enabled() && !last.enabled(), "the wrong rows can be clicked");
        check(h, first.lore().get(0).getString().contains("1/4"), "the team is not counted: " + first.lore());
        h.succeed();
    }

    /** The row of another dungeon moves to the top between what the player saw and their click. */
    @GameTest(template = T)
    public static void aClickLandsOnTheDungeonItWasMeantFor(GameTestHelper h) {
        ServerPlayer reader = RunTestKit.fakePlayer(h, "reader");
        ServerPlayer host = RunTestKit.fakePlayer(h, "host");
        DungeonConfig wanted = dungeon(h);
        DungeonConfig other = dungeon(h);
        wanted.order = 1;
        other.order = 2;
        DungeonsPanel panel = new DungeonsPanel();
        int seen = row(h, panel.build(reader).entries(), wanted).ref();

        DungeonManager.getInstance().startDungeon(other.id, host);
        panel.build(reader);
        panel.onEntry(reader, seen, 0, () -> {});
        var joined = DungeonManager.getInstance().getPlayerDungeon(reader.getUUID());
        end(wanted, other);

        check(h, joined != null && joined.getConfig() == wanted, "the click opened another dungeon");
        h.succeed();
    }

    @GameTest(template = T)
    public static void aDungeonWaitsForTheOneThatUsesItsRooms(GameTestHelper h) {
        ServerPlayer reader = RunTestKit.fakePlayer(h, "reader");
        ServerPlayer host = RunTestKit.fakePlayer(h, "host");
        DungeonConfig normal = dungeon(h);
        DungeonConfig challenge = dungeon(h);
        BlockPos rooms = h.absolutePos(new BlockPos(0, 60, 0));
        area(h, normal, rooms);
        area(h, challenge, rooms.offset(4, 0, 4));

        boolean before = row(h, new DungeonsPanel().build(reader).entries(), challenge).enabled();
        DungeonManager.getInstance().startDungeon(normal.id, host);
        PanelEntry after = row(h, new DungeonsPanel().build(reader).entries(), challenge);
        boolean refused = DungeonManager.getInstance().startDungeon(challenge.id, reader) == null;
        end(normal, challenge);

        check(h, before, "the dungeon is closed although nobody plays there");
        check(h, refused, "two dungeons share their rooms and both started");
        check(h, !after.enabled(), "the list still offers a dungeon the manager refuses");
        h.succeed();
    }

    @GameTest(template = T)
    public static void aPlayerInARunIsOfferedNothingElse(GameTestHelper h) {
        ServerPlayer reader = RunTestKit.fakePlayer(h, "reader");
        DungeonConfig own = dungeon(h);
        DungeonConfig other = dungeon(h);
        DungeonManager.getInstance().startDungeon(own.id, reader);

        DungeonsPanel panel = new DungeonsPanel();
        List<PanelEntry> list = panel.build(reader).entries();
        PanelEntry first = list.get(0);
        long lit = list.stream().filter(PanelEntry::enabled).count();
        panel.onEntry(reader, first.ref(), 0, () -> {});
        var after = DungeonManager.getInstance().getPlayerDungeon(reader.getUUID());
        end(own, other);

        check(h, first == row(h, list, own) && first.enabled(), "the player's own run is not at the top, lit");
        check(h, lit == 1, "another dungeon can be clicked by a player who is already in a run");
        check(h, after != null && after.getConfig() == own, "a click on the own run left it");
        h.succeed();
    }

    /** Whoever plays a lot leaves the first half of a recruitment to the others. */
    @GameTest(template = T)
    public static void aRegularIsNotOfferedATeamTooEarly(GameTestHelper h) {
        ServerPlayer regular = RunTestKit.fakePlayer(h, "regular");
        ServerPlayer newcomer = RunTestKit.fakePlayer(h, "newcomer");
        DungeonConfig config = dungeon(h);
        DungeonManager.getInstance().startDungeon(config.id, RunTestKit.fakePlayer(h, "host"));
        var week = WeeklyLeaderboard.getInstance().getData().playerCompletions;
        week.put(regular.getUUID().toString(), config.settings.antiMonopoleThreshold);

        boolean toRegular = row(h, new DungeonsPanel().build(regular).entries(), config).enabled();
        boolean toNewcomer = row(h, new DungeonsPanel().build(newcomer).entries(), config).enabled();
        boolean joined = DungeonManager.getInstance().joinDungeon(config.id, regular);
        week.remove(regular.getUUID().toString());
        end(config);

        check(h, !joined && !toRegular, "a team is offered to a player the manager still refuses");
        check(h, toNewcomer, "the team is closed to a player who has not played this week");
        h.succeed();
    }

    @GameTest(template = T)
    public static void aDungeonWithNothingInsideIsNotOffered(GameTestHelper h) {
        ServerPlayer reader = RunTestKit.fakePlayer(h, "reader");
        DungeonConfig config = dungeon(h);
        config.waves.clear();

        boolean offered = row(h, new DungeonsPanel().build(reader).entries(), config).enabled();
        boolean started = DungeonManager.getInstance().startDungeon(config.id, reader) != null;
        end(config);

        check(h, !started && !offered, "a dungeon without a wave or a boss is offered");
        h.succeed();
    }

    @GameTest(template = T)
    public static void theChatOffersWhatTheListOffers(GameTestHelper h) {
        ServerPlayer reader = RunTestKit.fakePlayer(h, "reader");
        DungeonConfig recruiting = dungeon(h);
        DungeonConfig sameRooms = dungeon(h);
        BlockPos rooms = h.absolutePos(new BlockPos(0, 60, 0));
        area(h, recruiting, rooms);
        area(h, sameRooms, rooms);
        DungeonManager.getInstance().startDungeon(recruiting.id, RunTestKit.fakePlayer(h, "host"));

        List<Component> chat = RunTestKit.answers(h, reader.createCommandSourceStack(), "arcadia_dungeon progression");
        String join = click(h, chat, recruiting);
        String wait = click(h, chat, sameRooms);
        end(recruiting, sameRooms);

        check(h, join.contains("/arcadia_dungeon join " + recruiting.id), "the team cannot be joined from the chat: " + join);
        check(h, wait.equals("null"), "the chat offers a dungeon the manager refuses: " + wait);
        h.succeed();
    }

    private static String click(GameTestHelper h, List<Component> chat, DungeonConfig config) {
        return chat.stream().filter(line -> line.getString().contains(". " + config.id)).findFirst()
                .map(line -> String.valueOf(line.getStyle().getClickEvent()))
                .orElseThrow(() -> RunTestKit.waiting(h, config.id + " is not in the chat"));
    }

    @GameTest(template = T)
    public static void aClearedDungeonShowsItsRecordAndAPlainName(GameTestHelper h) {
        ServerPlayer reader = RunTestKit.fakePlayer(h, "reader");
        DungeonConfig config = dungeon(h);
        config.name = "&6" + config.id;
        config.settings.timeLimitSeconds = 1800;
        String uuid = reader.getUUID().toString();
        PlayerProgressManager.getInstance().setPlayerDungeon(uuid, "reader", config.id, 3, 754);

        PanelEntry shown = row(h, new DungeonsPanel().build(reader).entries(), config);
        PlayerProgressManager.getInstance().resetPlayer(uuid);
        end(config);

        check(h, shown.title().getString().equals(config.id + " \u2714"), "the name is " + shown.title().getString());
        check(h, shown.title().getStyle().getColor() == null, "the name does not take the colour of the theme");
        check(h, shown.lore().stream().anyMatch(line -> line.getString().endsWith(" 30m")), "the time limit is not round: " + shown.lore());
        check(h, shown.lore().get(shown.lore().size() - 1).getString().contains("12m 34s"), "the record is not shown: " + shown.lore());
        h.succeed();
    }
}
