package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.core.fx.FxColorTrack;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxEmitter;
import com.arcadia.dungeon.core.fx.FxImage;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxParams;
import com.arcadia.dungeon.core.fx.FxPresets;
import com.arcadia.dungeon.core.fx.FxProp;
import com.arcadia.dungeon.core.fx.FxTrack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * Panneau « Propriétés » du mode Effets : réglages de l'effet (durée, boucle, teinte du lanceur), puis du calque
 * choisi : nom, temps, plan et teinte, réglages fixes, propriétés animables (losange : clé à l'instant lu ; libellé :
 * suivre la propriété sur la ligne de temps) et couleur avec sélecteur teinte / saturation / luminosité. Défile à la
 * molette ; un calque verrouillé se lit sans se changer.
 */
final class AtelierFxProps {

    private static final int ROW = AtelierFxUi.ROW;
    private static List<String> sounds;
    private final AtelierFx fx;
    private final AtelierScreen s;
    private final AtelierFxEmit emit;
    private final AtelierFxColor color;
    private final AtelierFxShape shape;
    /** Sections trajectoire et traînée, poignées de la vue 3D. */
    final AtelierFxPath path;
    /** Sections zone, effet lancé et contexte, préréglages par calque (lot FX3). */
    final AtelierFxCompose compose;
    private int scroll;
    private int contentH;
    private int[] box = new int[4];

    AtelierFxProps(AtelierFx fx) {
        this.fx = fx;
        this.s = fx.s;
        this.emit = new AtelierFxEmit(this, fx);
        this.color = new AtelierFxColor(this, fx);
        this.path = new AtelierFxPath(this, fx);
        this.shape = new AtelierFxShape(this, fx);
        this.compose = new AtelierFxCompose(this, fx);
    }

    /** Sons permis aux calques de son : ceux du mod. */
    static List<String> sounds() {
        if (sounds == null) {
            List<String> out = new ArrayList<>();
            for (var key : BuiltInRegistries.SOUND_EVENT.keySet()) {
                String id = key.toString();
                if (FxEffectLimits.sound(id)) {
                    out.add(id);
                }
            }
            out.sort(String::compareTo);
            sounds = List.copyOf(out);
        }
        return sounds;
    }

    void draw(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        box = new int[] {x, y, w, h};
        scroll = Math.max(0, Math.min(scroll, contentH - h + 4));
        g.enableScissor(x, y, x + w, y + h);
        int top = y + 2 - scroll;
        int cy = effect(g, x + 2, top, w - 4);
        cy = layer(g, x + 2, cy + 4, w - 4);
        contentH = cy - top + 4;
        g.disableScissor();
        if (contentH > h) {
            int bar = Math.max(10, h * h / contentH), by = y + (h - bar) * scroll / Math.max(1, contentH - h);
            g.fill(x + w - 2, by, x + w - 1, by + bar, AtelierTheme.alpha(AtelierTheme.TEXT_DIM, 0.6f));
        }
    }

    /** Vrai si la rangée est dans le corps visible du panneau (sinon : ni dessin utile ni zone cliquable). */
    boolean shown(int y) {
        return y >= box[1] - ROW && y < box[1] + box[3];
    }

    boolean inside(int y) {
        return y >= box[1] && y + ROW <= box[1] + box[3];
    }

    // ---------------------------------------------------------------- effet

