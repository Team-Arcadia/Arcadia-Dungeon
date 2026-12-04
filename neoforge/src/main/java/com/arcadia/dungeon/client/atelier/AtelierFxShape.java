package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxImage;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxPresets;
import com.arcadia.dungeon.core.fx.FxShape;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * Formes en volume et modèles dans le mode Effets : sections « Forme » (forme intégrée ou modèle de l'Atelier,
 * texture qui défile et ses répétitions) et « Rotation et copies » (inclinaisons, rotations sur trois axes,
 * croissance, copies en cercle ou en ligne) du panneau Propriétés. Les réglages numériques s'appellent
 * {@code s:<nom>} (curseurs, saisie, outil MCP {@code atelier_fx_set}).
 */
final class AtelierFxShape {

    private static final int ROW = AtelierFxUi.ROW;
    private static final List<String> LOOK = List.of("sides", "tile_u", "tile_v", "scroll_u", "scroll_v");
    private static final List<String> MOTION = List.of("tilt_x", "tilt_z", "spin_x", "spin_y", "spin_z", "grow",
            "count", "spacing", "stagger");
    /** Image posée quand on texture une forme : alvéoles, qui se répètent bien autour d'un volume. */
    static final FxImage TEXTURE = FxImage.DEFAULT.with("sprite", "hex");
    private final AtelierFxProps props;
    private final AtelierScreen s;

    AtelierFxShape(AtelierFxProps props, AtelierFx fx) {
        this.props = props;
        this.s = fx.s;
    }

    /** Sections d'un calque forme ou modèle ; rend le y suivant. */
    int draw(GuiGraphics g, int x, int y, int w, FxLayer l, AtelierFxProps.Edit edit, boolean on) {
        if (l.shape == null) {
            return y;
        }
        boolean model = l.type == FxLayerType.MODEL;
        y = fold(g, x, y, w, "shape");
        if (AtelierFxUi.open("shape")) {
            if (model) {
                y = modelRow(g, x, y, w, l, edit, on);
            } else {
                y = choose(g, x, y, w, "form", FxShape.FORMS, l.shape.form, on, v -> edit.run(s.t("fx.shape.form"),
                        "", c -> FxEdit.shape(c, c.shape.with("form", v))));
                if (props.row(y) && on) {
                    String label = s.t("fx.shape.texture");
                    y = AtelierFxUi.toggle(s, g, x, y, w, "fx.shape.texture", label, l.image != null,
                            () -> edit.run(label, "", c -> FxEdit.image(c, c.image == null ? TEXTURE : null)));
                } else {
                    y += ROW;
                }
                for (String name : LOOK) {
                    if (name.equals("sides") || l.image != null) {
                        y = number(g, x, y, w, l, name, edit, on);
                    }
                }
            }
        }
        y = fold(g, x, y, w, "spin");
        if (AtelierFxUi.open("spin")) {
            for (String name : MOTION) {
                if (l.shape.count() > 1 || !(name.equals("spacing") || name.equals("stagger"))) {
                    y = number(g, x, y, w, l, name, edit, on);
                }
                if (name.equals("count") && l.shape.count() > 1) {
                    y = choose(g, x, y, w, "array", FxShape.ARRAYS, l.shape.array, on, v -> edit.run(
                            s.t("fx.shape.array"), "", c -> FxEdit.shape(c, c.shape.with("array", v))));
                }
            }
        }
        return y;
    }

    private int number(GuiGraphics g, int x, int y, int w, FxLayer l, String name, AtelierFxProps.Edit edit,
                       boolean on) {
        FxPresets.Param p = FxShape.NUMBERS.stream().filter(n -> n.name().equals(name)).findFirst().orElseThrow();
        String label = s.t("fx.shape." + name);
        return props.slider(g, x, y, w, "s:" + name, label, l.shape.number(name), p.min(), p.max(),
                p.integer() ? Math.max(4, p.max() - p.min()) : p.max() - p.min(), p.integer(),
                v -> edit.run(label, "s:" + name, c -> FxEdit.shape(c, c.shape.with(name, v))), on);
    }

    /** Modèle affiché : ceux que ce client connaît (par défaut du mod, puis publiés). */
    private int modelRow(GuiGraphics g, int x, int y, int w, FxLayer l, AtelierFxProps.Edit edit, boolean on) {
        if (!props.row(y)) {
            return y + ROW;
        }
        String label = s.t("fx.shape.model");
        boolean known = ModelLibrary.exists(l.shape.model);
        String shown = known ? l.shape.model : l.shape.model + " (" + s.t("fx.shape.unknown") + ")";
        Runnable open = () -> s.popup("fx.shape.model", models(), v -> edit.run(label, "",
                c -> FxEdit.shape(c, c.shape.with("model", v))));
        return AtelierFxUi.choice(s, g, x, y, w, "fxchoose:model", label, shown, on ? open : () -> { });
    }

    static List<String> models() {
        List<String> out = new ArrayList<>(ModelLibrary.customIds());
        out.addAll(ModelLibrary.ids());
        out.removeIf(id -> !FxShape.modelId(id));
        return out;
    }

    private int choose(GuiGraphics g, int x, int y, int w, String name, List<String> values, String value,
                       boolean on, java.util.function.Consumer<String> set) {
        if (!props.row(y)) {
            return y + ROW;
        }
        String key = "fx.shape." + name;
        String label = s.t(key);
        List<String> shown = values.stream().map(v -> s.t(key + "." + v)).toList();
        int at = values.indexOf(value);
        Runnable open = () -> s.popup(key, shown, picked -> set.accept(values.get(shown.indexOf(picked))));
        return AtelierFxUi.choice(s, g, x, y, w, "fxchoose:" + name, label, at < 0 ? value : shown.get(at),
                on ? open : () -> { });
    }

    private int fold(GuiGraphics g, int x, int y, int w, String key) {
        return AtelierFxUi.fold(s, g, x, y + 2, w, key, s.t("fx.section." + key), props.row(y + 2));
    }
}
