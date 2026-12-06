package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.ArchiveAction;
import com.arcadia.dungeon.net.ArchiveState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Section Historique : modifications du monde (menu d'administration, configurateur, butin, Créateur, éditeur), la plus
 * récente d'abord, filtrées par genre et par auteur, page par page ; la modification choisie montre son état avant et
 * après, et « Annuler cette modification » quand c'est sûr (le serveur refuse si l'élément a changé depuis).
 */
public final class AdminHistoryView extends AdminView {

    private static final int PAD = 6;
    private static final int DETAIL = 58;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm")
            .withZone(ZoneId.systemDefault());
    /** Genres traduits ; un autre genre s'affiche tel quel. */
    private static final Set<String> KINDS = Set.of("quest", "line", "setting", "loot", "enemy", "custom_enemy", "dungeon", "created",
            "piece", "cheat", "player", "export", "import", "npc", "model");

    private final AdminList list = new AdminList();
    private final AdminArchiveAnswer answer = new AdminArchiveAnswer();
    private boolean requested;
    private ArchiveState prepared;
    private long selected;
    private boolean armed;

    AdminHistoryView(AdminPage page) {
        super(page);
    }

    // ---------------------------------------------------------------- actions (boutons, auto-test)

    public void filter(String kind, String author, int pageIndex) {
        armed = false;
        HubScreen.send(ArchiveAction.page(kind, author, pageIndex));
    }

    /** Ouvre l'historique sur un seul genre (raccourci d'une autre section). */
    public void show(String kind) {
        requested = true;
        filter(kind, "", 0);
    }

    public void select(long id) {
        selected = id;
        armed = false;
        if (prepared != null) {
            for (int i = 0; i < prepared.rows().size(); i++) {
                if (prepared.rows().get(i).id() == id) {
                    list.select(i);
                }
            }
        }
        page.screen().relayout();
    }

    /** Premier appel : demande confirmation ; second : annule la modification choisie. */
    public void undoSelected() {
        if (selected <= 0) {
            return;
        }
        if (armed) {
            armed = false;
            HubScreen.send(ArchiveAction.undo(selected));
        } else {
            armed = true;
        }
        page.screen().relayout();
    }

    public String answerText() {
        return answer.text();
    }

    /** Lignes reçues (auto-test). */
    public List<ArchiveState.Row> rows() {
        return prepared == null ? List.of() : prepared.rows();
    }

    void closed() {
        requested = false;
    }

    static Component kind(String kind) {
        return KINDS.contains(kind) ? Component.translatable("arcadia_dungeon.archive.kind." + kind)
                : Component.literal(kind);
    }

