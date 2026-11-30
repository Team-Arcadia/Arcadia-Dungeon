package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.quest.QuestBoard;
import com.arcadia.dungeon.core.quest.QuestParser;
import com.arcadia.dungeon.net.AdminAction;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.Wire;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Section Quêtes : liste à gauche (titre, genre, source), réglages du renouvellement dessous (heure, nombre de quêtes
 * du jour, renouvellement forcé) ; fiche de la quête choisie à droite, champ par champ, enregistrée, supprimée ou
 * rendue au datapack. Les actions qui effacent demandent un second clic.
 */
public final class AdminQuestsView extends AdminView {

    private static final int PAD = 6;
    private static final int STEP = 19;
    private static final int LABEL = 62;

    private final AdminList list = new AdminList();
    private final List<AdminState.Quest> shownQuests = new ArrayList<>();
    private AdminState prepared;
    private AdminQuestDraft draft = new AdminQuestDraft();
    private String selected = "";
    private String confirm = "";
    private int leftW;
    private int formX;
    private int formW;
    private int formBottom;

    AdminQuestsView(AdminPage page) {
        super(page);
    }

    public AdminQuestDraft draft() {
        return draft;
    }

    /** Choisit une quête de la liste (clic, auto-test). */
    public void select(String id) {
        for (int i = 0; i < shownQuests.size(); i++) {
            AdminState.Quest quest = shownQuests.get(i);
            if (quest.id().equals(id)) {
                AdminQuestDraft read = AdminQuestDraft.of(quest);
                if (read != null) {
                    draft = read;
                    selected = id;
                    confirm = "";
                    list.select(i);
                    list.reveal();
                    page.screen().relayout();
                }
                return;
            }
        }
    }

    /** Fiche vide pour une nouvelle quête. */
    public void create() {
        draft = new AdminQuestDraft();
        selected = "";
        confirm = "";
        list.select(-1);
        page.screen().relayout();
    }

    /** Fiche modifiée hors des champs (auto-test) : widgets refaits. */
    public void refresh() {
        page.screen().relayout();
    }

    public void save() {
        AdminPage.send(new AdminAction(AdminAction.SAVE_QUEST, clip(draft.fullId()), "", 0, draft.json()));
        selected = draft.fullId();
    }

    private static String clip(String text) {
        return text.length() > Wire.MAX_TEXT ? text.substring(0, Wire.MAX_TEXT) : text;
    }

    private void prepare(AdminState state) {
        prepared = state;
        shownQuests.clear();
        shownQuests.addAll(state.quests());
        List<AdminList.Row> rows = new ArrayList<>();
        int index = -1;
        for (int i = 0; i < shownQuests.size(); i++) {
            AdminState.Quest quest = shownQuests.get(i);
            AdminQuestDraft read = AdminQuestDraft.of(quest);
            Component label = read == null ? Component.literal(quest.id()) : Component.translatable(read.title);
            boolean daily = read != null && read.daily;
            int accent = quest.source() == AdminState.REMOVED ? Theme.TEXT_FAINT : daily ? Theme.COPPER : Theme.WARM;
            rows.add(new AdminList.Row(label, Component.translatable("arcadia_dungeon.admin.source."
                    + source(quest.source())), accent));
            if (quest.id().equals(selected)) {
                index = i;
                // Enregistrée : la fiche reprend la version du serveur.
                if (state.answer() == AdminState.SAVED && read != null) {
                    draft = read;
                }
            }
        }
        if (index < 0 && !selected.isEmpty() && state.answer() == AdminState.SAVED) {
            draft = new AdminQuestDraft();
            selected = "";
        }
        list.set(rows);
        list.select(index);
        list.reveal();
    }

    private static String source(int source) {
        return switch (source) {
            case AdminState.WORLD -> "world";
            case AdminState.OVERRIDDEN -> "overridden";
            case AdminState.REMOVED -> "removed";
            default -> "datapack";
        };
    }

    @Override
    void init(AdminState state) {
        if (state != prepared) {
            prepare(state);
        }
        leftW = Math.max(150, Math.min(190, w * 3 / 10));
        formX = x + leftW + 6;
        formW = w - leftW - 6;
        HubScreen screen = page.screen();
        screen.add(new UiButton(x + leftW - 62, y + 3, 58, 13, Component.translatable("arcadia_dungeon.admin.new"),
                this::create).accent(Theme.HEAL));
        initSettings(state.settings());
        initForm();
    }

