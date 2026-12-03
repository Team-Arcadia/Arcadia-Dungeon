package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.ContentState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Section Ennemis : ennemis du mod à gauche ; à droite, caractéristiques (vie, dégâts, armure, vitesse, recul, portée
 * de suivi, expérience et chance de butin à la mort), aperçu du modèle qui tourne, puis une ligne par attaque (active ou
 * non, anticipation, reprise, recharge, portée, rayon, dégâts). Faire apparaître pose l'ennemi près de soi pour
 * l'essayer, avec les réglages en vigueur ; il est retiré seul au bout d'une minute.
 */
public final class AdminEnemiesView extends AdminContentView {

    /** Caractéristiques : chemin JSON, clé du libellé, bornes montrées en indice. */
    private static final String[][] STATS = {
            {"health", "health", "1-4096"}, {"damage", "damage", "0-256"}, {"armor", "armor", "0-30"},
            {"speed", "speed", "0.05-1"}, {"knockback_resistance", "knockback", "0-1"},
            {"follow_range", "follow", "4-64"}, {"xp", "xp", "0-1000"}, {"loot_chance", "loot_chance", "0-1"}};
    /** Colonnes des attaques. */
    private static final String[] COLUMNS = {"windup_ticks", "recover_ticks", "cooldown_ticks", "range", "radius",
            "damage"};
    private static final int PREVIEW = 82;
    private static final int ROW = 17;
    private static final int MODEL_BOX = 80;
    private static final int BODY_BOX = 30;

    AdminEnemiesView(AdminPage page) {
        super(page);
    }

    @Override
    List<ContentState.Entry> entries(ContentState state) {
        return state.enemies();
    }

    @Override
    Component name(AdminContentDraft d) {
        return Component.translatable("entity." + d.id.replace(':', '.'));
    }

    @Override
    String listKey() {
        return "arcadia_dungeon.admin.content.enemies";
    }

    @Override
    int saveAction() {
        return ContentAction.SAVE_ENEMY;
    }

    @Override
    int restoreAction() {
        return ContentAction.RESTORE_ENEMY;
    }

    /** Pose l'ennemi choisi près de soi (bouton, auto-test). */
    public void spawnTest() {
        if (draft != null) {
            HubScreen.send(ContentAction.on(ContentAction.SPAWN_TEST, clip(draft.id)));
        }
    }

    private int statsWidth() {
        return formW - PAD * 3 - PREVIEW;
    }

    private int attacks(AdminContentDraft d) {
        JsonElement attacks = d.original().get("attacks");
        return attacks instanceof JsonArray array ? Math.min(8, array.size()) : 0;
    }

    @Override
    void initForm(ContentState state, AdminContentDraft d) {
        HubScreen screen = page.screen();
        int cw = statsWidth() / 4;
        int sx = formX + PAD;
        for (int i = 0; i < STATS.length; i++) {
            String path = STATS[i][0];
            int bx = sx + (i % 4) * cw + cw / 2;
            int by = y + 20 + (i / 4) * STEP;
            box(bx, by, cw / 2 - 3, d.get(path), 8, Component.literal(STATS[i][2]), v -> d.set(path, v));
        }
        int top = attackTop();
        int nameW = attackNameWidth();
        int colW = (formW - PAD * 2 - nameW - 26) / COLUMNS.length;
        for (int a = 0; a < attacks(d); a++) {
            int ry = top + 12 + a * ROW;
            String base = "attacks." + a + ".";
            boolean on = d.bool(base + "enabled");
            screen.add(new UiButton(formX + PAD + nameW, ry, 22, 16, Component.literal(on ? "✔" : "✖"), () -> {
                d.toggle(base + "enabled");
                screen.relayout();
            }).accent(on ? Theme.HEAL : Theme.DANGER).selected(on).tooltipText(Component.translatable(
                    "arcadia_dungeon.admin.content.enabled_tip")));
            for (int c = 0; c < COLUMNS.length; c++) {
                String path = base + COLUMNS[c];
                box(formX + PAD + nameW + 26 + c * colW, ry, colW - 3, d.get(path), 6, Component.empty(),
                        v -> d.set(path, v));
            }
        }
        int by = y + h - PAD - 16;
        int bx = formX + formW - PAD - 128;
        // Modèle de l'Atelier qui habille l'ennemi ; vide : son modèle d'origine.
        box(formX + PAD + modelLabelWidth(), by, MODEL_BOX, d.get("model"), 32,
                Component.translatable("arcadia_dungeon.admin.content.model_hint"), v -> d.set("model", v.strip()));
        // Échelle et boîte de collision (largeur, hauteur) : seulement avec un modèle personnalisé.
        for (int i = 0; i < AdminNpcsView.BODY.length; i++) {
            String path = AdminNpcsView.BODY[i][0];
            String shown = d.get(path);
            box(formX + PAD + modelLabelWidth() + MODEL_BOX + 3 + i * BODY_BOX, by, BODY_BOX - 3,
                    shown.isEmpty() ? (i == 0 ? "1" : "0") : shown, 6, Component.translatable(
                            "arcadia_dungeon.admin.content.body." + AdminNpcsView.BODY[i][1] + "_tip"),
                    v -> d.set(path, v));
        }
        screen.add(new UiButton(bx - 40, by, 36, 16, Component.translatable("arcadia_dungeon.admin.content.clear",
                state.tests()), () -> HubScreen.send(ContentAction.of(ContentAction.CLEAR_TESTS)))
                .enabled(state.tests() > 0).tooltipText(Component.translatable(
                        "arcadia_dungeon.admin.content.clear_tip")));
        screen.add(new UiButton(bx, by, 128, 16, Component.translatable("arcadia_dungeon.admin.content.spawn"),
                this::spawnTest).accent(Theme.WARM).tooltipText(Component.translatable(
                "arcadia_dungeon.admin.content.spawn_tip")));
    }

