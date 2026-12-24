package com.vyrriox.arcadiadungeon.gametest;

import com.arcadia.lib.ui.PanelButton;
import com.arcadia.lib.ui.PanelService;
import com.arcadia.lib.ui.PanelSpec;
import com.vyrriox.arcadiadungeon.config.ConfigManager;
import com.vyrriox.arcadiadungeon.config.DungeonConfig;
import com.vyrriox.arcadiadungeon.config.MobSpawnConfig;
import com.vyrriox.arcadiadungeon.config.RewardConfig;
import com.vyrriox.arcadiadungeon.config.SpawnPointConfig;
import com.vyrriox.arcadiadungeon.config.WaveConfig;
import com.vyrriox.arcadiadungeon.dungeon.DungeonInstance;
import com.vyrriox.arcadiadungeon.dungeon.DungeonManager;
import com.vyrriox.arcadiadungeon.dungeon.PlayerProgressManager;
import com.vyrriox.arcadiadungeon.dungeon.RunResult;
import com.vyrriox.arcadiadungeon.hub.RunResultPanel;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * What a player is told when their run ends, and the way back in from there.
 *
 * <p>Each test runs within one tick, so the server never shows a result before the test has read it.</p>
 *
 * @author vyrriox
 */
@GameTestHolder("arcadia_dungeon")
@PrefixGameTestTemplate(false)
public class RunResultGameTests {

    private static final String T = "floor";

