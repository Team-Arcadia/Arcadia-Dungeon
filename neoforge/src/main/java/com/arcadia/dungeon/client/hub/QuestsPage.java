package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.quest.QuestLog;
import com.arcadia.dungeon.net.HubState;
import com.arcadia.dungeon.net.QuestAction;
import com.arcadia.dungeon.net.QuestState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Journal de quêtes : quêtes du jour (avec le temps avant leur renouvellement) et quêtes permanentes, chacune avec son
 * avancée, sa récompense et un bouton « Réclamer » une fois finie ; titres gagnés en pied, à porter d'un clic. Deux
 * colonnes, une seule sur écran étroit ; molette pour défiler. Les textes sont préparés à la réception du journal.
 */
final class QuestsPage extends HubPage {

    private static final int PAD = 5;
    private static final int HEADER = 14;
    private static final int FOOTER = 18;
    private static final int SECTION = 13;
    private static final int CLAIM_W = 62;
    private static final int CLAIM_H = 14;
    private static final int GAP = 4;

    private static final int MAX_ZONES = 80;
    private static final Component TITLE = Component.translatable("arcadia_dungeon.hub.quests.title");
    private static final Component CLAIM = Component.translatable("arcadia_dungeon.hub.quests.claim");
    private static final Component DAILY = Component.translatable("arcadia_dungeon.hub.quests.daily");
    private static final Component PERMANENT = Component.translatable("arcadia_dungeon.hub.quests.permanent");
    private static final Component TITLES = Component.translatable("arcadia_dungeon.hub.quests.titles");
    private static final Component NO_TITLE = Component.translatable("arcadia_dungeon.hub.quests.no_title");
    private static final Component TITLES_NONE = Component.translatable("arcadia_dungeon.hub.quests.titles_none");

    /** Une carte prête à dessiner ; sa hauteur est gardée pour la dernière largeur. */
    private static final class Card {
        final QuestState.Entry entry;
        final Component title;
        final Component description;
        final Component rewards;
        final Component status;
        final Component count;
        final int accent;
        int width = -1;
        int height;

        Card(QuestState.Entry entry, Component title, Component description, Component rewards, Component status,
             int accent) {
            this.entry = entry;
            this.title = title;
            this.description = description;
            this.rewards = rewards;
            this.status = status;
            this.accent = accent;
            this.count = Component.translatable("arcadia_dungeon.hub.quests.progress", entry.progress(), entry.goal());
        }

        QuestState.Entry entry() {
            return entry;
        }
    }

    private final List<Card> dailies = new ArrayList<>();
    private final List<Card> permanents = new ArrayList<>();
    private final List<Component> titles = new ArrayList<>();
    /** Zones cliquables du dernier rendu : x, y, w, h, action ; quête réclamée ou titre porté. */
    private final int[] zones = new int[MAX_ZONES * 5];
    private final String[] zoneValues = new String[MAX_ZONES];
    private int zoneCount;
    private Component reset = Component.empty();
    private Component readyText = Component.empty();
    private long resetShown = -1;
    private final Anim.Smooth leftSmooth = new Anim.Smooth(Theme.FAST);
    private final Anim.Smooth rightSmooth = new Anim.Smooth(Theme.FAST);
    private QuestState prepared;
    private long receivedAt;
    private boolean requested;
    private boolean narrow;
    private float leftScroll;
    private float rightScroll;
    private int leftMax;
    private int rightMax;
    private int splitX;
    /** Sous-section montrée : journal de quêtes ou codex des fragments (gardée pendant la session). */
    private static boolean codex;
    private static final int TOGGLE = -100;
    private static final Component CODEX = Component.translatable("arcadia_dungeon.codex.title");
    private final CodexView codexView = new CodexView();
    private int toggleEnd;

    QuestsPage(HubScreen screen) {
        super(screen);
    }

