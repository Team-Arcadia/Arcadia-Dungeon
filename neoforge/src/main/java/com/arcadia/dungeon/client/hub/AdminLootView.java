package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableJson;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.LootAdminAction;
import com.arcadia.dungeon.net.LootAdminState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Section Butin : tables de butin des coffres à gauche (source : pack, monde, modifiée, retirée), à droite la table
 * choisie en trois onglets : Table (pièces du donjon, objets du marqueur, tirages, raretés, rouages et expérience par
 * allure), Entrées ({@link AdminLootEntries}) et Simulateur ({@link AdminLootSim}). Nouvelle, Dupliquer, Enregistrer,
 * Supprimer (second clic), Rendre le datapack, Relire. Le serveur juge tout ; sa réponse s'affiche en haut à droite.
 */
public final class AdminLootView extends AdminView {

    public static final int TAB_TABLE = 0;
    public static final int TAB_ENTRIES = 1;
    public static final int TAB_SIM = 2;
    static final int PAD = 6;
    static final int LINE = 21;
    private static final String[] TABS = {"arcadia_dungeon.admin.loot.tab.table",
            "arcadia_dungeon.admin.loot.tab.entries", "arcadia_dungeon.admin.loot.tab.simulator"};

    /** Libellé peint au rendu (posé à la mise en page). */
    record Label(Component text, int x, int y, int w, int color) {}

    private final AdminList list = new AdminList();
    private final List<String> ids = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private final AdminLootEntries entries = new AdminLootEntries(this);
    private final AdminLootSim sim = new AdminLootSim(this);
    private LootAdminState prepared;
    private AdminLootDraft draft;
    private String selected = "";
    private int tab = TAB_TABLE;
    private boolean armed;
    private boolean requested;
    private Component answer = Component.empty();
    private int answerColor = Theme.TEXT_DIM;
    private long answerAt;
    private int leftW;
    private int rx;
    private int rw;

    AdminLootView(AdminPage page) {
        super(page);
    }

    static void send(LootAdminAction action) {
        HubScreen.send(action);
    }

    LootAdminState state() {
        return ClientState.INSTANCE.lootAdmin();
    }

    AdminLootDraft draft() {
        if (draft == null) {
            draft = AdminLootDraft.blank();
        }
        return draft;
    }

    AdminPage page() {
        return page;
    }

    void relayout() {
        page.screen().relayout();
    }

    void addLabel(Component text, int lx, int ly, int lw, int color) {
        labels.add(new Label(text, lx, ly, lw, color));
    }

    // ---------------------------------------------------------------- état reçu

    private void prepare(LootAdminState state) {
        boolean saved = prepared != null && state.answer() == LootAdminState.SAVED;
        prepared = state;
        noteAnswer(state);
        ids.clear();
        List<AdminList.Row> rows = new ArrayList<>();
        int index = -1;
        for (LootAdminState.TableRef ref : state.tables()) {
            ids.add(ref.id());
            String tag = switch (ref.source()) {
                case LootAdminState.WORLD -> "world";
                case LootAdminState.MODIFIED -> "modified";
                case LootAdminState.REMOVED -> "removed";
                default -> "pack";
            };
            int accent = switch (ref.source()) {
                case LootAdminState.WORLD -> Theme.HEAL;
                case LootAdminState.MODIFIED -> Theme.WARM;
                case LootAdminState.REMOVED -> Theme.DANGER;
                default -> Theme.COPPER;
            };
            rows.add(new AdminList.Row(Component.literal(shortId(ref.id())),
                    Component.translatable("arcadia_dungeon.admin.loot.source." + tag), accent));
            if (ref.id().equals(selected)) {
                index = rows.size() - 1;
            }
        }
        list.set(rows);
        if (index < 0 && draft == null && !ids.isEmpty()) {
            // Première ouverture : la table par défaut, ou la première.
            index = Math.max(0, ids.indexOf(ChestTable.DEFAULT_ID));
            selected = ids.get(index);
            load(selected);
        } else if (saved && index >= 0) {
            // Enregistré : le brouillon reprend la table telle que le serveur l'a relue.
            load(selected);
        }
        list.select(index);
        list.reveal();
    }