    private static DungeonConfig dungeon(GameTestHelper h) {
        String id = "gametest_end_" + UUID.randomUUID().toString().substring(0, 8);
        BlockPos pos = h.absolutePos(new BlockPos(1, 2, 1));
        DungeonConfig config = new DungeonConfig(id, id);
        config.recruitmentDurationSeconds = 0;
        config.cooldownSeconds = 0;
        config.announceStart = false;
        config.announceCompletion = false;
        config.teleportBackOnComplete = false;
        config.spawnPoint = new SpawnPointConfig(RunTestKit.dimension(h),
                pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        WaveConfig wave = new WaveConfig(1);
        wave.mobs.add(new MobSpawnConfig("minecraft:pig", 1, config.spawnPoint));
        config.waves.add(wave);
        ConfigManager.getInstance().saveDungeon(config);
        return config;
    }

    private static ServerPlayer player(GameTestHelper h, String name) {
        ServerPlayer player = RunTestKit.fakePlayer(h, name);
        RunReliabilityGameTests.listPlayer(h, player, true);
        return player;
    }

    private static void end(GameTestHelper h, DungeonConfig config, ServerPlayer... players) {
        DungeonManager.getInstance().forceReset(config.id);
        ConfigManager.getInstance().deleteDungeon(config.id);
        for (ServerPlayer player : players) {
            PanelService.close(player);
            DungeonManager.getInstance().getRunResults().remove(player.getUUID());
            PlayerProgressManager.getInstance().resetPlayer(player.getUUID().toString());
            RunReliabilityGameTests.listPlayer(h, player, false);
        }
    }

    private static RunResult resultOf(ServerPlayer player) {
        return DungeonManager.getInstance().getRunResults().get(player.getUUID());
    }

    private static int count(RunResult result, Item item) {
        return result.loot().items().stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    /** Every line of the panel, titles and lore. */
    private static String read(ServerPlayer player, RunResult result) {
        return new RunResultPanel(result).build(player).entries().stream()
                .map(entry -> entry.title().getString() + " | " + entry.lore().get(0).getString())
                .collect(Collectors.joining("\n"));
    }

    private static void check(GameTestHelper h, boolean ok, String message) {
        if (!ok) h.fail(message);
    }

    @GameTest(template = T)
    public static void aClearedRunNamesWhatItGave(GameTestHelper h) {
        ServerPlayer host = player(h, "host");
        ServerPlayer guest = player(h, "guest");
        DungeonConfig config = dungeon(h);
        config.recruitmentDurationSeconds = 600;
        config.completionRewards.add(new RewardConfig("minecraft:diamond", 3, 1.0));
        config.completionRewards.add(new RewardConfig("minecraft:netherite_ingot", 1, -1));
        RewardConfig box = new RewardConfig("", 0, 1.0);
        box.experience = 40;
        config.completionRewards.add(box);
        PlayerProgressManager.getInstance().setPlayerDungeon(host.getUUID().toString(), "host", config.id, 1, 754);

        DungeonInstance run = DungeonManager.getInstance().startDungeon(config.id, host);
        DungeonManager.getInstance().joinDungeon(config.id, guest);
        DungeonManager.getInstance().finishRecruitment(config.id);
        run.giveRewards(host, List.of(new RewardConfig("minecraft:diamond", 2, 1.0)));
        DungeonManager.getInstance().completeDungeon(config.id);
        RunResult ofHost = resultOf(host);
        RunResult ofGuest = resultOf(guest);
        String hostReads = read(host, ofHost);
        String guestReads = read(guest, ofGuest);
        int diamonds = host.getInventory().countItem(Items.DIAMOND);
        end(h, config, host, guest);

        check(h, diamonds == 5 && ofHost.loot().items().size() == 1 && count(ofHost, Items.DIAMOND) == 5,
                "the panel lists " + ofHost.loot().items() + " and the player has " + diamonds + " diamonds");
        check(h, count(ofGuest, Items.DIAMOND) == 3, "the guest is told of the rewards of the host");
        check(h, hostReads.contains("New record! Your best was 12m 34s"), "no record in:\n" + hostReads);
        check(h, guestReads.contains("Your first clear!"), "no first clear in:\n" + guestReads);
        check(h, hostReads.contains("Team of 2 | host, guest"), "no team in:\n" + hostReads);
        check(h, hostReads.contains("40 experience points"), "no experience in:\n" + hostReads);
        h.succeed();
    }

    /** A lootbox comes from the command of its own mod: only the inventory can tell what it was. */
    @GameTest(template = T)
    public static void theItemsOfACommandAreNamed(GameTestHelper h) {
        ServerPlayer player = player(h, "boxed");
        player.getInventory().add(new ItemStack(Items.EMERALD, 5));
        DungeonConfig config = dungeon(h);
        RewardConfig box = new RewardConfig("", 0, 1.0);
        box.command = "gametest_lootbox %player%";
        config.completionRewards.add(box);
        h.getLevel().getServer().getCommands().getDispatcher().register(Commands.literal("gametest_lootbox")
                .then(Commands.literal("boxed").executes(ctx -> {
                    player.getInventory().add(new ItemStack(Items.EMERALD, 2));
                    return 1;
                })));

        DungeonManager.getInstance().startDungeon(config.id, player);
        DungeonManager.getInstance().completeDungeon(config.id);
        RunResult result = resultOf(player);
        end(h, config, player);

        check(h, count(result, Items.EMERALD) == 2, "the command gave 2 emeralds and the panel lists " + result.loot().items());
        h.succeed();
    }

    /** The rewards of a dead player come with the respawn, and so does the panel that lists them. */
    @GameTest(template = T)
    public static void aDeadPlayerReadsTheResultAfterTheRespawn(GameTestHelper h) {
        ServerPlayer player = player(h, "fallen");
        DungeonConfig config = dungeon(h);
        config.completionRewards.add(new RewardConfig("minecraft:diamond", 3, 1.0));
        DungeonManager manager = DungeonManager.getInstance();
        manager.startDungeon(config.id, player);
        player.setHealth(0);
        manager.completeDungeon(config.id);

        manager.getRunResults().put(player.getUUID(), resultOf(player).shownFrom(0));
        RunResultPanel.openWaiting(h.getLevel().getServer());
        boolean overDeathScreen = PanelService.isOpen(player);

        player.setHealth(20);
        manager.onPlayerRespawned(player);
        RunResult result = resultOf(player);
        boolean atOnce = result.showFrom() <= h.getLevel().getServer().getTickCount();
        manager.getRunResults().put(player.getUUID(), result.shownFrom(0));
        RunResultPanel.openWaiting(h.getLevel().getServer());
        boolean shown = PanelService.isOpen(player);
        boolean kept = resultOf(player) != null;
        end(h, config, player);

        check(h, !overDeathScreen, "the panel opened over the death screen");
        check(h, !atOnce, "the panel comes up under the click on the respawn button");
        check(h, shown && !kept, "the panel did not open once, after the respawn");
        check(h, count(result, Items.DIAMOND) == 3, "the rewards of the respawn are not listed");
        h.succeed();
    }

    @GameTest(template = T)
    public static void aLostRunSaysWhy(GameTestHelper h) {
        ServerPlayer slow = player(h, "slow");
        ServerPlayer fallen = player(h, "fallen");
        DungeonConfig config = dungeon(h);
        config.settings.timeLimitSeconds = 1800;
        DungeonManager manager = DungeonManager.getInstance();

        manager.startDungeon(config.id, slow).setLostTo(RunResult.Ending.TIME_UP);
        manager.failDungeon(config.id);
        PanelSpec late = new RunResultPanel(resultOf(slow)).build(slow);

        manager.startDungeon(config.id, fallen);
        manager.schedulePlayerRemoval(fallen.getUUID());
        manager.processPendingFails();
        PanelSpec out = new RunResultPanel(resultOf(fallen)).build(fallen);
        end(h, config, slow, fallen);

        check(h, late.entries().isEmpty() && late.emptyText().getString().contains("30m"), "time up reads " + late.emptyText());
        check(h, out.title().getString().equals("You are out"), "a player without lives reads " + out.title().getString());
        check(h, out.emptyText().getString().contains("out of 3"), "no lives reads " + out.emptyText());
        h.succeed();
    }

    /** Leaving is a choice, and the setting is there for the dungeons that end in a scene of their own. */
    @GameTest(template = T)
    public static void nothingIsShownToWhoeverLeavesOrWhenTurnedOff(GameTestHelper h) {
        ServerPlayer player = player(h, "leaver");
        DungeonConfig config = dungeon(h);
        DungeonManager manager = DungeonManager.getInstance();
        manager.startDungeon(config.id, player);
        manager.removePlayerFromDungeon(player.getUUID());
        manager.processPendingFails();
        boolean afterLeaving = resultOf(player) != null;

        config.settings.endScreen = false;
        manager.startDungeon(config.id, player);
        manager.completeDungeon(config.id);
        boolean turnedOff = resultOf(player) != null;
        end(h, config, player);

        check(h, !afterLeaving, "a player who left on their own is shown a result");
        check(h, !turnedOff, "endScreen: false still shows the panel");
        h.succeed();
    }

    @GameTest(template = T)
    public static void playAgainStartsTheDungeonWhenItMay(GameTestHelper h) {
        ServerPlayer player = player(h, "again");
        DungeonConfig config = dungeon(h);
        DungeonManager manager = DungeonManager.getInstance();
        manager.startDungeon(config.id, player);
        manager.completeDungeon(config.id);
        RunResultPanel panel = new RunResultPanel(resultOf(player));

        config.cooldownSeconds = 600;
        PanelButton waiting = panel.build(player).buttons().get(0);
        panel.onButton(player, waiting.ref(), 0, () -> {});
        boolean startedTooEarly = manager.getInstance(config.id) != null;

        config.cooldownSeconds = 0;
        PanelButton ready = panel.build(player).buttons().get(0);
        panel.onButton(player, ready.ref(), 0, () -> {});
        boolean started = manager.getPlayerDungeon(player.getUUID()) != null;
        end(h, config, player);

        check(h, !waiting.enabled() && !startedTooEarly, "the button starts a dungeon on cooldown");
        check(h, ready.enabled() && started, "the button does not start the dungeon");
        h.succeed();
    }
}
