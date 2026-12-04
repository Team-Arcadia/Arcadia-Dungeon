package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxProp;
import com.arcadia.dungeon.core.fx.FxSpin;
import com.arcadia.dungeon.core.fx.FxTrack;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * Rangées « Faire tourner » et avertissement de durée du panneau Propriétés (lot FX2) : un choix de sens et de tours
 * pose les clés de rotation ({@link FxSpin}) et allonge la durée si elle est trop courte.
 */
final class AtelierFxSpin {

    /** Choix du menu : clé de libellé et tours (négatif : sens inverse, 0 : arrêt). */
    static final String[] KEYS = {"cw1", "cw2", "cw4", "ccw1", "ccw2", "ccw4", "half", "stop"};
    static final float[] TURNS = {1, 2, 4, -1, -2, -4, 0.5f, 0};

    private AtelierFxSpin() {}

    /** Avertissement si la durée du calque empêche toute animation ; rend le y suivant. */
    static int warning(AtelierScreen s, GuiGraphics g, int x, int y, int w, FxEffect e, int index) {
        if (!FxSpin.frozen(e, index)) {
            return y;
        }
        g.fill(x, y, x + w, y + AtelierFxUi.ROW - 1, AtelierTheme.alpha(AtelierTheme.WARNING, 0.18f));
        AtelierIcons.draw(g, AtelierIcons.WARNING, x + 2, y + 2, 8, AtelierTheme.WARNING);
        g.drawString(s.font(), AtelierUi.fit(s.font(), s.t("fx.frozen"), w - 14), x + 12, y + 3,
                AtelierTheme.WARNING, false);
        return y + AtelierFxUi.ROW;
    }

    /** Rangée « Faire tourner » : la rotation posée, un clic ouvre les choix. */
    static int row(AtelierFx fx, GuiGraphics g, int x, int y, int w, FxLayer l, int index, boolean on) {
        AtelierScreen s = fx.s;
        if (!on) {
            return y;
        }
        List<String> shown = new ArrayList<>();
        for (String k : KEYS) {
            shown.add(s.t("fx.spin." + k));
        }
        String label = s.t("fx.spin");
        return AtelierFxUi.choice(s, g, x, y, w, "fx.spin", label, current(l), () -> s.popup("fx.spin", shown,
                picked -> apply(fx, index, TURNS[shown.indexOf(picked)])));
    }

    /** Tours de la rotation animée du calque, en texte (« 2 », « -1 », « 0 »). */
    static String current(FxLayer l) {
        FxTrack t = l.track(FxProp.ROTATION);
        float turns = t == null ? 0 : (l.prop(FxProp.ROTATION, l.span()) - l.prop(FxProp.ROTATION, 0)) / 360f;
        return AtelierFxUi.round(turns) + " ×360°";
    }

    /** Pose la rotation, en un pas annulable ; annonce l'allongement de la durée s'il a eu lieu. */
    static void apply(AtelierFx fx, int index, float turns) {
        AtelierFxSession.Draft d = fx.draft();
        int before = d.effect().length();
        d.change(fx.s.t("fx.spin"), "", ef -> FxSpin.spin(ef, index, turns));
        FxEffect after = d.effect();
        if (after.length() > before) {
            fx.s.say("fx.stretched", AtelierTheme.WARNING, after.length());
        } else if (index >= 0 && index < after.layers().size()) {
            fx.s.say("fx.spun", AtelierTheme.TEXT, AtelierFxUi.round(turns), after.layers().get(index).span());
        }
    }
}