    private int effect(GuiGraphics g, int x, int y, int w) {
        Draft d = fx.draft();
        FxEffect e = d.effect();
        y = AtelierFxUi.fold(s, g, x, y, w, "effect", s.t("fx.section.effect"), row(y));
        if (!AtelierFxUi.open("effect")) {
            return y;
        }
        y = text(g, x, y, w, "label", s.t("fx.label"), e.label());
        y = slider(g, x, y, w, "length", s.t("fx.length"), e.length(), 1, FxEffectLimits.MAX_TICKS, 120, true,
                v -> d.change(s.t("fx.length"), "length", ef -> FxEdit.length(ef, Math.round(v))), true);
        y = row(y) ? AtelierFxUi.toggle(s, g, x, y, w, "fx.loop_effect", s.t("fx.loop_effect"), e.loop(),
                () -> d.change(s.t("fx.loop_effect"), "", ef -> FxEdit.loop(ef, !ef.loop(), ef.life()))) : y + ROW;
        if (e.loop()) {
            y = slider(g, x, y, w, "life", s.t("fx.life"), e.life(), e.length(), FxEffectLimits.MAX_TICKS, 200, true,
                    v -> d.change(s.t("fx.life"), "life", ef -> FxEdit.loop(ef, true, Math.round(v))), true);
        }
        y = row(y) ? AtelierFxUi.toggle(s, g, x, y, w, "fx.caster_tint", s.t("fx.caster_tint"), e.caster(),
                () -> d.change(s.t("fx.caster_tint"), "", ef -> FxEdit.caster(ef, !ef.caster()))) : y + ROW;
        return compose.fitTime(g, x, y, w, e);
    }

    // ---------------------------------------------------------------- calque

    /** Avertissements du calque : rafale ignorée (hors particules) et halo plus grand que le plafond. */
    private int layerNotices(GuiGraphics g, int x, int y, int w, FxLayer l) {
        if (l.type != FxLayerType.PARTICLES && l.emitter != null && l.emitterOrDefault().burst() > 0) {
            y = notice(g, x, y, w, s.t("fx.burst_ignored"));
        }
        if (l.type == FxLayerType.LIGHT && l.peak(FxProp.SIZE) > FxEffectLimits.MAX_LIGHT_SIZE) {
            y = notice(g, x, y, w, String.format(s.t("fx.light_big"), (int) FxEffectLimits.MAX_LIGHT_SIZE));
        }
        return y;
    }

    private int notice(GuiGraphics g, int x, int y, int w, String text) {
        g.fill(x, y, x + w, y + AtelierFxUi.ROW - 1, AtelierTheme.alpha(AtelierTheme.WARNING, 0.18f));
        AtelierIcons.draw(g, AtelierIcons.WARNING, x + 2, y + 2, 8, AtelierTheme.WARNING);
        g.drawString(s.font(), AtelierUi.fit(s.font(), text, w - 14), x + 12, y + 3, AtelierTheme.WARNING, false);
        return y + AtelierFxUi.ROW;
    }

    private int layer(GuiGraphics g, int x, int y, int w) {
        Draft d = fx.draft();
        FxLayer l = d.selected();
        if (l == null) {
            return y;
        }
        boolean on = !d.flag(d.layer, AtelierFxSession.LOCKED);
        int index = d.layer;
        FxEffect e = d.effect();
        y = AtelierFxUi.fold(s, g, x, y, w, "layer", s.t("fx.section.layer") + " · " + s.t("fx.type."
                + l.type.json()) + (on ? "" : " · " + s.t("fx.layer.locked")), row(y));
        y = AtelierFxSpin.warning(s, g, x, y, w, e, index);
        y = layerNotices(g, x, y, w, l);
        Edit edit = (label, merge, op) -> d.change(label, merge, ef -> FxEdit.setLayer(ef, index,
                op.apply(ef.layers().get(index))));
        y = AtelierFxUi.open("layer") ? timing(g, x, y, w, l, edit, on, e) : y;
        y = AtelierFxUi.fold(s, g, x, y + 2, w, "look", s.t("fx.section.look"), row(y + 2));
        if (AtelierFxUi.open("look")) {
            y = look(g, x, y, w, l, edit, on, e);
        }
        y = shape.draw(g, x, y, w, l, edit, on);
        y = emit.draw(g, x, y, w, l, edit, on, e);
        y = path.draw(g, x, y, w, l, edit, on);
        y = compose.draw(g, x, y, w, l, edit, on);
        y = AtelierFxUi.fold(s, g, x, y + 2, w, "animated", s.t("fx.section.animated"), row(y + 2));
        if (!AtelierFxUi.open("animated")) {
            return y;
        }
        if (FxPresets.props(l.type).contains(FxProp.ROTATION)) {
            y = row(y) ? AtelierFxSpin.row(fx, g, x, y, w, l, index, on) : y + (on ? ROW : 0);
        }
        float local = Math.max(0, Math.min(l.span(), fx.time() - l.start));
        for (FxProp prop : FxPresets.props(l.type)) {
            y = prop(g, x, y, w, l, prop, local, edit, on);
        }
        if (FxPresets.colored(l.type)) {
            y = color.draw(g, x, y, w, l, local, edit, on);
        }
        return y;
    }

