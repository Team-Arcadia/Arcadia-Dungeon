package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.client.fx.FxPreview;
import com.arcadia.dungeon.core.fx.FxCompose;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerPresets;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxPresets;
import com.arcadia.dungeon.core.fx.FxSpawn;
import com.arcadia.dungeon.core.fx.FxZone;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lot FX3 dans le mode Effets : sections « Zone » (annonce d'attaque : forme, ouverture, fond, liseré, trou),
 * « Effet lancé » (quel effet, au début ou à l'arrivée) et « Contexte » (échelle liée au rayon ou à la portée de
 * l'action, contexte simulé par l'aperçu) du panneau Propriétés ; préréglages par calque dans « Ajouter un calque »
 * ({@link AtelierFxPresets}) ; vérification de la composition d'après les effets connus du client.
 */
final class AtelierFxCompose {

    private static final int ROW = AtelierFxUi.ROW;
    private static final List<String> ZONE_NUMBERS = List.of("angle", "base", "edge", "inner", "segments");
    private final AtelierFxProps props;
    private final AtelierFx fx;
    private final AtelierScreen s;

    AtelierFxCompose(AtelierFxProps props, AtelierFx fx) {
        this.props = props;
        this.fx = fx;
        this.s = fx.s;
    }

    /**
     * Refus de composition du brouillon {@code id} d'après les effets que ce client connaît (livrés, publiés), ou
     * chaîne vide : cycle, profondeur, budget de l'arbre, effet lancé inconnu.
     */
    static String composition(String id, FxEffect effect) {
        if (FxCompose.children(effect).isEmpty()) {
            return "";
        }
        Map<String, FxCompose.Node> library = new HashMap<>();
        for (String known : FxLibrary.ids()) {
            FxLibrary.Compiled compiled = FxLibrary.get(known);
            if (compiled != null) {
                library.put(known, FxCompose.node(compiled.effect));
            }
        }
        library.put(id, FxCompose.node(effect));
        return FxCompose.check(library, id, true);
    }

    /** Case « Étirer sur la durée de l'action » de la section Effet ; rend le y suivant. */
    int fitTime(GuiGraphics g, int x, int y, int w, FxEffect e) {
        if (!props.row(y)) {
            return y + ROW;
        }
        Draft d = fx.draft();
        return AtelierFxUi.toggle(s, g, x, y, w, "fx.fit_time", s.t("fx.fit_time"), e.fitTime(),
                () -> d.change(s.t("fx.fit_time"), "", ef -> FxEdit.fitTime(ef, !ef.fitTime())));
    }

    /** Sections du calque choisi ; rend le y suivant. */
    int draw(GuiGraphics g, int x, int y, int w, FxLayer l, AtelierFxProps.Edit edit, boolean on) {
        if (l.zone != null) {
            y = fold(g, x, y, w, "zone");
            if (AtelierFxUi.open("zone")) {
                y = choose(g, x, y, w, "zone.form", FxZone.FORMS, l.zone.form(), on, v -> edit.run(
                        s.t("fx.zone.form"), "", c -> FxEdit.extras(c, c.fit, c.zone.with("form", v), null)));
                for (String name : ZONE_NUMBERS) {
                    if (!name.equals("angle") || l.zone.form().equals("cone")) {
                        if (!name.equals("inner") || !l.zone.form().equals("line")) {
                            y = number(g, x, y, w, l, name, edit, on);
                        }
                    }
                }
            }
        }
        if (l.spawn != null) {
            y = fold(g, x, y, w, "spawn");
            if (AtelierFxUi.open("spawn")) {
                y = spawnRow(g, x, y, w, l, edit, on);
                y = choose(g, x, y, w, "spawn.at", FxSpawn.ATS, l.spawn.at(), on, v -> edit.run(
                        s.t("fx.spawn.at"), "", c -> FxEdit.extras(c, c.fit, null, c.spawn.with("at", v))));
            }
        }
        if (l.type.kind == FxLayerType.Kind.SCREEN || l.type.kind == FxLayerType.Kind.AUDIO
                || l.type == FxLayerType.EFFECT) {
            return y;
        }
        y = fold(g, x, y, w, "context");
        if (AtelierFxUi.open("context")) {
            y = choose(g, x, y, w, "fit", FxLayer.FITS, l.fit, on, v -> edit.run(s.t("fx.fit"), "",
                    c -> FxEdit.extras(c, v, c.zone, c.spawn)));
            if (!l.fit.equals("none")) {
                boolean radius = l.fit.equals("radius");
                float value = radius ? FxPreview.contextRadius() : FxPreview.contextRange();
                y = props.slider(g, x, y, w, "ctx:" + l.fit, s.t("fx.context." + l.fit), value, 0, 64, 16, false,
                        v -> FxPreview.context(radius ? v : FxPreview.contextRadius(),
                                radius ? FxPreview.contextRange() : v), true);
            }
        }
        return y;
    }

    private int number(GuiGraphics g, int x, int y, int w, FxLayer l, String name, AtelierFxProps.Edit edit,
                       boolean on) {
        FxPresets.Param p = FxZone.NUMBERS.stream().filter(n -> n.name().equals(name)).findFirst().orElseThrow();
        String label = s.t("fx.zone." + name);
        return props.slider(g, x, y, w, "z:" + name, label, l.zone.number(name), p.min(), p.max(),
                p.integer() ? Math.max(4, p.max() - p.min()) : p.max() - p.min(), p.integer(),
                v -> edit.run(label, "z:" + name, c -> FxEdit.extras(c, c.fit, c.zone.with(name, v), null)), on);
    }

    /** Effet lancé : ceux que ce client connaît, sauf l'effet ouvert. */
    private int spawnRow(GuiGraphics g, int x, int y, int w, FxLayer l, AtelierFxProps.Edit edit, boolean on) {
        if (!props.row(y)) {
            return y + ROW;
        }
        String label = s.t("fx.spawn.fx");
        String self = fx.draft().id;
        boolean known = FxLibrary.get(l.spawn.fx()) != null;
        String shown = known ? l.spawn.fx() : l.spawn.fx() + " (" + s.t("fx.shape.unknown") + ")";
        List<String> ids = new ArrayList<>(FxLibrary.ids());
        ids.remove(self);
        Runnable open = () -> s.popup("fx.spawn.fx", ids, v -> edit.run(label, "",
                c -> FxEdit.extras(c, c.fit, null, c.spawn.with("fx", v))));
        return AtelierFxUi.choice(s, g, x, y, w, "fxchoose:spawn", label, shown, on ? open : () -> { });
    }

    private int choose(GuiGraphics g, int x, int y, int w, String name, List<String> values, String value,
                       boolean on, java.util.function.Consumer<String> set) {
        if (!props.row(y)) {
            return y + ROW;
        }
        String key = "fx." + name;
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

    // ---------------------------------------------------------------- préréglages

    /**
     * Insère un préréglage (livré, ou {@code my:<nom>} personnel) après le calque choisi, en un pas annulable.
     * Rend un refus en texte court, ou une chaîne vide.
     */
    static String insert(AtelierFx fx, String name) {
        Draft d = fx.draft();
        FxEffect e = d.effect();
        int at = Math.max(0, d.layer + 1);
        FxEffect out;
        if (name.startsWith(AtelierFxPresets.MINE)) {
            AtelierFxPresets.Preset preset = AtelierFxPresets.load(name.substring(AtelierFxPresets.MINE.length()));
            if (preset == null) {
                return "unknown personal preset: " + name;
            }
            out = FxLayerPresets.insert(e, at, preset.layer(), preset.motifs());
        } else {
            FxLayer layer = FxLayerPresets.of(name, e.length());
            if (layer == null) {
                return "unknown preset: " + name + " (" + String.join(", ", FxLayerPresets.NAMES) + ", "
                        + AtelierFxPresets.MINE + "<name>)";
            }
            // Nom du calque dans la langue de l'éditeur (« Braises »), pas l'identifiant du préréglage.
            out = FxLayerPresets.insert(e, at, FxEdit.name(layer, fx.s.t("fx.preset." + name)), List.of());
        }
        if (out == null) {
            fx.s.say("fx.layers_full", AtelierTheme.WARNING, FxEffectLimits.MAX_LAYERS);
            return "no room: " + FxEffectLimits.MAX_LAYERS + " layers and " + FxEffectLimits.MAX_MOTIFS
                    + " motifs at most";
        }
        int[] flags = Arrays.copyOf(d.flags, d.flags.length + 1);
        System.arraycopy(d.flags, at, flags, at + 1, d.flags.length - at);
        flags[at] = 0;
        d.changeLayers(fx.s.t("fx.preset.insert"), out, flags, at);
        return "";
    }

    /** Menu des préréglages : livrés, personnels, puis « Enregistrer le calque choisi… ». */
    void menu() {
        List<AtelierUi.Item> items = new ArrayList<>();
        for (String name : FxLayerPresets.NAMES) {
            items.add(new AtelierUi.Item(s.t("fx.preset." + name), () -> say(insert(fx, name)), ""));
        }
        List<String> mine = AtelierFxPresets.names();
        if (!mine.isEmpty()) {
            items.add(AtelierUi.Item.separator());
            for (String name : mine) {
                items.add(new AtelierUi.Item(name, () -> say(insert(fx, AtelierFxPresets.MINE + name)), ""));
            }
        }
        items.add(AtelierUi.Item.separator());
        items.add(new AtelierUi.Item(s.t("fx.preset.save"), () -> s.ask("fx.preset.name", name -> {
            String problem = AtelierFxPresets.save(name, fx.draft().effect(), fx.draft().layer);
            if (problem.isEmpty()) {
                s.say("fx.preset.saved", AtelierTheme.SUCCESS, name);
            } else {
                s.status(problem, AtelierTheme.DANGER);
            }
        }), ""));
        s.contextMenu(items);
    }

    private void say(String problem) {
        if (!problem.isEmpty()) {
            s.status(problem, AtelierTheme.DANGER);
        }
    }
}
