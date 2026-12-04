package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.core.fx.FxColorTrack;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEmitter;
import com.arcadia.dungeon.core.fx.FxImage;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxPresets;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Sections repliables du panneau Propriétés pour l'émetteur libre des particules et pour l'image (calque image,
 * particules libres) : forme et direction, mouvement, vie (taille, opacité, couleur de fin), image (forme intégrée
 * ou motif peint, planche, cadence, mélange, orientation) et le bouton qui ouvre l'éditeur d'image.
 */
final class AtelierFxEmit {

    private static final int ROW = AtelierFxUi.ROW;
    private static final List<String> EMITTER = List.of("pitch", "yaw", "spread", "outward", "burst");
    private static final List<String> MOTION = List.of("speed_var", "drag", "spin", "spin_var");
    private static final List<String> LIFE = List.of("life_var", "size_var", "size_end", "fade_in", "fade_out");
    private final AtelierFxProps props;
    private final AtelierFx fx;
    private final AtelierScreen s;

    AtelierFxEmit(AtelierFxProps props, AtelierFx fx) {
        this.props = props;
        this.fx = fx;
        this.s = fx.s;
    }

    /** Sections de l'émetteur et de l'image du calque, s'il en a ; rend le y suivant. */
    int draw(GuiGraphics g, int x, int y, int w, FxLayer l, AtelierFxProps.Edit edit, boolean on, FxEffect e) {
        if (l.free()) {
            FxEmitter em = l.emitterOrDefault();
            y = fold(g, x, y, w, "emitter");
            if (AtelierFxUi.open("emitter")) {
                y = choose(g, x, y, w, "shape", FxEmitter.SHAPES, em.shape(), on,
                        v -> edit.run(s.t("fx.emitter.shape"), "", c -> FxEdit.emitter(c, c.emitterOrDefault()
                                .with("shape", v))));
                y = numbers(g, x, y, w, l, EMITTER, edit, on);
            }
            y = fold(g, x, y, w, "motion");
            if (AtelierFxUi.open("motion")) {
                y = numbers(g, x, y, w, l, MOTION, edit, on);
            }
            y = fold(g, x, y, w, "life");
            if (AtelierFxUi.open("life")) {
                y = numbers(g, x, y, w, l, LIFE, edit, on);
                if (on) {
                    y = props.text(g, x, y, w, "color_end", s.t("fx.emitter.color_end"), em.colorEnd() == 0 ? ""
                            : FxColorTrack.format(em.colorEnd()));
                }
            }
        }
        // Une forme n'a la section Image que texturée (sinon : lumière unie).
        if (l.imaged() && (l.type != FxLayerType.SHAPE || l.image != null)) {
            y = fold(g, x, y, w, "image");
            if (AtelierFxUi.open("image")) {
                y = image(g, x, y, w, l, edit, on, e);
            }
        }
        return y;
    }

    private int fold(GuiGraphics g, int x, int y, int w, String key) {
        return AtelierFxUi.fold(s, g, x, y + 2, w, key, s.t("fx.section." + key), props.row(y + 2));
    }

    private int numbers(GuiGraphics g, int x, int y, int w, FxLayer l, List<String> names, AtelierFxProps.Edit edit,
                        boolean on) {
        FxEmitter em = l.emitterOrDefault();
        for (FxPresets.Param p : FxEmitter.NUMBERS) {
            if (!names.contains(p.name())) {
                continue;
            }
            String label = s.t("fx.emitter." + p.name());
            String name = p.name();
            y = props.slider(g, x, y, w, "e:" + name, label, em.number(name), p.min(), p.max(),
                    p.integer() ? Math.max(4, p.max() - p.min()) : p.max() - p.min(), p.integer(),
                    v -> edit.run(label, "e:" + name, c -> FxEdit.emitter(c, c.emitterOrDefault().with(name, v))), on);
        }
        return y;
    }

