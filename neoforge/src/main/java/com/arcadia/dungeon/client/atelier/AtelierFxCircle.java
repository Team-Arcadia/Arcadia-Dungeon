package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxPresets;
import com.arcadia.dungeon.core.fx.FxProp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Assembleur de cercle du mode Effets : le cercle magique vu de dessus à l'instant lu (anneaux, runes, polygones et
 * étoiles, glyphes, motifs peints, arcs), une rangée d'icônes pour ajouter chaque pièce, et la main sur la vue : un
 * clic près d'une pièce la choisit, glisser règle son rayon.
 */
final class AtelierFxCircle {

    private static final int[] ICONS = {AtelierIcons.RING, AtelierIcons.RING_DASH, AtelierIcons.RUNES,
            AtelierIcons.POLYGON, AtelierIcons.STAR, AtelierIcons.GLYPHS, AtelierIcons.MOTIF, AtelierIcons.ARC};
    private static final String[] PIECES = {"ring", "ring_dash", "runes", "polygon", "star", "glyphs", "motif",
            "arc"};
    private final AtelierFx fx;
    private final AtelierScreen s;

    AtelierFxCircle(AtelierFx fx) {
        this.fx = fx;
        this.s = fx.s;
    }

    void draw(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        Draft d = fx.draft();
        int bx = x + 2;
        for (int i = 0; i < ICONS.length && bx + 15 <= x + w; i++) {
            String piece = PIECES[i];
            bx = s.ui.iconButton(g, bx, y + 2, 14, ICONS[i], s.t("fx.piece." + piece), false, () -> add(piece));
        }
        FxLayer sel = d.selected();
        if (sel != null && sel.type == FxLayerType.MOTIF && bx + 19 <= x + w) {
            s.ui.iconButton(g, bx + 4, y + 2, 14, AtelierIcons.BRUSH, s.t("fx.motif.paint"), false,
                    () -> AtelierFxTry.paintMotif(s, d, sel.params.motif()));
        }
        int top = y + 19, size = Math.min(w - 4, h - 21);
        if (size < 24) {
            return;
        }
        int cx = x + w / 2, cy = top + size / 2;
        AtelierUi.soft(g, cx - size / 2, top, size, size, AtelierTheme.alpha(AtelierTheme.INK_LOW, 0.9f));
        FxEffect e = d.effect();
        float max = 0.5f;
        for (FxLayer l : e.layers()) {
            if (shown(l)) {
                max = Math.max(max, l.peak(FxProp.SIZE) + l.peak(FxProp.WIDTH) / 2);
            }
        }
        float scale = (size / 2f - 6) / max;
        // Repères : axes et cercle d'un bloc.
        g.fill(cx - size / 2 + 2, cy, cx + size / 2 - 2, cy + 1, AtelierTheme.alpha(AtelierTheme.SEPARATOR, 0.7f));
        g.fill(cx, top + 2, cx + 1, top + size - 2, AtelierTheme.alpha(AtelierTheme.SEPARATOR, 0.7f));
        AtelierFxUi.circle(g, cx + 0.5f, cy + 0.5f, scale, 0, 360, 48, 0.6f, 1, AtelierTheme.alpha(AtelierTheme.TEXT_OFF,
                0.5f));
        for (int i = 0; i < e.layers().size(); i++) {
            FxLayer l = e.layers().get(i);
            if (shown(l) && !d.flag(i, AtelierFxSession.HIDDEN)) {
                piece(g, cx + 0.5f, cy + 0.5f, scale, l, i == d.layer, d);
            }
        }
        int half = size / 2;
        s.ui.hot(cx - half, top, size, size, "fxcircle", () -> grab(cx, cy, scale), s.t("fx.circle.grab"), "");
    }

    /** Pièces du cercle : formes plates et arcs. */
    private static boolean shown(FxLayer l) {
        return l.type.kind == FxLayerType.Kind.CIRCLE || l.type == FxLayerType.ARC;
    }