    /** Nom, début, fin, copies et écart du calque. */
    private int timing(GuiGraphics g, int x, int y, int w, FxLayer l, Edit edit, boolean on, FxEffect e) {
        if (on) {
            y = text(g, x, y, w, "name", s.t("fx.name"), l.name);
        }
        y = slider(g, x, y, w, "start", s.t("fx.start"), l.start, 0, e.length() - 1, 60, true, v -> edit.run(
                s.t("fx.start"), "start", c -> FxEdit.timing(c, e.length(), Math.round(v), Math.round(v) + c.span(),
                        c.repeat, c.every)), on);
        y = slider(g, x, y, w, "end", s.t("fx.end"), l.end, 1, e.length(), 60, true, v -> edit.run(s.t("fx.end"),
                "end", c -> FxEdit.timing(c, e.length(), c.start, Math.round(v), c.repeat, c.every)), on);
        y = slider(g, x, y, w, "repeat", s.t("fx.repeat"), l.repeat, 1, FxEffectLimits.MAX_REPEAT, 16, true,
                v -> edit.run(s.t("fx.repeat"), "repeat", c -> FxEdit.timing(c, e.length(), c.start, c.end,
                        Math.round(v), Math.max(1, c.every == 0 ? 4 : c.every))), on);
        if (l.repeat > 1) {
            y = slider(g, x, y, w, "every", s.t("fx.every"), l.every, 1, e.length(), 40, true, v -> edit.run(
                    s.t("fx.every"), "every", c -> FxEdit.timing(c, e.length(), c.start, c.end, c.repeat,
                            Math.round(v))), on);
        }
        return y;
    }

    /** Plan, teinte et réglages fixes du calque. */
    private int look(GuiGraphics g, int x, int y, int w, FxLayer l, Edit edit, boolean on, FxEffect e) {
        if (FxPresets.planar(l.type) && row(y) && on) {
            String[] names = {s.t("fx.plane.ground"), s.t("fx.plane.wall"), s.t("fx.plane.camera")};
            y = AtelierFxUi.segments(s, g, x, y, w, s.t("fx.plane"), names, new int[] {AtelierIcons.GRID,
                    AtelierIcons.FRAME, AtelierIcons.CAMERA}, l.plane.ordinal(), i -> edit.run(s.t("fx.plane"), "",
                    c -> FxEdit.plane(c, FxLayer.Plane.values()[i])));
        } else if (FxPresets.planar(l.type)) {
            y += ROW;
        }
        if (FxPresets.colored(l.type) && row(y) && on) {
            String[] names = {s.t("fx.tint.inherit"), s.t("fx.tint.fixed"), s.t("fx.tint.caster")};
            y = AtelierFxUi.segments(s, g, x, y, w, s.t("fx.tint"), names, null, l.tint.ordinal(),
                    i -> edit.run(s.t("fx.tint"), "", c -> FxEdit.tint(c, FxLayer.Tint.values()[i])));
        } else if (FxPresets.colored(l.type)) {
            y += ROW;
        }
        return params(g, x, y, w, l, edit, on, e);
    }

    /** Une retouche du calque choisi, en un pas annulable. */
    interface Edit {
        void run(String label, String merge, java.util.function.UnaryOperator<FxLayer> op);
    }