    private int image(GuiGraphics g, int x, int y, int w, FxLayer l, AtelierFxProps.Edit edit, boolean on,
                      FxEffect e) {
        FxImage img = l.imageOrDefault();
        // Source : une forme intégrée ou un motif peint de l'effet.
        List<String> values = new ArrayList<>(FxImage.SPRITES);
        for (int i = 0; i < e.motifs().size(); i++) {
            values.add("#" + i);
        }
        String current = img.motif() >= 0 ? "#" + img.motif() : img.sprite();
        y = choose(g, x, y, w, "source", values, current, on, v -> edit.run(s.t("fx.image.source"), "",
                c -> FxEdit.image(c, v.startsWith("#") ? c.imageOrDefault().with("motif", Integer.parseInt(
                        v.substring(1))) : c.imageOrDefault().with("sprite", v))));
        if (img.motif() >= 0) {
            for (FxPresets.Param p : FxImage.NUMBERS) {
                if (p.name().equals("motif")) {
                    continue;
                }
                String label = s.t("fx.image." + p.name());
                String name = p.name();
                float hi = name.equals("frames") ? img.cols() * img.rows() : p.max();
                y = props.slider(g, x, y, w, "i:" + name, label, img.number(name), p.min(), hi,
                        p.integer() ? Math.max(4, hi - p.min()) : hi - p.min(), p.integer(),
                        v -> edit.run(label, "i:" + name, c -> FxEdit.image(c, c.imageOrDefault().with(name, v))),
                        on);
            }
        }
        if (props.row(y) && on) {
            String[] names = {s.t("fx.image.blend.additive"), s.t("fx.image.blend.normal")};
            y = AtelierFxUi.segments(s, g, x, y, w, s.t("fx.image.blend"), names, null, img.additive() ? 0 : 1,
                    i -> edit.run(s.t("fx.image.blend"), "", c -> FxEdit.image(c, c.imageOrDefault().with("blend",
                            FxImage.BLENDS.get(i)))));
        } else {
            y += ROW;
        }
        if (l.type == FxLayerType.PARTICLES) {
            if (img.motif() >= 0 && props.row(y) && on) {
                y = AtelierFxUi.toggle(s, g, x, y, w, "fx.image.random", s.t("fx.image.random"), img.random(),
                        () -> edit.run(s.t("fx.image.random"), "", c -> FxEdit.image(c, c.imageOrDefault()
                                .with("random", c.imageOrDefault().random() ? "off" : "on"))));
            }
            FxEmitter em = l.emitterOrDefault();
            y = choose(g, x, y, w, "facing", FxEmitter.FACINGS, em.facing(), on, v -> edit.run(
                    s.t("fx.emitter.facing"), "", c -> FxEdit.emitter(c, c.emitterOrDefault().with("facing", v))));
            if (em.facing().equals("velocity")) {
                y = numbers(g, x, y, w, l, List.of("stretch"), edit, on);
            }
        }
        if (props.row(y) && on) {
            y = AtelierFxUi.toggle(s, g, x, y, w, "fx.image.paint", s.t("fx.image.paint"), false,
                    () -> AtelierFxTry.paintImage(s, fx.draft(), fx.draft().layer));
        }
        return y;
    }

    /** Rangée de choix : libellé traduit, liste traduite à l'ouverture. */
    private int choose(GuiGraphics g, int x, int y, int w, String name, List<String> values, String value,
                       boolean on, Consumer<String> set) {
        if (!props.row(y)) {
            return y + ROW;
        }
        String key = "fx." + (name.equals("source") ? "image" : "emitter") + "." + name;
        String label = s.t(key);
        List<String> shown = values.stream().map(v -> v.startsWith("#") ? s.t("fx.param.motif") + v.substring(1)
                : s.t("fx." + name + "." + v)).toList();
        int at = values.indexOf(value);
        Runnable open = () -> s.popup(key, shown, picked -> set.accept(values.get(shown.indexOf(picked))));
        return AtelierFxUi.choice(s, g, x, y, w, "fxchoose:" + name, label, at < 0 ? value : shown.get(at),
                on ? open : () -> { });
    }

    /** Couleur de fin de vie tapée (#RRGGBB, #AARRGGBB, vide : aucune). */
    void colorEnd(String value) {
        Draft d = fx.draft();
        if (!value.isBlank() && FxColorTrack.parse(value.strip()) == null) {
            s.say("bad_number", AtelierTheme.DANGER);
            return;
        }
        props.layerEdit(d, d.layer, s.t("fx.emitter.color_end"), c -> FxEdit.emitter(c, c.emitterOrDefault()
                .with("color_end", value.strip())));
    }
}