    private void piece(GuiGraphics g, float cx, float cy, float scale, FxLayer l, boolean selected, Draft d) {
        float local = Math.max(0, Math.min(l.span() - 0.01f, fx.time() - l.start));
        boolean live = fx.time() >= l.start && fx.time() < l.end;
        float r = l.prop(FxProp.SIZE, local) * scale;
        float width = Math.max(1, Math.min(4, l.prop(FxProp.WIDTH, local) * scale));
        float rot = l.prop(FxProp.ROTATION, local) - 90;
        float progress = Math.max(0, Math.min(1, l.prop(FxProp.PROGRESS, local)));
        float opacity = Math.max(live ? 0.35f : 0.15f, Math.min(1, l.prop(FxProp.OPACITY, local)));
        int argb = AtelierTheme.alpha(0xFF000000 | l.color(local), opacity);
        if (selected) {
            AtelierFxUi.circle(g, cx, cy, r, 0, 360, 64, 0, width + 2.5f, AtelierTheme.alpha(AtelierTheme.AMBER, 0.45f));
        }
        switch (l.type) {
            case RING -> AtelierFxUi.circle(g, cx, cy, r, rot, 360 * progress, Math.max(8,
                    Math.min(96, Math.round(l.params.segments() * progress))), l.params.dash(), width, argb);
            case ARC -> AtelierFxUi.circle(g, cx, cy, r, rot, l.params.sweep() * progress, Math.max(4,
                    l.params.segments()), 0, width, argb);
            case RUNES, GLYPHS -> {
                int n = l.type == FxLayerType.RUNES ? l.params.count() : Math.max(1, l.params.text().length());
                int shownCount = Math.round(n * progress);
                float rs = Math.max(1.5f, Math.min(5, l.prop(FxProp.WIDTH, local) * scale * 0.5f));
                for (int k = 0; k < shownCount; k++) {
                    double a = Math.toRadians(rot + 360.0 * k / n);
                    float px = cx + (float) Math.cos(a) * r, py = cy + (float) Math.sin(a) * r;
                    if (l.type == FxLayerType.GLYPHS) {
                        String c = String.valueOf(l.params.text().charAt(k));
                        g.drawString(s.font(), c, Math.round(px - s.font().width(c) / 2f), Math.round(py - 4),
                                argb, false);
                    } else {
                        AtelierFxUi.line(g, px - rs, py, px + rs, py, rs, argb);
                        AtelierFxUi.line(g, px, py - rs, px, py + rs, 1, argb);
                    }
                }
            }
            case POLYGON -> {
                int n = l.params.sides(), step = l.params.step();
                int edges = Math.round(n * progress);
                for (int k = 0; k < edges; k++) {
                    double a0 = Math.toRadians(rot + 360.0 * (k * step % n) / n);
                    double a1 = Math.toRadians(rot + 360.0 * ((k + 1) * step % n) / n);
                    AtelierFxUi.line(g, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r,
                            cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, width, argb);
                }
            }
            case MOTIF -> motif(g, cx, cy, r, rot + 90, argb, d, l.params.motif());
            default -> {
            }
        }
    }

    private void motif(GuiGraphics g, float cx, float cy, float r, float rot, int argb, Draft d, int index) {
        ResourceLocation texture = d.compiled().motifTexture(index);
        if (texture == null || r < 2) {
            AtelierFxUi.circle(g, cx, cy, r, 0, 360, 24, 0.5f, 1, argb);
            return;
        }
        g.flush();
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(rot));
        RenderSystem.enableBlend();
        g.setColor((argb >> 16 & 0xFF) / 255f, (argb >> 8 & 0xFF) / 255f, (argb & 0xFF) / 255f, (argb >>> 24) / 255f);
        int half = Math.round(r);
        g.blit(texture, -half, -half, half * 2, half * 2, 0, 0, 1, 1, 1, 1);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    /** Clic dans la vue : choisit la pièce dont le rayon est le plus proche, puis glisser règle ce rayon. */
    private void grab(int cx, int cy, float scale) {
        Draft d = fx.draft();
        double dist = Math.hypot(s.mouseX() - cx, s.mouseY() - cy);
        int best = -1;
        double gap = 7;
        for (int i = 0; i < d.effect().layers().size(); i++) {
            FxLayer l = d.effect().layers().get(i);
            if (!shown(l) || d.flag(i, AtelierFxSession.HIDDEN)) {
                continue;
            }
            float local = Math.max(0, Math.min(l.span() - 0.01f, fx.time() - l.start));
            double off = Math.abs(l.prop(FxProp.SIZE, local) * scale - dist);
            if (off < gap) {
                gap = off;
                best = i;
            }
        }
        if (best < 0) {
            return;
        }
        int index = best;
        fx.panels.select(index);
        d.prop = FxProp.SIZE;
        if (d.flag(index, AtelierFxSession.LOCKED)) {
            return;
        }
        fx.begin((mx, my) -> {
            float size = (float) (Math.hypot(mx - cx, my - cy) / scale);
            FxLayer l = d.effect().layers().get(index);
            float local = Math.max(0, Math.min(l.span(), fx.time() - l.start));
            d.change(s.t("fx.prop.size"), "circle:" + index, ef -> FxEdit.setLayer(ef, index,
                    FxEdit.value(ef.layers().get(index), FxProp.SIZE, local, Math.round(size * 100) / 100f)));
        });
    }

    /** Ajoute une pièce au cercle : calque de départ réglé pour aller avec les pièces déjà là. */
    private void add(String piece) {
        FxLayerType type = switch (piece) {
            case "ring", "ring_dash" -> FxLayerType.RING;
            case "polygon", "star" -> FxLayerType.POLYGON;
            default -> FxLayerType.of(piece);
        };
        fx.panels.addLayer(type);
        Draft d = fx.draft();
        FxLayer l = d.selected();
        if (l == null || l.type != type) {
            return;
        }
        int index = d.layer;
        if (piece.equals("ring_dash")) {
            d.change(s.t("fx.piece." + piece), "", ef -> FxEdit.setLayer(ef, index, FxEdit.params(l,
                    FxPresets.param(l.params, type, "dash", 0.5f))));
        } else if (piece.equals("star")) {
            d.change(s.t("fx.piece." + piece), "", ef -> FxEdit.setLayer(ef, index, FxEdit.params(l,
                    FxPresets.param(FxPresets.param(l.params, type, "sides", 5), type, "step", 2))));
        } else if (piece.equals("polygon")) {
            d.change(s.t("fx.piece." + piece), "", ef -> FxEdit.setLayer(ef, index, FxEdit.params(l,
                    FxPresets.param(l.params, type, "step", 1))));
        }
    }
}