    private int params(GuiGraphics g, int x, int y, int w, FxLayer l, Edit edit, boolean on, FxEffect e) {
        FxParams p = l.params;
        for (FxPresets.Param spec : FxPresets.params(l.type)) {
            float hi = spec.name().equals("motif") ? Math.max(0, e.motifs().size() - 1) : spec.max();
            String label = s.t("fx.param." + spec.name());
            y = slider(g, x, y, w, "p:" + spec.name(), label, FxPresets.param(p, spec.name()), spec.min(), hi,
                    spec.integer() ? Math.max(4, hi - spec.min()) : hi - spec.min(), spec.integer(),
                    v -> edit.run(label, "p:" + spec.name(), c -> FxEdit.params(c, FxPresets.param(c.params, c.type,
                            spec.name(), v))), on);
        }
        if (!l.type.modes.isEmpty()) {
            y = pick(g, x, y, w, "mode", l.type.modes, p.mode(), edit, on);
        }
        if (l.type == FxLayerType.PARTICLES && row(y)) {
            // Émetteur libre (forme, direction, image, vie) ou jet d'origine.
            y = AtelierFxUi.toggle(s, g, x, y, w, "fx.emitter.free", s.t("fx.emitter.free"), l.free(),
                    () -> edit.run(s.t("fx.emitter.free"), "", c -> c.free() ? FxEdit.image(FxEdit.emitter(c, null),
                            null) : FxEdit.image(FxEdit.emitter(c, FxEmitter.DEFAULT), FxImage.DEFAULT)));
        } else if (l.type == FxLayerType.PARTICLES) {
            y += ROW;
        }
        if (l.type == FxLayerType.PARTICLES && !l.free()) {
            y = pick(g, x, y, w, "kind", FxLayerType.PARTICLE_KINDS, p.kind(), edit, on);
        }
        if (l.type == FxLayerType.SOUND) {
            y = pick(g, x, y, w, "sound", sounds(), p.sound(), edit, on);
        }
        if (l.type == FxLayerType.GLYPHS && on) {
            y = text(g, x, y, w, "text", s.t("fx.param.text"), p.text());
        }
        if (l.type == FxLayerType.MOTIF && on && row(y)) {
            y = AtelierFxUi.toggle(s, g, x, y, w, "fx.motif.paint", s.t("fx.motif.paint"), false,
                    () -> AtelierFxTry.paintMotif(s, fx.draft(), l.params.motif()));
        }
        return y;
    }

    private int pick(GuiGraphics g, int x, int y, int w, String name, List<String> values, String value, Edit edit,
                     boolean on) {
        if (!row(y)) {
            return y + ROW;
        }
        String label = s.t("fx.param." + name);
        List<String> shown = values.stream().map(v -> name.equals("sound") ? v.substring(v.indexOf(':') + 1)
                : s.t("fx." + name + "." + v)).toList();
        int at = values.indexOf(value);
        Runnable open = () -> s.popup("fx.param." + name, shown, picked -> {
            String v = values.get(shown.indexOf(picked));
            edit.run(label, "", c -> FxEdit.params(c, FxPresets.choice(c.params, name, v)));
        });
        return AtelierFxUi.choice(s, g, x, y, w, "fxpick:" + name, label, at < 0 ? value : shown.get(at),
                on ? open : () -> { });
    }

