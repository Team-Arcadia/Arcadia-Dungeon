package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.core.quest.QuestLog;
import com.arcadia.dungeon.net.AdminAction;
import com.arcadia.dungeon.net.AdminState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Section Joueurs : joueurs en ligne puis journaux gardés à gauche ; journal du joueur choisi à droite (quêtes du jour
 * et permanentes, état et avancée) et réinitialisation de sa progression, au second clic.
 */
public final class AdminPlayersView extends AdminView {

    private static final int PAD = 6;
    private static final int ROW = 13;

    private final AdminList list = new AdminList();
    private final Map<String, Component> titles = new HashMap<>();
    private AdminState prepared;
    private boolean armed;
    private int leftW;

    AdminPlayersView(AdminPage page) {
        super(page);
    }

    /** Montre le journal d'un joueur (clic, auto-test). */
    public void view(String playerId) {
        armed = false;
        AdminPage.send(AdminAction.on(AdminAction.VIEW_PLAYER, playerId));
    }

    private void prepare(AdminState state) {
        prepared = state;
        List<AdminList.Row> rows = new ArrayList<>();
        int index = -1;
        for (int i = 0; i < state.players().size(); i++) {
            AdminState.PlayerRef player = state.players().get(i);
            rows.add(new AdminList.Row(Component.literal(player.name()), null, Theme.COPPER));
            if (player.id().equals(state.player().id())) {
                index = i;
            }
        }
        list.set(rows);
        list.select(index);
        titles.clear();
        for (AdminState.Quest quest : state.quests()) {
            AdminQuestDraft read = AdminQuestDraft.of(quest);
            if (read != null) {
                titles.put(quest.id(), Component.translatable(read.title));
            }
        }
    }

    @Override
    void init(AdminState state) {
        if (state != prepared) {
            prepare(state);
        }
        leftW = Math.max(130, Math.min(170, w / 4));
        AdminState.PlayerView player = state.player();
        if (player.id().isEmpty()) {
            return;
        }
        int rx = x + leftW + 6;
        page.screen().add(new UiButton(rx + PAD, y + h - PAD - 16, 170, 16, Component.translatable(armed
                ? "arcadia_dungeon.admin.confirm" : "arcadia_dungeon.admin.reset_player"), () -> {
            if (armed) {
                armed = false;
                AdminPage.send(AdminAction.on(AdminAction.RESET_PLAYER, player.id()));
            } else {
                armed = true;
                page.screen().relayout();
            }
        }).accent(Theme.DANGER).selected(armed)
                .tooltipText(Component.translatable("arcadia_dungeon.admin.reset_player_tip")));
    }

    @Override
    void render(GuiGraphics g, AdminState state, int mouseX, int mouseY) {
        Font font = font();
        Draw.glass(g, x, y, leftW, h);
        g.drawString(font, Component.translatable("arcadia_dungeon.admin.players", state.players().size()), x + PAD,
                y + 6, Theme.WARM, false);
        list.render(g, font, x + 3, y + 20, leftW - 10, h - 26, mouseX, mouseY);
        int rx = x + leftW + 6;
        int rw = w - leftW - 6;
        Draw.glass(g, rx, y, rw, h);
        AdminState.PlayerView player = state.player();
        if (player.id().isEmpty()) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.admin.pick_player"), rx + rw / 2,
                    y + h / 2 - 4, rw, Theme.TEXT_FAINT);
            return;
        }
        g.drawString(font, Component.literal(player.name()), rx + PAD, y + 6, Theme.WARM, false);
        Draw.right(g, font, Component.translatable(player.accepted() ? "arcadia_dungeon.admin.accepted"
                : "arcadia_dungeon.admin.not_accepted"), rx + rw - PAD, y + 6, Theme.TEXT_FAINT);
        Draw.hairline(g, rx + PAD, y + 17, rw - PAD * 2, Theme.COPPER_DIM);
        int ry = y + 22;
        int bottom = y + h - PAD - 20;
        if (player.quests().isEmpty()) {
            Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.no_journal"), rx + PAD, ry, rw - PAD * 2,
                    Theme.TEXT_FAINT);
        }
        boolean dailyHeader = false;
        boolean permanentHeader = false;
        for (AdminState.Progress quest : player.quests()) {
            if (ry + ROW > bottom) {
                break;
            }
            if (quest.daily() && !dailyHeader || !quest.daily() && !permanentHeader) {
                dailyHeader |= quest.daily();
                permanentHeader |= !quest.daily();
                g.drawString(font, Component.translatable(quest.daily() ? "arcadia_dungeon.hub.quests.daily"
                        : "arcadia_dungeon.hub.quests.permanent"), rx + PAD, ry + 2, Theme.COPPER, false);
                ry += ROW;
            }
            QuestLog.Status status = QuestLog.Status.values()[quest.status()];
            int color = switch (status) {
                case READY -> Theme.HEAL;
                case CLAIMED -> Theme.TEXT_FAINT;
                case OFFERED -> Theme.TEXT_DIM;
                case ACTIVE -> Theme.TEXT;
            };
            Component title = titles.getOrDefault(quest.quest(), Component.literal(quest.quest()));
            int barW = 70;
            int textW = rw - PAD * 3 - barW - 90;
            Draw.line(g, font, title, rx + PAD + 6, ry + 2, textW, color);
            int bx = rx + rw - PAD - barW - 86;
            Draw.gauge(g, bx, ry + 4, barW, 4, quest.progress() / (float) quest.goal(), color);
            Draw.line(g, font, Component.literal(quest.progress() + "/" + quest.goal()), bx + barW + 4, ry + 2, 34,
                    Theme.TEXT_DIM);
            Draw.right(g, font, Component.translatable("arcadia_dungeon.quest.status."
                    + status.name().toLowerCase(Locale.ROOT)), rx + rw - PAD, ry + 2, color);
            ry += ROW;
        }
    }

    @Override
    boolean mouseClicked(double mouseX, double mouseY) {
        AdminState state = prepared;
        int index = list.click(mouseX, mouseY);
        if (state != null && index >= 0 && index < state.players().size()) {
            view(state.players().get(index).id());
            return true;
        }
        return false;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return list.scroll(mouseX, mouseY, amount);
    }
}
