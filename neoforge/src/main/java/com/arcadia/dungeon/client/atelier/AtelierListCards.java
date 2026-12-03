package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.model.ModelDefinition;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** Dessin des cartes et de la barre d'état de l'accueil de l'Atelier ({@link AtelierListScreen}). */
final class AtelierListCards {

    private static final String K = "arcadia_dungeon.atelier.";
    private static final int SIDE = 8, NAME = 16;
    private static final float YAW = 215, YAW_HOVER = 28;

    private AtelierListCards() {}

    /** Dessine une carte ; rend vrai si son nom est coupé (l'accueil le montre alors en info-bulle). */
    static boolean card(GuiGraphics g, Font font, AtelierThumbs thumbs, AtelierUi.Fades fades, String id, int index,
                        boolean chosen, boolean draft, int x, int y, int w, int h, boolean over, int clipY, int clipH,
                        int screenW, int screenH) {
        float hover = fades.get("card." + id, over);
        AtelierUi.glass(g, x, y, w, h);
        // Puits de la vignette : dégradé d'encre, plus clair vers le sol.
        int tx = x + 1, ty = y + 1, tw = w - 2, th = h - NAME - 1;
        g.fillGradient(tx, ty, tx + tw, ty + th, AtelierTheme.INK, AtelierTheme.INK_LOW);
        g.fillGradient(tx, ty + th * 2 / 3, tx + tw, ty + th, 0x00FFD08A, AtelierTheme.PANEL_LIGHT);

        AtelierThumbs.Thumb thumb = thumbs.get(id, draft);
        if (thumb != null && thumb.mesh != null && ty + th > clipY && ty < clipY + clipH) {
            thumbs.draw(g, thumb, tx, ty, tw, th, YAW + YAW_HOVER * hover, screenW, screenH);
        } else {
            // En attente de son maillage (icône qui respire) ou modèle sans donnée lisible (avertissement).
            boolean missing = thumb != null;
            float pulse = 0.35f + 0.25f * (float) Math.sin(System.currentTimeMillis() / 220.0 + index);
            AtelierIcons.draw(g, missing ? AtelierIcons.WARNING : AtelierIcons.CUBE, tx + tw / 2 - 8, ty + th / 2 - 8,
                    16, AtelierTheme.alpha(AtelierTheme.TEXT_DIM, missing ? 0.6f : pulse));
        }

        // Pastille d'état, en haut à gauche de la vignette.
        boolean changed = ModelLibrary.overridden(id);
        String state = AtelierUi.fit(font, I18n.get(K + "state." + (draft ? "draft" : changed ? "changed"
                : "default")), tw - 12);
        int tone = draft ? AtelierTheme.AMBER : changed ? AtelierTheme.ARCANE : AtelierTheme.TEXT_DIM;
        int bw = font.width(state) + 8;
        AtelierUi.soft(g, tx + 3, ty + 3, bw, 11, AtelierTheme.WELL);
        if (draft || changed) {
            AtelierUi.soft(g, tx + 3, ty + 3, bw, 11, AtelierTheme.alpha(tone, 0.2f));
            AtelierUi.edge(g, tx + 3, ty + 3, bw, 11, AtelierTheme.alpha(tone, 0.7f), AtelierTheme.alpha(tone, 0.3f));
        }
        g.drawString(font, state, tx + 7, ty + 5, tone, false);

        // Rangée du nom.
        int ny = y + h - NAME;
        g.fill(tx, ny, tx + tw, ny + 1, AtelierTheme.SEPARATOR);
        if (chosen) {
            g.fill(tx, ny + 1, tx + tw, y + h - 1, AtelierTheme.ARCANE_ROW);
            g.fill(tx, ny + 1, tx + 2, y + h - 1, AtelierTheme.ARCANE);
        }
        boolean cut = font.width(id) > tw - 10;
        AtelierUi.label(g, font, id, tx + 5, ny + 1, tw - 10, NAME - 1,
                chosen || hover > 0.5f ? AtelierTheme.TEXT : AtelierTheme.mix(AtelierTheme.TEXT_DIM,
                        AtelierTheme.TEXT, 0.5f));

        // États : survol en ambre (lueur et filet cuivré plein), choix en bleu arcane.
        if (hover > 0.01f) {
            AtelierUi.soft(g, x, y, w, h, AtelierTheme.alpha(AtelierTheme.AMBER, 0.07f * hover));
            AtelierUi.edge(g, x, y, w, h, AtelierTheme.alpha(AtelierTheme.BRONZE, hover),
                    AtelierTheme.alpha(AtelierTheme.EDGE_TOP, hover));
        }
        if (chosen) {
            AtelierUi.edge(g, x, y, w, h, AtelierTheme.ARCANE_EDGE, AtelierTheme.alpha(AtelierTheme.ARCANE_EDGE, 0.6f));
        }
        return cut;
    }

    /** Barre d'état de l'accueil : aide des touches à gauche, modèle choisi et ses nombres à droite. */
    private static String namedId = "", named = "";

    static void status(GuiGraphics g, Font font, String selected, int width, int height) {
        int y = height - AtelierTheme.STATUS;
        g.fill(0, y, width, height, AtelierTheme.HEADER);
        g.fill(0, y, width, y + 1, AtelierTheme.SEPARATOR);
        String right = "";
        if (!selected.isEmpty()) {
            ModelDefinition model = ModelLibrary.definition(selected);
            if (!selected.equals(namedId)) { // nom affiché lu une fois par sélection, pas à chaque image
                String label = ModelLibrary.label(selected);
                namedId = selected;
                named = label.isEmpty() || label.equals(selected) ? selected : label + " (" + selected + ")";
            }
            right = model == null ? named : named + "  ·  " + I18n.get(K + "counts", model.bones().size(),
                    model.cubeCount(), model.textureWidth(), model.textureHeight());
        }
        int rightW = Math.min(font.width(right), width * 3 / 5);
        if (!right.isEmpty()) {
            AtelierUi.label(g, font, right, width - SIDE - rightW, y + 1, rightW, AtelierTheme.STATUS - 1,
                    AtelierTheme.TEXT);
        }
        AtelierUi.label(g, font, I18n.get(K + "list.hint"), SIDE, y + 1,
                Math.max(0, width - 2 * SIDE - rightW - 12), AtelierTheme.STATUS - 1, AtelierTheme.TEXT_DIM);
    }
}
