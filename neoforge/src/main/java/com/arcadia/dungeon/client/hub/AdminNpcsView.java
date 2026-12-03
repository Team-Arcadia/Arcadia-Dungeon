package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.ContentState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Section Personnages : les personnages du lieu central à gauche ; à droite, le modèle de l'Atelier qui habille le
 * personnage choisi (vide : son modèle d'origine), puis l'échelle et la boîte de collision, réglables avec un modèle
 * personnalisé. Le serveur valide tout (modèle publié, bornes) et l'applique aux personnages en place.
 */
public final class AdminNpcsView extends AdminContentView {

    /** Champs du corps : chemin JSON, clé du libellé, bornes montrées en indice. */
    static final String[][] BODY = {{"scale", "scale", "0.25-4"}, {"box_width", "box_width", "0 / 0.2-4"},
            {"box_height", "box_height", "0 / 0.2-6"}};
    private static final int MODEL_BOX = 120;
    private static final int PREVIEW = 96;

    AdminNpcsView(AdminPage page) {
        super(page);
    }

    @Override
    List<ContentState.Entry> entries(ContentState state) {
        return state.npcs();
    }

    @Override
    Component name(AdminContentDraft d) {
        return Component.translatable("entity.arcadia_dungeon." + d.id);
    }

    @Override
    String listKey() {
        return "arcadia_dungeon.admin.content.npcs";
    }

    @Override
    int saveAction() {
        return ContentAction.SAVE_NPC;
    }

    @Override
    int restoreAction() {
        return ContentAction.RESTORE_NPC;
    }

    private int labelWidth() {
        int w = font().width(Component.translatable("arcadia_dungeon.admin.content.model"));
        for (String[] field : BODY) {
            w = Math.max(w, font().width(Component.translatable("arcadia_dungeon.admin.content.body." + field[1])));
        }
        return w + 8;
    }

    @Override
    void initForm(ContentState state, AdminContentDraft d) {
        int bx = formX + PAD + labelWidth();
        box(bx, y + 20, MODEL_BOX, d.get("model"), 32,
                Component.translatable("arcadia_dungeon.admin.content.model_hint"), v -> d.set("model", v.strip()));
        for (int i = 0; i < BODY.length; i++) {
            String path = BODY[i][0];
            box(bx, y + 20 + (i + 1) * STEP, 48, d.get(path), 6, Component.literal(BODY[i][2]), v -> d.set(path, v));
        }
        // Raccourci : l'historique d'administration filtré sur les allures de personnages.
        Component label = Component.translatable("arcadia_dungeon.admin.content.npc_history");
        page.screen().add(new UiButton(formX + PAD, y + 24 + (BODY.length + 1) * STEP + 40, font().width(label) + 14,
                16, label, this::openHistory));
    }

    /** Passe à la section Historique, filtrée sur le genre {@code npc}. */
    public void openHistory() {
        // La demande filtrée part avant le changement de section : une seule demande, pas deux dans le même tick.
        page.historyView().show("npc");
        page.section(AdminPage.HISTORY);
    }

    /** Ce que donnera le modèle saisi : origine, inconnu, ou prêt (les clips publiés pour lui seront joués). */
    public static Component modelNote(String role, String model) {
        if (model.isEmpty()) {
            return Component.translatable("arcadia_dungeon.admin.content.model.origin");
        }
        com.arcadia.dungeon.core.model.ModelDefinition definition = ModelLibrary.definition(model);
        if (definition == null) {
            return Component.translatable("arcadia_dungeon.admin.content.model.unknown");
        }
        List<String> missing = ModelLibrary.missingBones(role, definition);
        return missing.isEmpty() ? Component.translatable("arcadia_dungeon.admin.content.model.animated")
                : Component.translatable("arcadia_dungeon.admin.content.model.frozen", String.join(", ", missing));
    }

    private static double number(String text, double fallback) {
        try {
            return text == null || text.isBlank() ? fallback : Double.parseDouble(text.strip().replace(',', '.'));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static String blocks(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    /**
     * Ce que valent l'échelle et la boîte de collision avec le modèle saisi : sans modèle personnalisé, celles du
     * type (les réglages sont ignorés) ; avec, l'échelle réglée et la boîte réelle en jeu (boîte réglée, ou celle du
     * type quand le champ vaut 0, multipliée par l'échelle) ; hors bornes : le serveur refusera.
     */
    public static Component bodyNote(String role, String model, String scaleText, String widthText,
                                     String heightText) {
        var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getOptional(com.arcadia.dungeon.ArcadiaDungeon.id(role)).orElse(null);
        double ownW = type == null ? 0.6 : type.getDimensions().width();
        double ownH = type == null ? 1.8 : type.getDimensions().height();
        if (!com.arcadia.dungeon.core.model.ModelLimits.custom(model)) {
            return Component.translatable("arcadia_dungeon.admin.content.body.note_origin", blocks(ownW),
                    blocks(ownH));
        }
        com.arcadia.dungeon.core.model.BodyShape body = new com.arcadia.dungeon.core.model.BodyShape(
                number(scaleText, 1), number(widthText, 0), number(heightText, 0));
        if (body.problem() != null) {
            return Component.translatable("arcadia_dungeon.admin.content.body.note_bad");
        }
        return Component.translatable("arcadia_dungeon.admin.content.body.note_custom", model,
                blocks(body.scale()), blocks((body.width() > 0 ? body.width() : ownW) * body.scale()),
                blocks((body.height() > 0 ? body.height() : ownH) * body.scale()));
    }

    @Override
    void renderForm(GuiGraphics g, ContentState state, AdminContentDraft d, int mouseX, int mouseY) {
        int lw = labelWidth();
        Draw.line(g, font(), Component.translatable("arcadia_dungeon.admin.content.model"), formX + PAD, y + 24, lw,
                Theme.TEXT_FAINT);
        for (int i = 0; i < BODY.length; i++) {
            Draw.line(g, font(), Component.translatable("arcadia_dungeon.admin.content.body." + BODY[i][1]),
                    formX + PAD, y + 24 + (i + 1) * STEP, lw, Theme.TEXT_FAINT);
        }
        String model = d.get("model").strip();
        boolean bad = !model.isEmpty() && ModelLibrary.definition(model) == null;
        int noteY = y + 24 + (BODY.length + 1) * STEP;
        int room = formW - PAD * 3 - PREVIEW;
        Draw.line(g, font(), modelNote(d.id, model), formX + PAD, noteY, room, bad ? Theme.DANGER : Theme.TEXT_FAINT);
        Draw.line(g, font(), bodyNote(d.id, model, d.get("scale"), d.get("box_width"), d.get("box_height")),
                formX + PAD, noteY + 12, room, Theme.TEXT_FAINT);
        Draw.line(g, font(), Component.translatable("arcadia_dungeon.admin.content.npc_export"), formX + PAD,
                noteY + 24, room, Theme.TEXT_FAINT);
        int px = formX + formW - PAD - PREVIEW;
        int previewH = Math.min(120, h - 60);
        g.fill(px, y + 18, px + PREVIEW, y + 18 + previewH, Theme.alpha(Theme.INK, 0.55f));
        Draw.hairline(g, px, y + 18 + previewH - 1, PREVIEW, Theme.COPPER_DIM);
        EntityPreview.render(g, "arcadia_dungeon:" + d.id, px, y + 18, PREVIEW, previewH);
    }
}