    private void initSettings(AdminState.Settings settings) {
        HubScreen screen = page.screen();
        int bx = x + leftW - PAD - 30;
        int hy = y + h - 58;
        screen.add(new UiButton(bx, hy, 14, 14, Component.literal("-"), () -> AdminPage.send(
                AdminAction.number(AdminAction.RESET_HOUR, (settings.resetHour() + 23) % 24))));
        screen.add(new UiButton(bx + 16, hy, 14, 14, Component.literal("+"), () -> AdminPage.send(
                AdminAction.number(AdminAction.RESET_HOUR, (settings.resetHour() + 1) % 24))));
        int cy = hy + 18;
        screen.add(new UiButton(bx, cy, 14, 14, Component.literal("-"), () -> AdminPage.send(
                AdminAction.number(AdminAction.DAILY_COUNT, Math.max(1, settings.dailyCount() - 1))))
                .enabled(settings.dailyCount() > 1));
        screen.add(new UiButton(bx + 16, cy, 14, 14, Component.literal("+"), () -> AdminPage.send(
                AdminAction.number(AdminAction.DAILY_COUNT, Math.min(QuestBoard.MAX_DAILY, settings.dailyCount() + 1))))
                .enabled(settings.dailyCount() < QuestBoard.MAX_DAILY));
        boolean armed = confirm.equals("#renew");
        screen.add(new UiButton(x + PAD, cy + 18, leftW - PAD * 2, 15, Component.translatable(armed
                ? "arcadia_dungeon.admin.confirm" : "arcadia_dungeon.admin.renew"), () -> {
            if (confirm.equals("#renew")) {
                confirm = "";
                AdminPage.send(AdminAction.of(AdminAction.RENEW));
            } else {
                confirm = "#renew";
                page.screen().relayout();
            }
        }).accent(Theme.DANGER).selected(armed).tooltipText(Component.translatable("arcadia_dungeon.admin.renew_tip")));
    }

