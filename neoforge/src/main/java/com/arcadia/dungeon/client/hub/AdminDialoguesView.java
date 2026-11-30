package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.core.dialogue.DialogueTree;
import com.arcadia.dungeon.net.AdminAction;
import com.arcadia.dungeon.net.AdminState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Section Dialogues : personnage choisi (flèches) et ses nœuds à gauche ; répliques du nœud à droite, celle choisie
 * réécrite dans le champ du bas, ou rendue à son texte d'origine. Le texte réécrit vaut pour toutes les langues.
 */
public final class AdminDialoguesView extends AdminView {

    private static final int PAD = 6;
    private static final int CARD = 34;

    private final AdminList nodes = new AdminList();
    private AdminState prepared;
    private int line;
    private String text = "";
    private String editing = "";
    private int leftW;
    private int cardsX;
    private int cardsW;

    AdminDialoguesView(AdminPage page) {
        super(page);
    }

    /** Montre un arbre et un nœud (clic, auto-test) ; nœud vide : le premier. */
    public void view(String tree, String node) {
        AdminPage.send(new AdminAction(AdminAction.VIEW_DIALOGUE, tree, node, 0, ""));
    }

    /** Choisit une réplique du nœud montré (clic, auto-test). */
    public void pick(int index) {
        AdminState state = prepared;
        if (state == null || index < 0 || index >= state.dialogue().lines().size()) {
            return;
        }
        line = index;
        text = shown(state.dialogue().lines().get(index)).getString();
        page.screen().relayout();
    }

    public void text(String value) {
        text = value;
        page.screen().relayout();
    }

    /** Enregistre le champ pour la réplique choisie ; vide : texte d'origine. */
    public void save(boolean restore) {
        AdminState.DialogueView d = prepared == null ? null : prepared.dialogue();
        if (d == null || d.tree().isEmpty() || line >= d.lines().size()) {
            return;
        }
        AdminPage.send(new AdminAction(AdminAction.SET_LINE, d.tree(), d.node(), line, restore ? "" : text.strip()));
    }

    private static Component shown(AdminState.Line l) {
        if (!l.override().isEmpty()) {
            return Component.literal(l.override());
        }
        return l.fallback().isEmpty() ? Component.translatable(l.key())
                : Component.translatableWithFallback(l.key(), l.fallback());
    }

    private void prepare(AdminState state) {
        prepared = state;
        AdminState.DialogueView d = state.dialogue();
        List<AdminList.Row> rows = new ArrayList<>();
        int index = -1;
        for (int i = 0; i < d.nodes().size(); i++) {
            rows.add(new AdminList.Row(Component.literal(d.nodes().get(i)), null, Theme.COPPER));
            if (d.nodes().get(i).equals(d.node())) {
                index = i;
            }
        }
        nodes.set(rows);
        nodes.select(index);
        nodes.reveal();
        String where = d.tree() + "#" + d.node();
        if (!where.equals(editing) || state.answer() == AdminState.SAVED) {
            if (!where.equals(editing)) {
                line = 0;
            }
            editing = where;
            text = line < d.lines().size() ? shown(d.lines().get(line)).getString() : "";
        }
    }

    @Override
    void init(AdminState state) {
        if (state != prepared) {
            prepare(state);
        }
        AdminState.DialogueView d = state.dialogue();
        leftW = Math.max(140, Math.min(180, w / 4));
        cardsX = x + leftW + 6;
        cardsW = w - leftW - 6;
        HubScreen screen = page.screen();
        int trees = d.trees().size();
        int current = d.trees().indexOf(d.tree());
        if (trees > 1) {
            screen.add(new UiButton(x + PAD, y + 4, 14, 14, Component.literal("<"),
                    () -> view(d.trees().get((current - 1 + trees) % trees), "")));
            screen.add(new UiButton(x + leftW - PAD - 14, y + 4, 14, 14, Component.literal(">"),
                    () -> view(d.trees().get((current + 1) % trees), "")));
        }
        if (d.lines().isEmpty()) {
            return;
        }
        int by = y + h - PAD - 16;
        box(cardsX + PAD, by - 20, cardsW - PAD * 2, text, DialogueTree.MAX_FALLBACK,
                Component.translatable("arcadia_dungeon.admin.line_hint"), value -> text = value);
        screen.add(new UiButton(cardsX + PAD, by, 110, 16, Component.translatable("arcadia_dungeon.admin.save"),
                () -> save(false)).style(UiButton.Style.PRIMARY));
        boolean edited = line < d.lines().size() && !d.lines().get(line).override().isEmpty();
        screen.add(new UiButton(cardsX + PAD + 116, by, 130, 16, Component.translatable(
                "arcadia_dungeon.admin.restore_line"), () -> save(true)).accent(Theme.HEAL).enabled(edited));
    }