    private void noteAnswer(LootAdminState state) {
        if (state.answer() == LootAdminState.NONE) {
            return;
        }
        String key = switch (state.answer()) {
            case LootAdminState.SAVED -> "arcadia_dungeon.admin.answer.saved";
            case LootAdminState.SIMULATED -> "arcadia_dungeon.admin.loot.answer.simulated";
            case LootAdminState.LIMITED -> "arcadia_dungeon.admin.answer.limited";
            case LootAdminState.FAILED -> "arcadia_dungeon.admin.answer.failed";
            default -> "arcadia_dungeon.admin.answer.refused";
        };
        answer = state.message().isEmpty() ? Component.translatable(key)
                : Component.translatable(key).append(" : ").append(com.arcadia.dungeon.model.Problems.list(state.message()));
        boolean good = state.answer() == LootAdminState.SAVED || state.answer() == LootAdminState.SIMULATED;
        answerColor = good ? Theme.HEAL : state.answer() == LootAdminState.LIMITED ? Theme.TEXT_DIM : Theme.DANGER;
        answerAt = System.currentTimeMillis();
        UiSounds.click(good ? 1.4f : 0.7f);
    }

    /** Texte de la dernière réponse du serveur (auto-test). */
    public String answerText() {
        return answer.getString();
    }

    static String shortId(String id) {
        return id.startsWith("arcadia_dungeon:") ? id.substring("arcadia_dungeon:".length()) : id;
    }

    private void load(String id) {
        LootAdminState state = state();
        if (state == null) {
            return;
        }
        for (LootAdminState.TableRef ref : state.tables()) {
            if (ref.id().equals(id)) {
                try {
                    draft = AdminLootDraft.of(ChestTableJson.parse(id, ref.json()));
                } catch (DataException e) {
                    draft = AdminLootDraft.blank();
                    draft.id = id;
                }
                entries.reset();
                return;
            }
        }
    }

    /** Choisit une table de la liste (clic, auto-test). */
    public void select(String id) {
        selected = id;
        armed = false;
        load(id);
        list.select(ids.indexOf(id));
        relayout();
    }

    /** Change d'onglet (boutons, auto-test). */
    public void tab(int value) {
        tab = Math.max(TAB_TABLE, Math.min(TAB_SIM, value));
        UiSounds.page();
        relayout();
    }

    public AdminLootSim simulator() {
        return sim;
    }

    public AdminLootEntries entries() {
        return entries;
    }

    /** Enregistre le brouillon (bouton, auto-test). */
    public void save() {
        armed = false;
        selected = AdminLootDraft.normalized(draft().id);
        send(LootAdminAction.save(draft().id, draft().json()));
    }

    // ---------------------------------------------------------------- mise en page

    @Override
    void init(AdminState ignored) {
        labels.clear();
        if (!requested) {
            // Chaque ouverture du hub redemande l'état (un autre opérateur a pu changer les tables).
            requested = true;
            send(LootAdminAction.of(LootAdminAction.REQUEST));
        }
        LootAdminState state = state();
        if (state == null) {
            return;
        }
        if (state != prepared) {
            prepare(state);
        }
        leftW = Math.max(110, Math.min(140, w / 5));
        rx = x + leftW + 6;
        rw = w - leftW - 6;
        int bw = (leftW - 9) / 2;
        int by = y + h - Theme.BUTTON - 4;
        page.screen().add(new UiButton(x + 3, by, bw, Theme.BUTTON,
                Component.translatable("arcadia_dungeon.admin.loot.new"), () -> {
            draft = AdminLootDraft.blank();
            selected = "";
            list.select(-1);
            entries.reset();
            tab(TAB_TABLE);
        }).accent(Theme.HEAL));
        page.screen().add(new UiButton(x + 6 + bw, by, bw, Theme.BUTTON,
                Component.translatable("arcadia_dungeon.admin.loot.duplicate"), () -> {
            draft = draft().copy(draft().id.isEmpty() ? "" : draft().id + "_copie");
            selected = "";
            list.select(-1);
            relayout();
        }).accent(Theme.COPPER));
        int tx = rx + PAD;
        for (int i = 0; i < TABS.length; i++) {
            Component label = Component.translatable(TABS[i]);
            int tw = font().width(label) + 16;
            int index = i;
            page.screen().add(new UiButton(tx, y + 4, tw, Theme.BUTTON, label, () -> tab(index))
                    .selected(i == tab).accent(Theme.WARM));
            tx += tw + 3;
        }
        int top = y + 26;
        int bottom = y + h - Theme.BUTTON - 8;
        switch (tab) {
            case TAB_ENTRIES -> entries.init(rx + PAD, top, rw - PAD * 2, bottom - top);
            case TAB_SIM -> sim.init(rx + PAD, top, rw - PAD * 2, bottom - top);
            default -> table(rx + PAD, top);
        }
        actions(rx + PAD, y + h - Theme.BUTTON - 4);
    }