    private int modelLabelWidth() {
        return font().width(Component.translatable("arcadia_dungeon.admin.content.model")) + 6;
    }

    /**
     * Ce que donnera le modèle saisi sur cet ennemi : inconnu (repli sur l'origine), animations codées jouées, ou
     * pose de repos avec les os qui manquent.
     */
    public static Component modelNote(String enemy, String model) {
        if (model.isEmpty()) {
            return Component.translatable("arcadia_dungeon.admin.content.model.origin");
        }
        com.arcadia.dungeon.core.model.ModelDefinition definition =
                com.arcadia.dungeon.client.model.ModelLibrary.definition(model);
        if (definition == null) {
            return Component.translatable("arcadia_dungeon.admin.content.model.unknown");
        }
        List<String> missing = com.arcadia.dungeon.client.model.ModelLibrary.missingBones(
                enemy.substring(enemy.indexOf(':') + 1), definition);
        return missing.isEmpty() ? Component.translatable("arcadia_dungeon.admin.content.model.animated")
                : Component.translatable("arcadia_dungeon.admin.content.model.frozen", String.join(", ", missing));
    }

    private int attackTop() {
        return y + 20 + 2 * STEP + 6;
    }

    private int attackNameWidth() {
        return Math.max(56, (formW - PAD * 2) / 7);
    }

    @Override
    void renderForm(GuiGraphics g, ContentState state, AdminContentDraft d, int mouseX, int mouseY) {
        int cw = statsWidth() / 4;
        int sx = formX + PAD;
        for (int i = 0; i < STATS.length; i++) {
            label(g, Component.translatable("arcadia_dungeon.admin.content.stat." + STATS[i][1]),
                    sx + (i % 4) * cw, y + 20 + (i / 4) * STEP, cw / 2 - 2);
        }
        int my = y + h - PAD - 16;
        String model = d.get("model").strip();
        Draw.line(g, font(), Component.translatable("arcadia_dungeon.admin.content.model"), formX + PAD, my + 4,
                modelLabelWidth(), Theme.TEXT_FAINT);
        int noteX = formX + PAD + modelLabelWidth() + MODEL_BOX + 6 + AdminNpcsView.BODY.length * BODY_BOX;
        boolean bad = !model.isEmpty() && com.arcadia.dungeon.client.model.ModelLibrary.definition(model) == null;
        Draw.line(g, font(), modelNote(d.id, model), noteX, my + 4, formX + formW - PAD - 128 - 44 - noteX,
                bad ? Theme.DANGER : Theme.TEXT_FAINT);
        int px = formX + formW - PAD - PREVIEW;
        int pyTop = y + 18;
        int previewH = attackTop() - pyTop - 4;
        g.fill(px, pyTop, px + PREVIEW, pyTop + previewH, Theme.alpha(Theme.INK, 0.55f));
        Draw.hairline(g, px, pyTop + previewH - 1, PREVIEW, Theme.COPPER_DIM);
        EntityPreview.render(g, d.id, px, pyTop, PREVIEW, previewH);
        int top = attackTop();
        int nameW = attackNameWidth();
        int colW = (formW - PAD * 2 - nameW - 26) / COLUMNS.length;
        Draw.hairline(g, formX + PAD, top - 3, formW - PAD * 2, Theme.COPPER_FAINT);
        Draw.line(g, font(), Component.translatable("arcadia_dungeon.admin.content.attack"), formX + PAD, top, nameW,
                Theme.TEXT_FAINT);
        for (int c = 0; c < COLUMNS.length; c++) {
            Draw.line(g, font(), Component.translatable("arcadia_dungeon.admin.content.col." + COLUMNS[c]),
                    formX + PAD + nameW + 26 + c * colW, top, colW - 2, Theme.TEXT_FAINT);
        }
        for (int a = 0; a < attacks(d); a++) {
            int ry = top + 12 + a * ROW;
            String id = d.get("attacks." + a + ".id");
            boolean on = d.bool("attacks." + a + ".enabled");
            Draw.line(g, font(), Component.translatable("arcadia_dungeon.admin.content.move." + id), formX + PAD,
                    ry + 4, nameW - 4, on ? Theme.TEXT : Theme.TEXT_FAINT);
        }
    }
}