    @Override
    void init(HubState state) {
        if (!requested) {
            requested = true;
            HubScreen.send(QuestAction.request());
        }
        narrow = w < 360;
        splitX = narrow ? x + w : x + w / 2;
        QuestState quests = ClientState.INSTANCE.quests();
        if (quests != null && quests != prepared) {
            prepare(quests);
        }
    }

    @Override
    void closed() {
        requested = false;
    }

    private void prepare(QuestState quests) {
        prepared = quests;
        receivedAt = System.currentTimeMillis();
        dailies.clear();
        permanents.clear();
        for (QuestState.Entry entry : quests.quests()) {
            (entry.daily() ? dailies : permanents).add(card(entry));
        }
        readyText = Component.translatable("arcadia_dungeon.hub.quests.ready", quests.readyCount());
        resetShown = -1;
        titles.clear();
        for (String title : quests.titles()) {
            titles.add(Component.translatable(title));
        }
    }

    private static Card card(QuestState.Entry entry) {
        QuestLog.Status status = entry.state();
        int accent = switch (status) {
            case READY -> Theme.HEAL;
            case CLAIMED -> Theme.TEXT_FAINT;
            case OFFERED -> Theme.COPPER_DIM;
            case ACTIVE -> entry.daily() ? Theme.COPPER : Theme.WARM;
        };
        MutableComponent rewards = Component.empty();
        if (entry.coins() > 0) {
            rewards.append(Component.translatable("arcadia_dungeon.quest.reward.coins", entry.coins()));
        }
        if (entry.xp() > 0) {
            separate(rewards).append(Component.translatable("arcadia_dungeon.quest.reward.xp", entry.xp()));
        }
        for (QuestState.Item item : entry.items()) {
            ResourceLocation id = ResourceLocation.tryParse(item.item());
            Component name = id != null && BuiltInRegistries.ITEM.containsKey(id)
                    ? BuiltInRegistries.ITEM.get(id).getDescription() : Component.literal(item.item());
            separate(rewards).append(Component.translatable("arcadia_dungeon.quest.reward.item", name, item.count()));
        }
        if (!entry.rewardTitle().isEmpty()) {
            separate(rewards).append(Component.translatable("arcadia_dungeon.quest.reward.title",
                    Component.translatable(entry.rewardTitle())));
        }
        return new Card(entry, Component.translatable(entry.titleKey()),
                Component.translatable(entry.descriptionKey(), entry.goal()), rewards,
                Component.translatable("arcadia_dungeon.quest.status." + status.name().toLowerCase(java.util.Locale.ROOT)),
                accent);
    }

    private static MutableComponent separate(MutableComponent rewards) {
        return rewards.getSiblings().isEmpty() ? rewards : rewards.append("  ·  ");
    }

    // ---------------------------------------------------------------- dessin