    @Override
    void render(GuiGraphics g, AdminState state, int mouseX, int mouseY) {
        Font font = font();
        AdminState.DialogueView d = state.dialogue();
        Draw.glass(g, x, y, leftW, h);
        String tree = d.tree().substring(d.tree().indexOf(':') + 1);
        Draw.centered(g, font, Component.literal(tree), x + leftW / 2, y + 7, leftW - 40, Theme.WARM);
        Draw.hairline(g, x + PAD, y + 21, leftW - PAD * 2, Theme.COPPER_DIM);
        nodes.render(g, font, x + 3, y + 25, leftW - 10, h - 31, mouseX, mouseY);
        Draw.glass(g, cardsX, y, cardsW, h);
        g.drawString(font, Component.translatable("arcadia_dungeon.admin.node", d.node()), cardsX + PAD, y + 6,
                Theme.WARM, false);
        Draw.right(g, font, Component.translatable("arcadia_dungeon.admin.lines_note"), cardsX + cardsW - PAD, y + 6,
                Theme.TEXT_FAINT);
        int cy = y + 20;
        int limit = y + h - PAD - 42;
        for (int i = 0; i < d.lines().size() && cy + CARD <= limit + 4; i++) {
            AdminState.Line l = d.lines().get(i);
            boolean chosen = i == line;
            boolean hover = mouseX >= cardsX + PAD && mouseX < cardsX + cardsW - PAD && mouseY >= cy
                    && mouseY < cy + CARD - 2;
            int fill = chosen ? Theme.alpha(Theme.COPPER, 0.16f) : hover ? Theme.GLASS_HI : Theme.alpha(Theme.INK_2, 0.8f);
            g.fill(cardsX + PAD, cy, cardsX + cardsW - PAD, cy + CARD - 2, fill);
            g.fill(cardsX + PAD, cy, cardsX + PAD + 2, cy + CARD - 2, chosen ? Theme.WARM : Theme.COPPER_DIM);
            boolean edited = !l.override().isEmpty();
            Component head = Component.translatable("arcadia_dungeon.admin.line", i + 1);
            g.drawString(font, head, cardsX + PAD + 6, cy + 3, chosen ? Theme.WARM : Theme.TEXT_DIM, false);
            Draw.right(g, font, edited ? Component.translatable("arcadia_dungeon.admin.edited")
                    : Component.literal(l.key()), cardsX + cardsW - PAD - 4, cy + 3,
                    edited ? Theme.HEAL : Theme.TEXT_FAINT);
            Draw.wrapped(g, font, shown(l), cardsX + PAD + 6, cy + 13, cardsW - PAD * 2 - 10,
                    edited ? Theme.WARM : Theme.TEXT, cy + CARD - 2);
            cy += CARD;
        }
        fields(g);
    }

    @Override
    boolean mouseClicked(double mouseX, double mouseY) {
        AdminState state = prepared;
        if (state == null) {
            return false;
        }
        AdminState.DialogueView d = state.dialogue();
        int index = nodes.click(mouseX, mouseY);
        if (index >= 0 && index < d.nodes().size()) {
            view(d.tree(), d.nodes().get(index));
            return true;
        }
        if (mouseX >= cardsX + PAD && mouseX < cardsX + cardsW - PAD && mouseY >= y + 20) {
            int card = (int) ((mouseY - y - 20) / CARD);
            if (card < d.lines().size() && mouseY < y + h - PAD - 42) {
                pick(card);
                return true;
            }
        }
        return false;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return nodes.scroll(mouseX, mouseY, amount);
    }
}