    private ArchiveState.Row row(long id) {
        if (prepared != null) {
            for (ArchiveState.Row row : prepared.rows()) {
                if (row.id() == id) {
                    return row;
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- mise en page

    private void prepare(ArchiveState state) {
        prepared = state;
        answer.note(state);
        List<AdminList.Row> rows = new ArrayList<>();
        int index = -1;
        for (ArchiveState.Row row : state.rows()) {
            String text = TIME.format(Instant.ofEpochMilli(row.time())) + "  " + row.author() + "  " + row.action()
                    + "  " + shortId(row.target());
            int accent = row.action().equals("undo") ? Theme.TEXT_DIM : row.undoable() ? Theme.WARM : Theme.COPPER;
            rows.add(new AdminList.Row(Component.literal(text), kind(row.kind()), accent));
            if (row.id() == selected) {
                index = rows.size() - 1;
            }
        }
        if (index < 0 && !state.rows().isEmpty()) {
            index = 0;
            selected = state.rows().get(0).id();
            armed = false;
        }
        list.set(rows);
        list.select(index);
    }

    private static String shortId(String id) {
        return id.startsWith("arcadia_dungeon:") ? id.substring("arcadia_dungeon:".length()) : id;
    }

    @Override
    void init(AdminState ignored) {
        if (!requested) {
            requested = true;
            HubScreen.send(ArchiveAction.of(ArchiveAction.STATE));
        }
        ArchiveState state = ClientState.INSTANCE.archive();
        if (state == null) {
            return;
        }
        if (state != prepared) {
            prepare(state);
        }
        int bx = x + PAD;
        int by = y + 4;
        Component kindLabel = Component.translatable("arcadia_dungeon.archive.filter_kind",
                state.kind().isEmpty() ? Component.translatable("arcadia_dungeon.archive.all") : kind(state.kind()));
        int kw = font().width(kindLabel) + 14;
        page.screen().add(new UiButton(bx, by, kw, Theme.BUTTON, kindLabel,
                () -> filter(next(state.kinds(), state.kind()), state.author(), 0)).accent(Theme.COPPER));
        bx += kw + 3;
        Component authorLabel = Component.translatable("arcadia_dungeon.archive.filter_author",
                state.author().isEmpty() ? Component.translatable("arcadia_dungeon.archive.all")
                        : Component.literal(state.author()));
        int aw = font().width(authorLabel) + 14;
        page.screen().add(new UiButton(bx, by, aw, Theme.BUTTON, authorLabel,
                () -> filter(state.kind(), next(state.authors(), state.author()), 0)).accent(Theme.COPPER));
        int px = x + w - PAD - 20;
        page.screen().add(new UiButton(px, by, 20, Theme.BUTTON, Component.literal("▶"),
                () -> filter(state.kind(), state.author(), state.page() + 1)).enabled(state.page() + 1 < state.pages()));
        page.screen().add(new UiButton(px - 23, by, 20, Theme.BUTTON, Component.literal("◀"),
                () -> filter(state.kind(), state.author(), state.page() - 1)).enabled(state.page() > 0));
        ArchiveState.Row row = row(selected);
        if (row != null && row.undoable()) {
            page.screen().add(new UiButton(x + w - PAD - 170, y + h - DETAIL + 4, 170, Theme.BUTTON,
                    Component.translatable(armed ? "arcadia_dungeon.admin.confirm" : "arcadia_dungeon.archive.undo"),
                    this::undoSelected).accent(Theme.DANGER).selected(armed)
                    .tooltipText(Component.translatable("arcadia_dungeon.archive.undo_tip")));
        }
    }

    /** Valeur suivante d'un filtre : tous, puis chaque valeur, puis tous. */
    private static String next(List<String> values, String current) {
        if (values.isEmpty()) {
            return "";
        }
        int index = values.indexOf(current);
        return index + 1 >= values.size() ? (current.isEmpty() ? values.get(0) : "") : values.get(index + 1);
    }

    @Override
    void render(GuiGraphics g, AdminState ignored, int mouseX, int mouseY) {
        Font font = font();
        ArchiveState state = ClientState.INSTANCE.archive();
        Draw.glass(g, x, y, w, h);
        if (state == null) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.loading"), x + w / 2, y + h / 2, w,
                    Theme.TEXT_DIM);
            return;
        }
        Draw.right(g, font, Component.translatable("arcadia_dungeon.archive.page", state.page() + 1, state.pages(),
                state.total()), x + w - PAD - 50, y + 8, Theme.TEXT_FAINT);
        Draw.hairline(g, x + PAD, y + 23, w - PAD * 2, Theme.COPPER_DIM);
        if (state.rows().isEmpty()) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.archive.empty"), x + w / 2, y + h / 2 - 4,
                    w, Theme.TEXT_FAINT);
        } else {
            list.render(g, font, x + 3, y + 27, w - 10, h - 27 - DETAIL, mouseX, mouseY);
        }
        int dy = y + h - DETAIL;
        Draw.hairline(g, x + PAD, dy, w - PAD * 2, Theme.COPPER_DIM);
        ArchiveState.Row row = row(selected);
        if (row != null) {
            int tw = w - PAD * 2 - (row.undoable() ? 176 : 0);
            Draw.line(g, font, Component.literal("#" + row.id() + "  ").append(kind(row.kind())).append("  "
                    + shortId(row.target())), x + PAD, dy + 6, tw, Theme.WARM);
            Draw.line(g, font, Component.translatable("arcadia_dungeon.archive.before", state(row.before())),
                    x + PAD, dy + 19, w - PAD * 2, Theme.TEXT_DIM);
            Draw.line(g, font, Component.translatable("arcadia_dungeon.archive.after", state(row.after())),
                    x + PAD, dy + 30, w - PAD * 2, Theme.TEXT);
        }
        answer.render(g, font, x + PAD, y + h - 13, w - PAD * 2);
    }

    private static Component state(String text) {
        if (text.isEmpty()) {
            return Component.translatable("arcadia_dungeon.archive.absent");
        }
        return text.equals("⊘") ? Component.translatable("arcadia_dungeon.archive.removed") : com.arcadia.dungeon.model.Problems.list(text);
    }

    @Override
    boolean mouseClicked(double mouseX, double mouseY) {
        ArchiveState state = prepared;
        int index = list.click(mouseX, mouseY);
        if (state != null && index >= 0 && index < state.rows().size()) {
            select(state.rows().get(index).id());
            return true;
        }
        return false;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return list.scroll(mouseX, mouseY, amount);
    }
}