    private int prop(GuiGraphics g, int x, int y, int w, FxLayer l, FxProp prop, float local, Edit edit,
                     boolean on) {
        Draft d = fx.draft();
        FxTrack track = l.track(prop);
        boolean keyed = track != null && track.size() > 1;
        boolean here = keyed && keyAt(track, local) >= 0;
        if (row(y)) {
            // Losange : plein s'il y a une clé à l'instant lu, creux si la propriété est animée.
            String id = "fxkey:" + prop.json();
            float hover = s.ui.hover(id, x, y, 10, ROW - 1);
            int color = here ? AtelierTheme.AMBER : keyed ? AtelierTheme.mix(AtelierTheme.AMBER, AtelierTheme.TEXT_OFF,
                    0.5f) : AtelierTheme.mix(AtelierTheme.TEXT_OFF, AtelierTheme.TEXT_DIM, hover);
            AtelierUi.diamond(g, x + 4, y + 6, here ? 3 : 2, color);
            if (on) {
                s.ui.hot(x, y, 10, ROW - 1, id, () -> toggleKey(prop), s.t("fx.key.toggle"), "");
            }
            boolean followed = d.prop == prop;
            if (followed) {
                g.fill(x + 9, y + 2, x + 10, y + ROW - 3, AtelierTheme.ARCANE);
            }
            s.ui.hot(x + 10, y, Math.max(36, Math.min(78, (w - 10) * 2 / 5)) - 2, ROW - 1, "fxfollow:" + prop.json(),
                    () -> d.prop = prop, s.t("fx.follow"), "");
        }
        String label = AtelierFxUi.propLabel(s, l, prop);
        float[] soft = soft(prop);
        return slider(g, x + 10, y, w - 10, "k:" + prop.json(), label, l.prop(prop, local), prop.min, prop.max,
                soft[1] - soft[0], false, v -> edit.run(label, "k:" + prop.json(), c -> FxEdit.value(c, prop, local, v)),
                on);
    }

    /** Écart d'un glisser sur toute la largeur du curseur, par propriété (les bornes réelles sont plus larges). */
    private static float[] soft(FxProp prop) {
        return switch (prop) {
            case SIZE -> new float[] {0, 6};
            case ROTATION -> new float[] {-360, 360};
            case HEIGHT -> new float[] {-12, 12};
            case X, Y, Z -> new float[] {-6, 6};
            case WIDTH -> new float[] {0, 1.5f};
            case INTENSITY -> new float[] {0, 2};
            default -> new float[] {prop.min, prop.max};
        };
    }

    // ---------------------------------------------------------------- champs

    int slider(GuiGraphics g, int x, int y, int w, String id, String label, float value, float lo, float hi,
                       float range, boolean integer, AtelierFxUi.Setter set, boolean on) {
        if (!row(y)) {
            return y + ROW;
        }
        return AtelierFxUi.slider(fx, g, x, y, w, "fx:" + id, label, value, lo, hi, range, integer, set, on);
    }

    /** Rangée de texte (nom, texte des glyphes) : un clic ouvre la saisie. */
    int text(GuiGraphics g, int x, int y, int w, String field, String label, String value) {
        if (!row(y)) {
            return y + ROW;
        }
        boolean typing = s.editing == AtelierFx.TEXT && fx.textField.equals(field);
        int lw = Math.max(36, Math.min(78, w * 2 / 5)), wx = x + lw, ww = w - lw - 2;
        g.drawString(s.font(), AtelierUi.fit(s.font(), label, lw - 4), x + 2, y + 3, AtelierTheme.TEXT_DIM, false);
        AtelierUi.well(g, wx, y, ww, ROW - 1, s.ui.hover("fxtext:" + field, wx, y, ww, ROW - 1), typing ? 1 : 0);
        String shown = typing ? s.buffer + "_" : value.isEmpty() ? "—" : value;
        g.drawString(s.font(), AtelierUi.fit(s.font(), shown, ww - 6), wx + 3, y + 2,
                value.isEmpty() && !typing ? AtelierTheme.TEXT_OFF : AtelierTheme.TEXT, false);
        s.ui.hot(wx, y, ww, ROW - 1, "fxtext:" + field, () -> fx.edit(field, value), label, "");
        return y + ROW;
    }

