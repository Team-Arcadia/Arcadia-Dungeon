package com.vyrriox.arcadiadungeon.hub;

import com.arcadia.lib.ui.PanelButton;
import com.arcadia.lib.ui.PanelButtonStyle;
import com.arcadia.lib.ui.PanelEntry;
import com.arcadia.lib.ui.PanelProvider;
import com.arcadia.lib.ui.PanelService;
import com.arcadia.lib.ui.PanelSpec;
import com.vyrriox.arcadiadungeon.config.ConfigManager;
import com.vyrriox.arcadiadungeon.config.DungeonConfig;
import com.vyrriox.arcadiadungeon.config.DungeonSettings;
import com.vyrriox.arcadiadungeon.config.Messages;
import com.vyrriox.arcadiadungeon.dungeon.DungeonManager;
import com.vyrriox.arcadiadungeon.dungeon.RunResult;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a player reads when their run ends: the time, the record, the team and what they received, or
 * why it was lost. The same castle as {@link DungeonsPanel}, and a button to go again.
 *
 * <p>A lost run has no entry on purpose: Arcadia Lib draws Rivet over the text of an empty panel.</p>
 *
 * @author vyrriox
 */
public final class RunResultPanel implements PanelProvider {

    private static final int REPLAY = 0;
    private static final int WAIT = 1;

    private final RunResult result;

    public RunResultPanel(RunResult result) {
        this.result = result;
    }

    /** Called once a second. */
    public static void openWaiting(MinecraftServer server) {
        DungeonManager manager = DungeonManager.getInstance();
        Map<UUID, RunResult> results = manager.getRunResults();
        int now = server.getTickCount();
        for (Map.Entry<UUID, RunResult> waiting : results.entrySet()) {
            UUID id = waiting.getKey();
            RunResult result = waiting.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null || manager.getPlayerDungeon(id) != null) {
                results.remove(id);
            } else if (!DungeonsPanel.mayBeReading(player)) {
                results.put(id, result.shownFrom(now + RunResult.DELAY_TICKS));
            } else if (now >= result.showFrom()) {
                results.remove(id);
                DungeonsPanel.open(player, new RunResultPanel(result));
            }
        }
    }

    @Override
    public String cardId() {
        return DungeonsPanel.CARD_ID;
    }

    @Override
    public void onClose(ServerPlayer player) {
        DungeonsPanel.closed(player);
    }

    @Override
    public PanelSpec build(ServerPlayer player) {
        String dungeon = DungeonOffer.nameOf(result.dungeon());
        String time = DungeonManager.formatTime(result.seconds());
        DungeonSettings settings = result.dungeon().settings;

        PanelSpec.Builder builder = switch (result.ending()) {
            case CLEARED -> cleared(player, dungeon, time);
            case TIME_UP -> lost(player, "result.failed", dungeon, time, Messages.get(player, "result.time_up",
                    "time", DungeonManager.formatTime(settings.timeLimitSeconds)));
            case NO_LIVES -> lost(player, "result.out", dungeon, time,
                    Messages.get(player, "result.no_lives", "max", settings.maxDeaths));
            case BOSS_LOST -> lost(player, "result.failed", dungeon, time, Messages.get(player, "result.boss_lost"));
        };
        addReplay(builder, player);
        return builder.build();
    }

    private PanelSpec.Builder cleared(ServerPlayer player, String dungeon, String time) {
        PanelSpec.Builder builder = PanelSpec.builder(Messages.get(player, "result.cleared"))
                .subtitle(Component.literal(dungeon));

        Component record = result.previousBest() == 0
                ? Messages.get(player, "result.first")
                : Messages.get(player, result.isRecord() ? "result.new_record" : "result.record",
                        "time", DungeonManager.formatTime(result.previousBest()));
        boolean best = result.previousBest() == 0 || result.isRecord();
        builder.entry(row(new ItemStack(Items.CLOCK), Messages.get(player, "result.time", "time", time), record)
                .withAccent(best ? DungeonOffer.GOLD : 0));

        if (result.team().size() > 1) {
            builder.entry(row(new ItemStack(Items.PLAYER_HEAD), Messages.get(player, "result.team", "count", result.team().size()),
                    Component.literal(String.join(", ", result.team()))));
        }

        // Titled with the name of the item alone, so the client shows its own tooltip on hover.
        for (ItemStack stack : result.loot().items()) {
            builder.entry(row(stack.copyWithCount(1), stack.getHoverName(),
                    Messages.get(player, "result.reward_count", "count", stack.getCount())));
        }
        if (result.loot().experience() > 0) {
            builder.entry(row(new ItemStack(Items.EXPERIENCE_BOTTLE),
                    Messages.get(player, "result.experience", "count", result.loot().experience()),
                    Messages.get(player, "result.reward")));
        }
        return builder;
    }

    private static PanelSpec.Builder lost(ServerPlayer player, String title, String dungeon, String time, Component reason) {
        return PanelSpec.builder(Messages.get(player, title))
                .subtitle(Messages.get(player, "result.after", "dungeon", dungeon, "time", time))
                .empty(reason);
    }

    private static PanelEntry row(ItemStack icon, Component title, Component line) {
        return PanelEntry.of(0, icon, title, List.of(line));
    }

    private void addReplay(PanelSpec.Builder builder, ServerPlayer player) {
        DungeonConfig config = ConfigManager.getInstance().getDungeon(result.dungeon().id);
        if (config == null || !config.enabled) return;
        DungeonOffer offer = DungeonOffer.of(config, player);
        Component label = Messages.get(player,
                offer.gate() == DungeonOffer.Gate.RECRUITING ? "result.join" : "result.replay");
        builder.button(new PanelButton(REPLAY, label, ItemStack.EMPTY, List.of(offer.state()),
                PanelButtonStyle.PRIMARY, offer.clickable()));
        if (!offer.clickable()) builder.button(PanelButton.of(WAIT, offer.state(), PanelButtonStyle.STATUS));
    }

    @Override
    public void onButton(ServerPlayer player, int ref, int button, Runnable refresh) {
        if (ref != REPLAY) return;
        if (DungeonOffer.take(result.dungeon().id, player)) {
            PanelService.close(player);
        } else {
            refresh.run();
        }
    }
}