    private void initForm() {
        HubScreen screen = page.screen();
        int cw = (formW - PAD * 3) / 2;
        int c1 = formX + PAD;
        int c2 = c1 + cw + PAD;
        int full = formW - PAD * 2 - LABEL;
        int ry = y + 20;
        AdminQuestDraft d = draft;
        if (d.isNew()) {
            box(c1 + LABEL, ry, cw - LABEL, d.id, 64, Component.translatable("arcadia_dungeon.admin.id_hint"),
                    v -> d.id = v);
        }
        screen.add(new UiButton(c2 + LABEL, ry, cw - LABEL, 16, Component.translatable(d.daily
                ? "arcadia_dungeon.admin.kind.daily" : "arcadia_dungeon.admin.kind.permanent"), () -> {
            d.daily = !d.daily;
            screen.relayout();
        }).accent(d.daily ? Theme.COPPER : Theme.WARM));
        ry += STEP;
        screen.add(new UiButton(c1 + LABEL, ry, cw - LABEL, 16, Component.translatable("arcadia_dungeon.admin.type."
                + d.type()), () -> {
            d.type = (d.type + 1) % AdminQuestDraft.TYPES.length;
            screen.relayout();
        }));
        if (d.daily) {
            box(c2 + LABEL, ry, cw - LABEL, d.weight, 5, Component.literal("1-1000"), v -> d.weight = v);
        }
        ry += STEP;
        if (d.type().equals("loot")) {
            screen.add(new UiButton(c1 + LABEL, ry, cw - LABEL, 16, Component.translatable(
                    "arcadia_dungeon.gear.rarity." + d.rarity.id()), () -> {
                d.rarity = Rarity.values()[(d.rarity.ordinal() + 1) % Rarity.values().length];
                screen.relayout();
            }));
        } else {
            box(c1 + LABEL, ry, cw - LABEL, d.target, Wire.MAX_TEXT, Component.translatable(
                    "arcadia_dungeon.admin.target_hint." + d.type()), v -> d.target = v);
        }
        box(c2 + LABEL, ry, cw - LABEL, d.count, 6, Component.literal("1-10000"), v -> d.count = v);
        ry += STEP;
        if (d.type().equals("dungeon")) {
            screen.add(new UiButton(c1 + LABEL, ry, cw - LABEL, 16, Component.translatable(d.noDeath
                    ? "arcadia_dungeon.admin.yes" : "arcadia_dungeon.admin.no"), () -> {
                d.noDeath = !d.noDeath;
                screen.relayout();
            }).selected(d.noDeath));
            box(c2 + LABEL, ry, cw - LABEL, d.maxMinutes, 4, Component.literal("0-240"), v -> d.maxMinutes = v);
            ry += STEP;
            box(c1 + LABEL, ry, cw - LABEL, d.minPlayers, 2, Component.literal("1-8"), v -> d.minPlayers = v);
            ry += STEP;
        }
        box(c1 + LABEL, ry, cw - LABEL, d.coins, 6, Component.literal("0-100000"), v -> d.coins = v);
        box(c2 + LABEL, ry, cw - LABEL, d.xp, 6, Component.literal("0-100000"), v -> d.xp = v);
        ry += STEP;
        box(c1 + LABEL, ry, full, d.items, 200, Component.translatable("arcadia_dungeon.admin.items_hint"),
                v -> d.items = v);
        ry += STEP;
        box(c1 + LABEL, ry, full, d.rewardTitle, QuestParser.MAX_TITLE, Component.translatable(
                "arcadia_dungeon.admin.optional"), v -> d.rewardTitle = v);
        ry += STEP;
        box(c1 + LABEL, ry, full, d.title, QuestParser.MAX_TITLE, Component.translatable(
                "arcadia_dungeon.admin.text_hint"), v -> d.title = v);
        ry += STEP;
        box(c1 + LABEL, ry, full, d.description, QuestParser.MAX_DESCRIPTION, Component.translatable(
                "arcadia_dungeon.admin.description_hint"), v -> d.description = v);
        ry += STEP;
        formBottom = ry;
        int by = y + h - PAD - 16;
        screen.add(new UiButton(c1, by, 110, 16, Component.translatable("arcadia_dungeon.admin.save"), this::save)
                .style(UiButton.Style.PRIMARY).enabled(d.source != AdminState.REMOVED));
        if (!d.isNew()) {
            boolean pack = d.source != AdminState.WORLD;
            if (d.source != AdminState.REMOVED) {
                boolean armed = confirm.equals(d.id);
                screen.add(new UiButton(c1 + 116, by, 110, 16, Component.translatable(armed
                        ? "arcadia_dungeon.admin.confirm" : "arcadia_dungeon.admin.delete"), () -> {
                    if (confirm.equals(d.id)) {
                        confirm = "";
                        AdminPage.send(AdminAction.on(AdminAction.DELETE_QUEST, d.id));
                    } else {
                        confirm = d.id;
                        screen.relayout();
                    }
                }).accent(Theme.DANGER).selected(armed).tooltipText(Component.translatable(pack
                        ? "arcadia_dungeon.admin.delete_pack_tip" : "arcadia_dungeon.admin.delete_tip")));
            }
            if (d.source == AdminState.OVERRIDDEN || d.source == AdminState.REMOVED) {
                screen.add(new UiButton(c1 + 232, by, 120, 16, Component.translatable("arcadia_dungeon.admin.restore"),
                        () -> AdminPage.send(AdminAction.on(AdminAction.RESTORE_QUEST, d.id))).accent(Theme.HEAL));
            }
        }
    }