    /** Valide une saisie : nom, texte, ou valeur tapée dans un curseur ({@code num:fx:<id>}). */
    void commit(String field, String value) {
        Draft d = fx.draft();
        int index = d.layer;
        switch (field) {
            case "label" -> d.change(s.t("fx.label"), "", e -> FxEdit.label(e, value));
            case "name" -> layerEdit(d, index, s.t("fx.name"), c -> FxEdit.name(c, value));
            case "text" -> layerEdit(d, index, s.t("fx.param.text"),
                    c -> FxEdit.params(c, FxPresets.choice(c.params, "text", value.isBlank() ? c.params.text()
                            : value)));
            case "color_end" -> emit.colorEnd(value);
            case "trail_color_end", "trail_bone" -> path.commit(field, value);
            default -> {
                if (field.startsWith("num:")) {
                    typed(field.substring(4), value);
                }
            }
        }
    }

    void layerEdit(Draft d, int index, String label, java.util.function.UnaryOperator<FxLayer> op) {
        if (index >= 0 && index < d.effect().layers().size()) {
            d.change(label, "", e -> FxEdit.setLayer(e, index, op.apply(e.layers().get(index))));
        }
    }

    /** Valeur tapée : on rejoue le réglage du curseur avec ce nombre. */
    private void typed(String id, String value) {
        float v;
        try {
            v = Float.parseFloat(value.replace(',', '.').strip());
        } catch (NumberFormatException e) {
            s.say("bad_number", AtelierTheme.DANGER);
            return;
        }
        AtelierFxCommands.set(fx, id.startsWith("fx:") ? id.substring(3) : id, v);
    }

    // ---------------------------------------------------------------- clés

    static int keyAt(FxTrack track, float local) {
        for (int i = 0; track != null && i < track.size(); i++) {
            if (Math.abs(track.time(i) - local) < FxEdit.SAME_KEY) {
                return i;
            }
        }
        return -1;
    }

    /** Pose une clé de la propriété suivie à l'instant lu (raccourci K). */
    void keyHere(FxProp prop) {
        Draft d = fx.draft();
        FxLayer l = d.selected();
        if (l == null || d.flag(d.layer, AtelierFxSession.LOCKED)) {
            return;
        }
        float local = Math.max(0, Math.min(l.span(), fx.time() - l.start));
        if (prop == null) {
            int argb = l.color(local);
            layerEdit(d, d.layer, s.t("fx.key.add"), c -> FxEdit.color(c, FxEdit.setColorKey(c.colorTrack(), local,
                    argb, null)));
        } else {
            float v = l.prop(prop, local);
            layerEdit(d, d.layer, s.t("fx.key.add"), c -> FxEdit.track(c, prop, FxEdit.setKey(
                    c.track(prop) == null ? FxTrack.constant(v) : c.track(prop), prop, local, v, null)));
        }
    }

    private void toggleKey(FxProp prop) {
        Draft d = fx.draft();
        FxLayer l = d.selected();
        if (l == null) {
            return;
        }
        d.prop = prop;
        float local = Math.max(0, Math.min(l.span(), fx.time() - l.start));
        int at = keyAt(l.track(prop), local);
        if (at >= 0 && l.track(prop).size() > 1) {
            layerEdit(d, d.layer, s.t("fx.key.delete"), c -> FxEdit.track(c, prop, FxEdit.removeKey(c.track(prop),
                    at)));
        } else {
            keyHere(prop);
        }
    }

    boolean action(String id) {
        Draft d = fx.draft();
        switch (id) {
            case "fx.key.add" -> keyHere(d.prop);
            case "fx.key.delete" -> fx.timeline.deleteKey();
            default -> {
                return false;
            }
        }
        return true;
    }

    boolean scrolled(double mx, double my, double delta) {
        if (mx >= box[0] && my >= box[1] && mx < box[0] + box[2] && my < box[1] + box[3]) {
            scroll -= (int) Math.round(delta * ROW * 2);
            return true;
        }
        return false;
    }

    /** Rangée entièrement visible : dessinée et cliquable. */
    boolean row(int y) {
        return inside(y);
    }
}