    @Override
    void render(GuiGraphics g, HubState state, int mouseX, int mouseY, float partialTick) {
        Font font = font();
        QuestState quests = ClientState.INSTANCE.quests();
        zoneCount = 0;
        if (codex) {
            renderToggle(g, font, mouseX, mouseY);
            Draw.hairline(g, x, y + HEADER - 1, w, Theme.COPPER_DIM);
            codexView.render(g, font, x, y + HEADER + 4, w, h - HEADER - 4, mouseX, mouseY);
            return;
        }
        if (quests == null) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.loading"), x + w / 2, y + h / 2 - 4, w,
                    Theme.TEXT_DIM);
            return;
        }
        if (quests != prepared) {
            prepare(quests);
        }
        renderToggle(g, font, mouseX, mouseY);
        renderHeader(g, font, quests);
        int top = y + HEADER + 4;
        int bottom = y + h - FOOTER - 4;
        if (narrow) {
            g.enableScissor(x, top, x + w, bottom);
            int offset = Math.round(leftSmooth.update(leftScroll));
            int used = section(g, font, dailies, true, quests, x, top - offset, w, top, bottom, mouseX, mouseY);
            used += section(g, font, permanents, false, quests, x, top - offset + used + 6, w, top, bottom, mouseX,
                    mouseY) + 6;
            g.disableScissor();
            leftMax = Math.max(0, used - (bottom - top));
        } else {
            int lw = splitX - x - GAP;
            g.enableScissor(x, top, splitX - GAP, bottom);
            int used = section(g, font, dailies, true, quests, x, top - Math.round(leftSmooth.update(leftScroll)), lw,
                    top, bottom, mouseX, mouseY);
            g.disableScissor();
            leftMax = Math.max(0, used - (bottom - top));
            int rx = splitX + GAP;
            int rw = x + w - rx;
            g.enableScissor(rx, top, x + w, bottom);
            used = section(g, font, permanents, false, quests, rx, top - Math.round(rightSmooth.update(rightScroll)),
                    rw, top, bottom, mouseX, mouseY);
            g.disableScissor();
            rightMax = Math.max(0, used - (bottom - top));
        }
        leftScroll = Math.min(leftScroll, leftMax);
        rightScroll = Math.min(rightScroll, rightMax);
        renderTitles(g, font, quests, y + h - FOOTER, mouseX, mouseY);
    }

    private void renderHeader(GuiGraphics g, Font font, QuestState quests) {
        long left = Math.max(0, quests.resetSeconds() - (System.currentTimeMillis() - receivedAt) / 1000) / 60;
        if (left != resetShown) {
            resetShown = left;
            reset = Component.translatable("arcadia_dungeon.hub.quests.reset", left / 60, left % 60);
        }
        Draw.right(g, font, reset, x + w, y + 2, Theme.TEXT_DIM);
        if (quests.readyCount() > 0) {
            int tx = toggleEnd + 6;
            Draw.diamond(g, tx + 3, y + 5, 3, Theme.HEAL, true);
            Draw.line(g, font, readyText, tx + 10, y + 2, x + w - font.width(reset) - tx - 20, Theme.HEAL);
        }
        Draw.hairline(g, x, y + HEADER - 1, w, Theme.COPPER_DIM);
    }

    /** Deux onglets légers en tête : journal de quêtes, codex des fragments. */
    private void renderToggle(GuiGraphics g, Font font, int mouseX, int mouseY) {
        int cx = toggle(g, font, TITLE, "journal", !codex, x, mouseX, mouseY);
        toggleEnd = toggle(g, font, CODEX, "codex", codex, cx, mouseX, mouseY);
    }

    private int toggle(GuiGraphics g, Font font, Component text, String value, boolean selected, int cx, int mouseX,
                       int mouseY) {
        int cw = font.width(text) + 12;
        int cy = y - 1;
        boolean hover = mouseX >= cx && mouseX < cx + cw && mouseY >= cy && mouseY < cy + 13;
        if (selected) {
            g.fill(cx, cy + 12, cx + cw, cy + 13, Theme.WARM);
        }
        g.drawString(font, text, cx + 6, cy + 3, selected ? Theme.WARM : hover ? Theme.TEXT : Theme.TEXT_DIM, false);
        if (!selected) {
            zone(cx, cy, cw, 13, TOGGLE, value);
        }
        return cx + cw + 2;
    }

    /** @return hauteur occupée */
    private int section(GuiGraphics g, Font font, List<Card> cards, boolean daily, QuestState quests, int sx, int sy,
                        int sw, int clipTop, int clipBottom, int mouseX, int mouseY) {
        int start = sy;
        Draw.diamond(g, sx + 3, sy + 4, 3, daily ? Theme.COPPER : Theme.WARM, true);
        g.drawString(font, daily ? DAILY : PERMANENT, sx + 10, sy, Theme.TEXT, false);
        sy += SECTION;
        boolean offered = daily && !cards.isEmpty() && cards.get(0).entry().state() == QuestLog.Status.OFFERED;
        if (cards.isEmpty() || offered) {
            Component hint = Component.translatable(cards.isEmpty() ? (daily ? "arcadia_dungeon.hub.quests.no_daily"
                    : "arcadia_dungeon.hub.quests.no_permanent") : "arcadia_dungeon.hub.quests.offered");
            sy = Draw.wrapped(g, font, hint, sx + 2, sy, sw - 4, Theme.TEXT_DIM, clipBottom + 200) + 4;
        }
        for (Card card : cards) {
            sy += card(g, font, card, sx, sy, sw, clipTop, clipBottom, mouseX, mouseY) + GAP;
        }
        return sy - start;
    }

    private static int cardHeight(Font font, Card card, int cw) {
        if (card.width != cw) {
            int lines = Math.min(2, font.split(card.description, Math.max(10, cw - PAD * 2 - 3)).size());
            card.width = cw;
            card.height = PAD + 11 + lines * Theme.LINE + 2 + 7 + 4 + CLAIM_H + PAD;
        }
        return card.height;
    }

    private int card(GuiGraphics g, Font font, Card card, int cx, int cy, int cw, int clipTop, int clipBottom,
                     int mouseX, int mouseY) {
        int ch = cardHeight(font, card, cw);
        if (cy > clipBottom || cy + ch < clipTop) {
            return ch;
        }
        QuestState.Entry entry = card.entry();
        boolean claimed = entry.state() == QuestLog.Status.CLAIMED;
        boolean ready = entry.state() == QuestLog.Status.READY;
        Draw.glass(g, cx, cy, cw, ch, claimed ? Theme.GLASS : Theme.GLASS_HI,
                Theme.alpha(card.accent, ready ? 0.9f : 0.45f));
        if (ready) {
            float pulse = 0.12f + 0.08f * (float) Math.sin(System.currentTimeMillis() / 300.0);
            g.fillGradient(cx + 1, cy + 1, cx + cw - 1, cy + ch - 1, Theme.alpha(Theme.HEAL, pulse), 0);
        }
        g.fill(cx + 1, cy + 1, cx + 3, cy + ch - 1, Theme.alpha(card.accent, claimed ? 0.4f : 0.9f));
        int ix = cx + PAD + 2;
        int iw = cw - PAD * 2 - 3;
        int iy = cy + PAD;
        int statusW = font.width(card.status) + 8;
        g.fill(cx + cw - PAD - statusW, iy - 1, cx + cw - PAD, iy + 10, Theme.alpha(card.accent, 0.16f));
        Draw.centered(g, font, card.status, cx + cw - PAD - statusW / 2, iy + 1, statusW, card.accent);
        Draw.lineShadow(g, font, card.title, ix, iy + 1, iw - statusW - 6, claimed ? Theme.TEXT_DIM : Theme.TEXT);
        iy += 11;
        iy = Draw.wrapped(g, font, card.description, ix, iy, iw, claimed ? Theme.TEXT_FAINT : Theme.TEXT_DIM,
                iy + Theme.LINE * 2) + 2;
        Component count = card.count;
        int countW = font.width(count);
        Draw.gauge(g, ix, iy + 1, iw - countW - 6, 5, entry.progress() / (float) entry.goal(),
                ready || claimed ? Theme.HEAL : card.accent);
        Draw.right(g, font, count, ix + iw, iy, ready ? Theme.HEAL : Theme.TEXT_DIM);
        iy += 7 + 4;
        int rewardW = ready ? iw - CLAIM_W - 6 : iw;
        Draw.diamond(g, ix + 2, iy + 6, 2, Theme.COPPER, true);
        Draw.line(g, font, card.rewards, ix + 8, iy + 3, rewardW - 8, claimed ? Theme.TEXT_FAINT : Theme.WARM);
        if (ready) {
            int bx = ix + iw - CLAIM_W;
            boolean hover = mouseX >= bx && mouseX < bx + CLAIM_W && mouseY >= iy && mouseY < iy + CLAIM_H
                    && mouseY >= clipTop && mouseY < clipBottom;
            Draw.glass(g, bx, iy, CLAIM_W, CLAIM_H, Theme.alpha(Theme.HEAL, hover ? 0.4f : 0.22f),
                    Theme.alpha(Theme.HEAL, 0.9f));
            Draw.centered(g, font, CLAIM, bx + CLAIM_W / 2,
                    iy + 3, CLAIM_W - 4, hover ? Theme.TEXT : Theme.HEAL);
            if (iy >= clipTop && iy + CLAIM_H <= clipBottom) {
                zone(bx, iy, CLAIM_W, CLAIM_H, QuestAction.CLAIM, entry.id());
            }
        }
        return ch;
    }

    private void renderTitles(GuiGraphics g, Font font, QuestState quests, int ty, int mouseX, int mouseY) {
        Draw.hairline(g, x, ty - 2, w, Theme.COPPER_FAINT);
        g.drawString(font, TITLES, x, ty + 4, Theme.TEXT_DIM, false);
        int cx = x + font.width(TITLES) + 6;
        cx = chip(g, font, NO_TITLE, "", quests.activeTitle().isEmpty(), cx, ty, mouseX, mouseY);
        if (titles.isEmpty()) {
            Draw.line(g, font, TITLES_NONE, cx + 2, ty + 4,
                    x + w - cx - 2, Theme.TEXT_FAINT);
            return;
        }
        for (int i = 0; i < titles.size() && cx < x + w - 20; i++) {
            String id = quests.titles().get(i);
            cx = chip(g, font, titles.get(i), id, id.equals(quests.activeTitle()), cx, ty, mouseX, mouseY);
        }
    }

    private int chip(GuiGraphics g, Font font, Component text, String value, boolean selected, int cx, int cy,
                     int mouseX, int mouseY) {
        int cw = Math.min(font.width(text) + 10, x + w - cx);
        boolean hover = mouseX >= cx && mouseX < cx + cw && mouseY >= cy && mouseY < cy + 15;
        int color = selected ? Theme.WARM : Theme.COPPER;
        Draw.glass(g, cx, cy, cw, 15, Theme.alpha(color, selected ? 0.25f : hover ? 0.15f : 0.06f),
                Theme.alpha(color, selected ? 0.9f : 0.5f));
        Draw.centered(g, font, text, cx + cw / 2, cy + 4, cw - 4, selected ? Theme.WARM : Theme.TEXT_DIM);
        if (!selected) {
            zone(cx, cy, cw, 15, QuestAction.TITLE, value);
        }
        return cx + cw + 4;
    }

    private void zone(int zx, int zy, int zw, int zh, int action, String value) {
        if (zoneCount >= MAX_ZONES) {
            return;
        }
        int at = zoneCount * 5;
        zones[at] = zx;
        zones[at + 1] = zy;
        zones[at + 2] = zw;
        zones[at + 3] = zh;
        zones[at + 4] = action;
        zoneValues[zoneCount++] = value;
    }

    // ---------------------------------------------------------------- entrées

    boolean mouseClicked(double mx, double my) {
        if (codex && codexView.mouseClicked(mx, my)) {
            return true;
        }
        for (int i = 0; i < zoneCount; i++) {
            int at = i * 5;
            if (mx >= zones[at] && mx < zones[at] + zones[at + 2] && my >= zones[at + 1]
                    && my < zones[at + 1] + zones[at + 3]) {
                if (zones[at + 4] == TOGGLE) {
                    codex = "codex".equals(zoneValues[i]);
                    UiSounds.page();
                    return true;
                }
                HubScreen.send(new QuestAction(zones[at + 4], zoneValues[i]));
                UiSounds.click(zones[at + 4] == QuestAction.CLAIM ? 1.2f : 1.0f);
                return true;
            }
        }
        return false;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (codex) {
            return codexView.mouseScrolled(amount);
        }
        boolean left = narrow || mouseX < splitX;
        if (left && leftMax > 0) {
            leftScroll = (float) Math.max(0, Math.min(leftMax, leftScroll - amount * 16));
            return true;
        }
        if (!left && rightMax > 0) {
            rightScroll = (float) Math.max(0, Math.min(rightMax, rightScroll - amount * 16));
            return true;
        }
        return false;
    }
}