    @Override
    void render(GuiGraphics g, AdminState state, int mouseX, int mouseY) {
        Font font = font();
        Draw.glass(g, x, y, leftW, h);
        g.drawString(font, Component.translatable("arcadia_dungeon.admin.quests", shownQuests.size()), x + PAD, y + 6,
                Theme.WARM, false);
        int listTop = y + 20;
        int listBottom = y + h - 64;
        list.render(g, font, x + 3, listTop, leftW - 10, listBottom - listTop, mouseX, mouseY);
        Draw.hairline(g, x + PAD, listBottom + 2, leftW - PAD * 2, Theme.COPPER_DIM);
        AdminState.Settings s = state.settings();
        int labelW = leftW - PAD * 2 - 34;
        Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.reset_hour", s.resetHour()), x + PAD,
                y + h - 55, labelW, s.resetChosen() ? Theme.TEXT : Theme.TEXT_DIM);
        Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.daily_count", s.dailyCount()), x + PAD,
                y + h - 37, labelW, s.dailyChosen() ? Theme.TEXT : Theme.TEXT_DIM);
        Draw.glass(g, formX, y, formW, h);
        AdminQuestDraft d = draft;
        Component head = d.isNew() ? Component.translatable("arcadia_dungeon.admin.new_quest")
                : Component.literal(d.id);
        g.drawString(font, head, formX + PAD, y + 6, Theme.WARM, false);
        if (!d.isNew()) {
            Draw.right(g, font, Component.translatable("arcadia_dungeon.admin.source." + source(d.source) + "_long"),
                    formX + formW - PAD, y + 6, Theme.TEXT_FAINT);
        }
        fields(g);
        renderLabels(g, d);
        Component preview = Component.translatable("arcadia_dungeon.admin.preview",
                Component.translatable(d.title.isBlank() ? "-" : d.title.trim()),
                Component.translatable(d.description.isBlank() ? "-" : d.description.trim(), d.count.trim()));
        Draw.line(g, font, preview, formX + PAD, formBottom + 2, formW - PAD * 2, Theme.TEXT_FAINT);
    }

    private void renderLabels(GuiGraphics g, AdminQuestDraft d) {
        int cw = (formW - PAD * 3) / 2;
        int c1 = formX + PAD;
        int c2 = c1 + cw + PAD;
        int ry = y + 20;
        label(g, Component.translatable("arcadia_dungeon.admin.field.id"), c1, ry, LABEL - 4);
        if (!d.isNew()) {
            Draw.line(g, font(), Component.literal(d.id.substring(d.id.indexOf(':') + 1)), c1 + LABEL + 3, ry + 4,
                    cw - LABEL - 3, Theme.TEXT);
        }
        label(g, Component.translatable("arcadia_dungeon.admin.field.kind"), c2, ry, LABEL - 4);
        ry += STEP;
        label(g, Component.translatable("arcadia_dungeon.admin.field.type"), c1, ry, LABEL - 4);
        label(g, Component.translatable("arcadia_dungeon.admin.field.weight"), c2, ry, LABEL - 4);
        if (!d.daily) {
            Draw.line(g, font(), Component.literal("-"), c2 + LABEL + 3, ry + 4, 20, Theme.TEXT_FAINT);
        }
        ry += STEP;
        label(g, Component.translatable(d.type().equals("loot") ? "arcadia_dungeon.admin.field.rarity"
                : "arcadia_dungeon.admin.field.target"), c1, ry, LABEL - 4);
        label(g, Component.translatable("arcadia_dungeon.admin.field.count"), c2, ry, LABEL - 4);
        ry += STEP;
        if (d.type().equals("dungeon")) {
            label(g, Component.translatable("arcadia_dungeon.admin.field.no_death"), c1, ry, LABEL - 4);
            label(g, Component.translatable("arcadia_dungeon.admin.field.max_minutes"), c2, ry, LABEL - 4);
            ry += STEP;
            label(g, Component.translatable("arcadia_dungeon.admin.field.min_players"), c1, ry, LABEL - 4);
            ry += STEP;
        }
        label(g, Component.translatable("arcadia_dungeon.admin.field.coins"), c1, ry, LABEL - 4);
        label(g, Component.translatable("arcadia_dungeon.admin.field.xp"), c2, ry, LABEL - 4);
        String[] rows = {"items", "reward_title", "title", "description"};
        for (String row : rows) {
            ry += STEP;
            label(g, Component.translatable("arcadia_dungeon.admin.field." + row.toLowerCase(Locale.ROOT)), c1, ry,
                    LABEL - 4);
        }
    }

    @Override
    boolean mouseClicked(double mouseX, double mouseY) {
        int index = list.click(mouseX, mouseY);
        if (index >= 0 && index < shownQuests.size()) {
            select(shownQuests.get(index).id());
            return true;
        }
        return false;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return list.scroll(mouseX, mouseY, amount);
    }
}
