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

import java.util.ArrayList;
import java.util.List;

/**
 * Section Export : à gauche, export des réglages du monde en datapack (nom, espace de noms, contenu) ; à droite, les
 * packs exportés, à importer comme surcouche du monde (second clic pour confirmer). Le serveur écrit et lit les
 * fichiers hors de son thread et répond à la fin.
 */
public final class AdminExportView extends AdminView {

    private static final int PAD = 6;
    private static final String[] CATEGORIES = {"all", "loot", "enemies", "dungeons", "quests", "created", "kits", "models"};

    private final AdminList list = new AdminList();
    private final AdminArchiveAnswer answer = new AdminArchiveAnswer();
    private String name = "export_monde";
    private String namespace = "arcadia_dungeon";
    private int category;
    private String selected = "";
    private boolean armed;
    private boolean requested;
    private ArchiveState prepared;
    private int leftW;

    AdminExportView(AdminPage page) {
        super(page);
    }

    // ---------------------------------------------------------------- actions (boutons, auto-test)

    public void name(String value) {
        name = value;
        page.screen().relayout();
    }

    public void category(int value) {
        category = Math.max(0, Math.min(CATEGORIES.length - 1, value));
        page.screen().relayout();
    }

    public void export() {
        HubScreen.send(ArchiveAction.export(name, namespace, category));
    }

    public void select(String pack) {
        selected = pack;
        armed = false;
        if (prepared != null) {
            list.select(prepared.packs().indexOf(pack));
        }
        page.screen().relayout();
    }

    /** Premier appel : demande confirmation ; second : importe le pack choisi. */
    public void importSelected() {
        if (selected.isEmpty()) {
            return;
        }
        if (armed) {
            armed = false;
            HubScreen.send(ArchiveAction.importPack(selected));
        } else {
            armed = true;
        }
        page.screen().relayout();
    }

    public String answerText() {
        return answer.text();
    }

    void closed() {
        requested = false;
    }

    // ---------------------------------------------------------------- mise en page

    private void prepare(ArchiveState state) {
        prepared = state;
        answer.note(state);
        List<AdminList.Row> rows = new ArrayList<>();
        int index = -1;
        for (String pack : state.packs()) {
            rows.add(new AdminList.Row(Component.literal(pack), null, Theme.COPPER));
            if (pack.equals(selected)) {
                index = rows.size() - 1;
            }
        }
        list.set(rows);
        list.select(index);
    }

    @Override
    void init(AdminState ignored) {
        if (!requested) {
            requested = true;
            HubScreen.send(ArchiveAction.of(ArchiveAction.STATE));
        }
        ArchiveState state = ClientState.INSTANCE.archive();
        if (state != null && state != prepared) {
            prepare(state);
        }
        leftW = Math.max(220, w * 11 / 20);
        int fx = x + PAD + 92;
        int fw = leftW - PAD * 2 - 92;
        box(fx, y + 24, fw, name, 48, Component.translatable("arcadia_dungeon.archive.name_hint"), v -> name = v);
        box(fx, y + 44, fw, namespace, 32, Component.literal("arcadia_dungeon"), v -> namespace = v);
        int bx = x + PAD;
        int by = y + 82;
        for (int i = 0; i < CATEGORIES.length; i++) {
            Component label = Component.translatable("arcadia_dungeon.archive.category." + CATEGORIES[i]);
            int bw = font().width(label) + 12;
            if (bx + bw > x + leftW - PAD) {
                bx = x + PAD;
                by += Theme.BUTTON + 3;
            }
            int index = i;
            page.screen().add(new UiButton(bx, by, bw, Theme.BUTTON, label, () -> category(index))
                    .selected(i == category).accent(Theme.COPPER));
            bx += bw + 3;
        }
        boolean busy = state != null && state.busy();
        page.screen().add(new UiButton(x + PAD, by + Theme.BUTTON + 10, 130, Theme.BUTTON,
                Component.translatable("arcadia_dungeon.archive.export"), this::export).accent(Theme.WARM)
                .enabled(!busy).tooltipText(Component.translatable("arcadia_dungeon.archive.export_tip")));
        int rx = x + leftW + 6;
        int rw = w - leftW - 6;
        page.screen().add(new UiButton(rx + PAD, y + h - PAD - Theme.BUTTON - 12, rw - PAD * 2, Theme.BUTTON,
                Component.translatable(armed ? "arcadia_dungeon.admin.confirm" : "arcadia_dungeon.archive.import"),
                this::importSelected).accent(Theme.DANGER).selected(armed).enabled(!busy && !selected.isEmpty())
                .tooltipText(Component.translatable("arcadia_dungeon.archive.import_tip")));
    }

    @Override
    void render(GuiGraphics g, AdminState ignored, int mouseX, int mouseY) {
        Font font = font();
        ArchiveState state = ClientState.INSTANCE.archive();
        Draw.glass(g, x, y, leftW, h);
        g.drawString(font, Component.translatable("arcadia_dungeon.archive.export_title"), x + PAD, y + 6,
                Theme.WARM, false);
        Draw.hairline(g, x + PAD, y + 17, leftW - PAD * 2, Theme.COPPER_DIM);
        fields(g);
        label(g, Component.translatable("arcadia_dungeon.archive.name"), x + PAD, y + 24, 88);
        label(g, Component.translatable("arcadia_dungeon.archive.namespace"), x + PAD, y + 44, 88);
        g.drawString(font, Component.translatable("arcadia_dungeon.archive.content"), x + PAD, y + 70,
                Theme.COPPER, false);
        int ty = y + h - PAD - 46;
        Draw.wrapped(g, font, Component.translatable("arcadia_dungeon.archive.where", name, name), x + PAD, ty,
                leftW - PAD * 2, Theme.TEXT_FAINT, y + h - 16);
        if (state != null && state.busy()) {
            Draw.line(g, font, Component.translatable("arcadia_dungeon.archive.busy"), x + PAD, y + h - 14,
                    leftW - PAD * 2, Theme.WARM);
        } else {
            answer.render(g, font, x + PAD, y + h - 14, w - PAD * 2);
        }
        int rx = x + leftW + 6;
        int rw = w - leftW - 6;
        Draw.glass(g, rx, y, rw, h);
        g.drawString(font, Component.translatable("arcadia_dungeon.archive.import_title"), rx + PAD, y + 6,
                Theme.WARM, false);
        Draw.hairline(g, rx + PAD, y + 17, rw - PAD * 2, Theme.COPPER_DIM);
        if (state == null || state.packs().isEmpty()) {
            Draw.wrapped(g, font, Component.translatable(state == null ? "arcadia_dungeon.hub.loading"
                    : "arcadia_dungeon.archive.no_pack"), rx + PAD, y + 24, rw - PAD * 2, Theme.TEXT_FAINT, y + h);
        } else {
            list.render(g, font, rx + 3, y + 22, rw - 10, h - 60, mouseX, mouseY);
        }
    }

    @Override
    boolean mouseClicked(double mouseX, double mouseY) {
        ArchiveState state = prepared;
        int index = list.click(mouseX, mouseY);
        if (state != null && index >= 0 && index < state.packs().size()) {
            select(state.packs().get(index));
            return true;
        }
        return false;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return list.scroll(mouseX, mouseY, amount);
    }
}