    private void actions(int ax, int ay) {
        ax = button(ax, ay, "arcadia_dungeon.admin.loot.save", this::save, Theme.HEAL);
        String id = AdminLootDraft.normalized(draft().id);
        boolean known = ids.contains(id);
        if (known) {
            Component label = Component.translatable(armed ? "arcadia_dungeon.admin.confirm"
                    : "arcadia_dungeon.admin.loot.delete");
            int bw = font().width(label) + 14;
            page.screen().add(new UiButton(ax, ay, bw, Theme.BUTTON, label, () -> {
                if (armed) {
                    armed = false;
                    send(LootAdminAction.on(LootAdminAction.DELETE, id));
                } else {
                    armed = true;
                    relayout();
                }
            }).accent(Theme.DANGER).selected(armed));
            ax += bw + 3;
            ax = button(ax, ay, "arcadia_dungeon.admin.loot.restore",
                    () -> send(LootAdminAction.on(LootAdminAction.RESTORE, id)), Theme.COPPER);
        }
        button(ax, ay, "arcadia_dungeon.admin.loot.reload", () -> send(LootAdminAction.of(LootAdminAction.RELOAD)),
                Theme.COPPER);
    }

    int button(int bx, int by, String key, Runnable action, int accent) {
        Component label = Component.translatable(key);
        int bw = font().width(label) + 14;
        page.screen().add(new UiButton(bx, by, bw, Theme.BUTTON, label, action).accent(accent));
        return bx + bw + 3;
    }

    /** Onglet Table : réglages de la table. */
    private void table(int cx, int cy) {
        AdminLootDraft d = draft();
        int lw = 86;
        addLabel(Component.translatable("arcadia_dungeon.admin.loot.id"), cx, cy, lw, Theme.TEXT_DIM);
        box(cx + lw, cy, Math.min(200, rw - lw - PAD * 3), d.id, 64,
                Component.translatable("arcadia_dungeon.admin.loot.id_hint"), value -> d.id = value);
        cy += LINE;
        toggle(cx, cy, "arcadia_dungeon.admin.loot.dungeon_gear", d.dungeonGear, () -> d.dungeonGear = !d.dungeonGear,
                "arcadia_dungeon.admin.loot.dungeon_gear.tip");
        toggle(cx + 140, cy, "arcadia_dungeon.admin.loot.marker_items", d.markerItems,
                () -> d.markerItems = !d.markerItems, "arcadia_dungeon.admin.loot.marker_items.tip");
        cy += LINE;
        addLabel(Component.translatable("arcadia_dungeon.admin.loot.rolls"), cx, cy, lw, Theme.TEXT_DIM);
        box(cx + lw, cy, 30, d.rollsMin, 2, Component.literal("0"), value -> d.rollsMin = value);
        box(cx + lw + 34, cy, 30, d.rollsMax, 2, Component.literal("0"), value -> d.rollsMax = value);
        addLabel(Component.translatable("arcadia_dungeon.admin.loot.bonus"), cx + lw + 76, cy, 100, Theme.TEXT_DIM);
        box(cx + lw + 180, cy, 30, d.bonus, 2, Component.literal("0"), value -> d.bonus = value);
        cy += LINE;
        addLabel(Component.translatable("arcadia_dungeon.admin.loot.rarity"), cx, cy, lw, Theme.TEXT_DIM);
        for (Rarity r : Rarity.values()) {
            int i = r.ordinal();
            int bx = cx + lw + 10 + i * 42;
            addLabel(Component.literal(Component.translatable("arcadia_dungeon.gear.rarity." + r.id()).getString()
                    .substring(0, 1)), bx - 9, cy, 8, 0xFF000000 | r.color());
            box(bx, cy, 30, d.rarity[i], 6, Component.literal("0"), value -> d.rarity[i] = value);
        }
        cy += LINE;
        int col = Math.max(44, Math.min(60, (rw - lw - PAD * 3) / AdminLootDraft.STYLES));
        for (ChestStyle s : ChestStyle.values()) {
            addLabel(Component.translatable("arcadia_dungeon.admin.loot.style." + s.id()), cx + lw + s.ordinal() * col,
                    cy, col - 4, 0xFF000000 | s.color());
        }
        cy += 13;
        String[] rows = {"arcadia_dungeon.admin.loot.coins_min", "arcadia_dungeon.admin.loot.coins_max",
                "arcadia_dungeon.admin.loot.xp"};
        String[][] values = {d.coinsMin, d.coinsMax, d.xp};
        for (int row = 0; row < rows.length; row++) {
            addLabel(Component.translatable(rows[row]), cx, cy, lw, Theme.TEXT_DIM);
            String[] target = values[row];
            for (ChestStyle s : ChestStyle.values()) {
                int i = s.ordinal();
                box(cx + lw + i * col, cy, col - 6, target[i], 6, Component.literal("0"), value -> target[i] = value);
            }
            cy += LINE;
        }
    }

