package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.ContentState;
import com.arcadia.dungeon.net.Wire;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Section du menu d'administration qui règle des définitions du datapack (ennemis, donjons) : liste à gauche, fiche à
 * droite, Enregistrer et Revenir à l'origine (second clic). L'état vient de {@link ContentState}, demandé à la première
 * ouverture de la section ; après un enregistrement, la fiche reprend la version du serveur, après un refus elle garde
 * la saisie.
 */
abstract class AdminContentView extends AdminView {

    protected static final int PAD = 6;
    protected static final int STEP = 19;

    private final AdminList list = new AdminList();
    protected final List<ContentState.Entry> shown = new ArrayList<>();
    private ContentState prepared;
    protected AdminContentDraft draft;
    private boolean confirm;
    protected int leftW;
    protected int formX;
    protected int formW;

    AdminContentView(AdminPage page) {
        super(page);
    }

    abstract List<ContentState.Entry> entries(ContentState state);

    abstract Component name(AdminContentDraft entry);

    abstract String listKey();

    abstract int saveAction();

    abstract int restoreAction();

    /** Champs de la fiche (widgets). */
    abstract void initForm(ContentState state, AdminContentDraft d);

    /** Libellés et décor de la fiche. */
    abstract void renderForm(GuiGraphics g, ContentState state, AdminContentDraft d, int mouseX, int mouseY);

    /** Définition à envoyer, saisies appliquées. */
    String json(AdminContentDraft d) {
        return d.result().toString();
    }

    public AdminContentDraft draft() {
        return draft;
    }

    /** Choisit un élément de la liste (clic, auto-test). */
    public void select(String id) {
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).id().equals(id)) {
                AdminContentDraft read = AdminContentDraft.of(shown.get(i));
                if (read != null) {
                    draft = read;
                    confirm = false;
                    list.select(i);
                    list.reveal();
                    page.screen().relayout();
                }
                return;
            }
        }
    }

    /** Fiche modifiée hors des champs (auto-test) : widgets refaits. */
    public void refresh() {
        page.screen().relayout();
    }

    public void save() {
        if (draft != null) {
            String json = json(draft);
            if (json.length() <= ContentAction.MAX_JSON) {
                HubScreen.send(new ContentAction(saveAction(), clip(draft.id), json));
            }
        }
    }

    public void restore() {
        if (draft != null) {
            HubScreen.send(ContentAction.on(restoreAction(), clip(draft.id)));
        }
    }

    protected static String clip(String text) {
        return text.length() > Wire.MAX_TEXT ? text.substring(0, Wire.MAX_TEXT) : text;
    }

    private void prepare(ContentState state) {
        boolean saved = prepared != null && state.answer() == AdminState.SAVED;
        prepared = state;
        shown.clear();
        shown.addAll(entries(state));
        List<AdminList.Row> rows = new ArrayList<>();
        int index = -1;
        for (int i = 0; i < shown.size(); i++) {
            ContentState.Entry entry = shown.get(i);
            AdminContentDraft read = AdminContentDraft.of(entry);
            int accent = switch (entry.source()) {
                case ContentState.OVERRIDDEN -> Theme.WARM;
                case ContentState.SET_ASIDE -> Theme.DANGER;
                default -> Theme.COPPER;
            };
            rows.add(new AdminList.Row(read == null ? Component.literal(entry.id()) : name(read),
                    Component.translatable("arcadia_dungeon.admin.content.source." + source(entry.source())), accent));
            if (draft != null && entry.id().equals(draft.id)) {
                index = i;
                // Enregistré ou rendu : la fiche reprend la version du serveur.
                if (saved || read != null && read.source != draft.source) {
                    draft = read;
                }
            }
        }
        if (draft == null && !shown.isEmpty()) {
            draft = AdminContentDraft.of(shown.getFirst());
            index = 0;
        }
        list.set(rows);
        list.select(index);
        list.reveal();
    }

    static String source(int source) {
        return switch (source) {
            case ContentState.OVERRIDDEN -> "world";
            case ContentState.SET_ASIDE -> "set_aside";
            default -> "datapack";
        };
    }

    @Override
    final void init(AdminState ignored) {
        page.requestContent();
        ContentState state = ClientState.INSTANCE.content();
        if (state == null) {
            return;
        }
        if (state != prepared) {
            prepare(state);
        }
        leftW = Math.max(130, Math.min(170, w * 3 / 10));
        formX = x + leftW + 6;
        formW = w - leftW - 6;
        if (draft == null) {
            return;
        }
        AdminContentDraft d = draft;
        initForm(state, d);
        HubScreen screen = page.screen();
        int by = y + h - PAD - 16;
        int bx = formX + PAD;
        screen.add(new UiButton(bx, by, 100, 16, Component.translatable("arcadia_dungeon.admin.save"), this::save)
                .style(UiButton.Style.PRIMARY));
        if (d.source != ContentState.DATAPACK) {
            boolean armed = confirm;
            screen.add(new UiButton(bx + 104, by, 120, 16, Component.translatable(armed
                    ? "arcadia_dungeon.admin.confirm" : "arcadia_dungeon.admin.content.origin"), () -> {
                if (confirm) {
                    confirm = false;
                    restore();
                } else {
                    confirm = true;
                    screen.relayout();
                }
            }).accent(Theme.HEAL).selected(armed)
                    .tooltipText(Component.translatable("arcadia_dungeon.admin.content.origin_tip")));
        }
    }

    @Override
    final void render(GuiGraphics g, AdminState ignored, int mouseX, int mouseY) {
        Font font = font();
        ContentState state = ClientState.INSTANCE.content();
        Draw.glass(g, x, y, leftW, h);
        if (state == null) {
            Draw.centered(g, font, Component.translatable("arcadia_dungeon.hub.loading"), x + w / 2, y + h / 2, w,
                    Theme.TEXT_DIM);
            return;
        }
        g.drawString(font, Component.translatable(listKey(), shown.size()), x + PAD, y + 6, Theme.WARM, false);
        list.render(g, font, x + 3, y + 20, leftW - 10, h - 26, mouseX, mouseY);
        Draw.glass(g, formX, y, formW, h);
        AdminContentDraft d = draft;
        if (d == null) {
            return;
        }
        Draw.line(g, font, name(d), formX + PAD, y + 6, formW / 2, Theme.WARM);
        Draw.right(g, font, Component.translatable("arcadia_dungeon.admin.content.source." + source(d.source)
                + "_long"), formX + formW - PAD, y + 6, d.source == ContentState.SET_ASIDE ? Theme.DANGER
                : Theme.TEXT_FAINT);
        fields(g);
        renderForm(g, state, d, mouseX, mouseY);
        Draw.line(g, font, Component.translatable("arcadia_dungeon.admin.content.next_runs"), formX + PAD,
                y + h - PAD - 28, formW - PAD * 2, Theme.TEXT_FAINT);
    }

    /** Cycle dans une liste de valeurs (kit, boss). */
    protected static String next(List<String> values, String current) {
        if (values.isEmpty()) {
            return current;
        }
        int at = values.indexOf(current);
        return values.get((at + 1) % values.size());
    }

    @Override
    boolean mouseClicked(double mouseX, double mouseY) {
        int index = list.click(mouseX, mouseY);
        if (index >= 0 && index < shown.size()) {
            select(shown.get(index).id());
            return true;
        }
        return false;
    }

    @Override
    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return list.scroll(mouseX, mouseY, amount);
    }
}