    void toggle(int bx, int by, String key, boolean on, Runnable flip, String tip) {
        Component label = Component.literal(on ? "[x] " : "[ ] ").append(Component.translatable(key));
        page.screen().add(new UiButton(bx, by, 136, Theme.BUTTON, label, () -> {
            flip.run();
            relayout();
        }).selected(on).accent(Theme.WARM).tooltipText(Component.translatable(tip)));
    }

    // ---------------------------------------------------------------- rendu

    @Override
    void render(GuiGraphics g, AdminState ignored, int mouseX, int mouseY) {
        Font font = font();
        LootAdminState state = state();
        Draw.glass(g, x, y, leftW, h);
        g.drawString(font, Component.translatable("arcadia_dungeon.admin.loot.tables"), x + PAD, y + 6, Theme.WARM,
                false);
        list.render(g, font, x + 3, y + 20, leftW - 10, h - 46, mouseX, mouseY);
        Draw.glass(g, rx, y, rw, h);
        if (state == null) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.loading"), rx + rw / 2, y + h / 2, rw,
                    Theme.TEXT_DIM);
            return;
        }
        Draw.hairline(g, rx + PAD, y + 22, rw - PAD * 2, Theme.COPPER_DIM);
        long age = System.currentTimeMillis() - answerAt;
        if (answerAt > 0 && age < 6000) {
            // Réponse du serveur sous les onglets, à droite, quelques secondes.
            int maxW = rw / 2;
            int tw = Math.min(maxW, font.width(answer));
            g.fill(rx + rw - tw - 10, y + h - Theme.BUTTON - 20, rx + rw - 2, y + h - Theme.BUTTON - 7, Theme.GLASS_HI);
            Draw.line(g, font, answer, rx + rw - tw - 6, y + h - Theme.BUTTON - 17, maxW, answerColor);
        }
        fields(g);
        for (Label label : labels) {
            Draw.line(g, font, label.text(), label.x(), label.y() + 4, label.w(), label.color());
        }
        if (tab == TAB_ENTRIES) {
            entries.render(g, mouseX, mouseY);
        } else if (tab == TAB_SIM) {
            sim.render(g, mouseX, mouseY);
        }
    }

    @Override
    boolean mouseClicked(double mouseX, double mouseY) {
        int index = list.click(mouseX, mouseY);
        if (index >= 0 && index < ids.size()) {
            select(ids.get(index));
            return true;
        }
        if (tab == TAB_ENTRIES) {
            return entries.mouseClicked(mouseX, mouseY);
        }
        return false;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return list.scroll(mouseX, mouseY, amount) || tab == TAB_ENTRIES && entries.mouseScrolled(mouseX, mouseY,
                amount);
    }

    public int tab() {
        return tab;
    }

    public String selectedId() {
        return selected;
    }
}
