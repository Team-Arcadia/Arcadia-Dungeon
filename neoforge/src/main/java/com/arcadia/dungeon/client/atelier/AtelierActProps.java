package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierActSession.Draft;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionAnnounce;
import com.arcadia.dungeon.core.fx.FxActionEdit;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Propriétés du compositeur : l'action (nom affiché, durée) puis l'entrée choisie. Coup : forme (cercle, cône,
 * ligne, projectile), temps, portée, largeur, ouverture, avance, montant (points de vie ou × attaque du lanceur
 * ennemi), recul, vitesse ; effet ou annonce : effet joué (livré ou publié), point de départ (lanceur ou coup lié),
 * coup lié ; son : son du mod, volume, hauteur ; animation : état du lanceur (clips du modèle ouvert proposés).
 * Les bornes viennent de {@link FxAction} ; chaque réglage passe par {@link FxActionEdit}.
 */
final class AtelierActProps {

    private static final int ROW = AtelierFxUi.ROW;
    private static final List<String> STATES = List.of("attack1", "attack2", "attack3", "cast", "charge",
            "slam", "shoot", "idle");
    private final AtelierAct act;
    private final AtelierScreen s;
    private int scroll, contentH;
    private int[] box = new int[4];

    AtelierActProps(AtelierAct act) {
        this.act = act;
        this.s = act.s;
    }

    private boolean row(int y) {
        return y >= box[1] && y + ROW <= box[1] + box[3];
    }

    void draw(GuiGraphics g, int x, int y, int w, int h) {
        box = new int[] {x, y, w, h};
        scroll = Math.max(0, Math.min(scroll, contentH - h + 4));
        g.enableScissor(x, y, x + w, y + h);
        int top = y + 2 - scroll;
        int cy = action(g, x + 2, top, w - 4);
        cy = entry(g, x + 2, cy + 4, w - 4);
        contentH = cy - top + 4;
        g.disableScissor();
        if (contentH > h) {
            int bar = Math.max(10, h * h / contentH), by = y + (h - bar) * scroll / Math.max(1, contentH - h);
            g.fill(x + w - 2, by, x + w - 1, by + bar, AtelierTheme.alpha(AtelierTheme.TEXT_DIM, 0.6f));
        }
    }

    private int action(GuiGraphics g, int x, int y, int w) {
        FxAction a = act.draft().action();
        y = AtelierFxUi.fold(s, g, x, y, w, "act_action", s.t("act.section.action"), row(y));
        if (!AtelierFxUi.open("act_action")) {
            return y;
        }
        y = text(g, x, y, w, "act:label", s.t("fx.label"), a.label());
        return slider(g, x, y, w, "length", s.t("fx.length"), a.length(), 1, FxAction.MAX_LENGTH, 100, true,
                v -> act.edit("length", z -> FxActionEdit.length(z, Math.round(v))));
    }

    private int entry(GuiGraphics g, int x, int y, int w) {
        Draft d = act.draft();
        FxAction a = d.action();
        String track = d.track;
        int i = d.index;
        y = AtelierFxUi.fold(s, g, x, y, w, "act_entry", s.t("act.track." + track), row(y));
        if (!AtelierFxUi.open("act_entry")) {
            return y;
        }
        if (i < 0 || i >= FxActionEdit.count(a, track)) {
            if (row(y)) {
                g.drawString(s.font(), AtelierUi.fit(s.font(), s.t("act.none"), w - 4), x + 2, y + 3,
                        AtelierTheme.TEXT_OFF, false);
            }
            return y + ROW;
        }
        y = slider(g, x, y, w, "e:t", s.t("act.field.t"), FxActionEdit.time(a, track, i), 0, a.length() - 1,
                Math.max(10, a.length()), true, v -> set("e:t", "t", v));
        switch (track) {
            case FxActionEdit.ANIMS -> y = choice(g, x, y, w, "state", a.anims().get(i).state(), states());
            case FxActionEdit.EFFECTS, FxActionEdit.ANNOUNCES -> {
                FxAction.Cue c = track.equals(FxActionEdit.EFFECTS) ? a.effects().get(i) : a.announces().get(i);
                y = choice(g, x, y, w, "fx", c.fx(), FxLibrary.ids());
                if (row(y)) {
                    String[] ats = {s.t("act.at.caster"), s.t("act.at.hit")};
                    y = AtelierFxUi.segments(s, g, x, y, w, s.t("act.field.at"), ats, null,
                            c.at().equals(FxAction.AT_HIT) ? 1 : 0, k -> put("", "at", FxAction.ATS.get(k)));
                } else {
                    y += ROW;
                }
                List<String> hits = new ArrayList<>(List.of(s.t("act.hit.none")));
                for (int k = 0; k < a.hits().size(); k++) {
                    hits.add(s.t("act.hit") + " " + (k + 1));
                }
                y = row(y) ? AtelierFxUi.choice(s, g, x, y, w, "act:hitlink", s.t("act.field.hit"),
                        hits.get(c.hit() + 1), () -> s.popup("act.field.hit", hits,
                                p -> put("", "hit", String.valueOf(hits.indexOf(p) - 1)))) : y + ROW;
            }
            case FxActionEdit.SOUNDS -> {
                FxAction.Sound snd = a.sounds().get(i);
                y = choice(g, x, y, w, "sound", snd.sound(), AtelierFxProps.sounds());
                y = slider(g, x, y, w, "e:volume", s.t("fx.param.volume"), snd.volume(), 0, 2, 2, false,
                        v -> set("e:volume", "volume", v));
                y = slider(g, x, y, w, "e:pitch", s.t("fx.param.pitch"), snd.pitch(), 0.5f, 2, 1.5f, false,
                        v -> set("e:pitch", "pitch", v));
            }
            default -> y = hit(g, x, y, w, a.hits().get(i));
        }
        return y;
    }

    private int hit(GuiGraphics g, int x, int y, int w, FxAction.Hit h) {
        FxAction.Form[] forms = FxAction.Form.values();
        String[] names = new String[forms.length];
        for (int k = 0; k < forms.length; k++) {
            names[k] = s.t("act.form." + forms[k].json());
        }
        // Libellés entiers (« Cercle », « Projectile ») : sous le titre quand la colonne est étroite.
        int high = AtelierFxUi.segmentsHeight(s.font(), w, names);
        if (row(y) && row(y + high - ROW)) {
            y = AtelierFxUi.segments(s, g, x, y, w, s.t("act.field.form"), names, null, h.form().ordinal(),
                    k -> put("", "form", forms[k].json()), true);
        } else {
            y += high;
        }
        boolean circle = h.form() == FxAction.Form.CIRCLE, cone = h.form() == FxAction.Form.CONE;
        boolean shot = h.form() == FxAction.Form.PROJECTILE;
        y = slider(g, x, y, w, "e:range", s.t(circle ? "act.field.radius" : "act.field.range"), h.range(), 0.5f,
                FxAction.MAX_RANGE, 12, false, v -> set("e:range", "range", v));
        if (circle) {
            y = slider(g, x, y, w, "e:offset", s.t("act.field.offset"), h.offset(), 0, FxAction.MAX_OFFSET, 8,
                    false, v -> set("e:offset", "offset", v));
        } else if (cone) {
            y = slider(g, x, y, w, "e:angle", s.t("act.field.angle"), h.angle(), FxAction.MIN_ANGLE,
                    FxAction.MAX_ANGLE, 180, true, v -> set("e:angle", "angle", v));
        } else {
            y = slider(g, x, y, w, "e:width", s.t("act.field.width"), h.width(), 0.25f, FxAction.MAX_WIDTH, 6,
                    false, v -> set("e:width", "width", v));
        }
        y = slider(g, x, y, w, "e:yaw", s.t("act.field.yaw"), h.yaw(), -FxAction.MAX_YAW, FxAction.MAX_YAW, 0, true,
                v -> set("e:yaw", "yaw", v));
        if (h.form() == FxAction.Form.LINE) {
            y = row(y) ? AtelierFxUi.toggle(s, g, x, y, w, "act:both_ways", s.t("act.field.both_ways"), h.bothWays(),
                    () -> put("", "both_ways", h.bothWays() ? "false" : "true")) : y + ROW;
        }
        if (shot) {
            y = slider(g, x, y, w, "e:speed", s.t("act.field.speed"), h.speed(), FxAction.MIN_SPEED,
                    FxAction.MAX_SPEED, 2, false, v -> set("e:speed", "speed", v));
        }
        y = slider(g, x, y, w, "e:amount", s.t(h.scaled() ? "act.field.factor" : "act.field.amount"), h.amount(), 0,
                FxAction.MAX_AMOUNT, 20, false, v -> set("e:amount", "amount", v));
        y = row(y) ? AtelierFxUi.toggle(s, g, x, y, w, "act:scale", s.t("act.field.scale"), h.scaled(),
                () -> put("", "scale", h.scaled() ? "flat" : "attack")) : y + ROW;
        y = slider(g, x, y, w, "e:knock", s.t("act.field.knock"), h.knock(), 0, FxAction.MAX_KNOCK, 3, false,
                v -> set("e:knock", "knock", v));
        return announce(g, x, y + 4, w, h);
    }

    /**
     * Annonce au sol du coup (lot FX4) : état (d'accord, approchée, à remettre d'accord, aucune) et bouton qui la crée
     * ou la remet d'accord ({@link FxActionAnnounce}) ; une annonce d'accord suit ensuite le coup toute seule.
     */
    private int announce(GuiGraphics g, int x, int y, int w, FxAction.Hit h) {
        String state = FxActionAnnounce.state(act.draft().action(), act.draft().index);
        boolean synced = state.equals(FxActionAnnounce.SYNCED);
        if (row(y)) {
            String key = synced ? FxActionAnnounce.exact(h) ? "act.announce.synced" : "act.announce.approx"
                    : "act.announce." + state;
            int color = synced ? AtelierTheme.SUCCESS : state.equals(FxActionAnnounce.STALE) ? AtelierTheme.WARNING
                    : AtelierTheme.TEXT_DIM;
            AtelierIcons.draw(g, synced ? AtelierIcons.CHECK : AtelierIcons.WARNING, x + 2, y + 2, 10, color);
            g.drawString(s.font(), AtelierUi.fit(s.font(), s.t(key), w - 18), x + 16, y + 3, color, false);
        }
        y += ROW;
        if (synced) {
            return y;
        }
        if (row(y)) {
            String label = s.t(state.equals(FxActionAnnounce.NONE) ? "act.announce.make" : "act.announce.sync");
            float hover = s.ui.hover("act:announce", x, y, w, ROW - 1);
            AtelierUi.control(g, x, y, w, ROW - 1, hover, false);
            String t = AtelierUi.fit(s.font(), label, w - 8);
            g.drawString(s.font(), t, x + (w - s.font().width(t)) / 2, y + 2, AtelierTheme.TEXT, false);
            s.ui.hot(x, y, w, ROW - 1, "act:announce", () -> act.run("act.announce"), label, "");
        }
        return y + ROW;
    }

    // ---------------------------------------------------------------- rangées

    private interface Apply {
        void apply(float v);
    }

    private int slider(GuiGraphics g, int x, int y, int w, String id, String label, float value, float lo, float hi,
                       float range, boolean integer, Apply set) {
        if (!row(y)) {
            return y + ROW;
        }
        return AtelierFxUi.slider(act.fx, g, x, y, w, "act:" + id, label, value, lo, hi, range, integer,
                set::apply, true);
    }

    private int text(GuiGraphics g, int x, int y, int w, String field, String label, String value) {
        if (!row(y)) {
            return y + ROW;
        }
        boolean typing = s.editing == AtelierFx.TEXT && act.fx.textField.equals(field);
        int lw = Math.max(36, Math.min(78, w * 2 / 5)), wx = x + lw, ww = w - lw - 2;
        g.drawString(s.font(), AtelierUi.fit(s.font(), label, lw - 4), x + 2, y + 3, AtelierTheme.TEXT_DIM, false);
        AtelierUi.well(g, wx, y, ww, ROW - 1, s.ui.hover("acttext:" + field, wx, y, ww, ROW - 1), typing ? 1 : 0);
        String shown = typing ? s.buffer + "_" : value.isEmpty() ? "—" : value;
        g.drawString(s.font(), AtelierUi.fit(s.font(), shown, ww - 6), wx + 3, y + 2,
                value.isEmpty() && !typing ? AtelierTheme.TEXT_OFF : AtelierTheme.TEXT, false);
        s.ui.hot(wx, y, ww, ROW - 1, "acttext:" + field, () -> act.fx.edit(field, value), label, "");
        return y + ROW;
    }

    /** Rangée « choix » : liste en fenêtre, plus « Autre… » pour taper un nom. */
    private int choice(GuiGraphics g, int x, int y, int w, String field, String value, List<String> options) {
        if (!row(y)) {
            return y + ROW;
        }
        return AtelierFxUi.choice(s, g, x, y, w, "act:" + field, s.t("act.field." + field), value, () -> {
            List<String> items = new ArrayList<>(options);
            String other = s.t("act.other");
            items.add(other);
            s.popup("act.field." + field, items, p -> {
                if (p.equals(other)) {
                    act.fx.edit("act:e:" + field, value);
                } else {
                    put("", field, p);
                }
            });
        });
    }

    /** États proposés : clips du modèle ouvert s'il en a, puis les états courants. */
    private List<String> states() {
        List<String> out = new ArrayList<>();
        try {
            for (String name : s.anim.states()) {
                String n = name.toLowerCase(Locale.ROOT);
                if (n.matches("[a-z0-9_]{1,32}") && !out.contains(n)) {
                    out.add(n);
                }
            }
        } catch (RuntimeException e) {
            // Pas de clip lisible : seuls les états courants.
        }
        STATES.forEach(n -> {
            if (!out.contains(n)) {
                out.add(n);
            }
        });
        return out;
    }

    // ---------------------------------------------------------------- réglages

    private void set(String merge, String field, float v) {
        put(merge, field, String.format(Locale.ROOT, "%.3f", v));
    }

    /** Règle un champ de l'entrée choisie (clé de fusion vide : un pas d'annulation par réglage). */
    void put(String merge, String field, String value) {
        Draft d = act.draft();
        String track = d.track;
        int i = d.index;
        act.say(d.change(merge.isEmpty() ? "" : merge + ":" + track + ":" + i,
                z -> FxActionEdit.set(z, track, i, field, value)));
    }

    /** Valide un champ texte du volet. */
    void commit(String field, String value) {
        if (field.equals("act:label")) {
            act.say(act.edit("", z -> FxActionEdit.label(z, value)));
        } else if (field.startsWith("act:e:")) {
            put("", field.substring(6), value);
        }
    }

    /** Valeur tapée dans un curseur ({@code act:<id>}). */
    void typed(String id, String value) {
        String field = id.startsWith("act:") ? id.substring(4) : id;
        if (field.equals("length")) {
            try {
                int n = Math.round(Float.parseFloat(value.replace(',', '.').strip()));
                act.say(act.edit("", z -> FxActionEdit.length(z, n)));
            } catch (NumberFormatException e) {
                s.say("bad_number", AtelierTheme.DANGER);
            }
        } else if (field.startsWith("e:")) {
            put("", field.substring(2), value.replace(',', '.').strip());
        }
    }

    boolean scrolled(double mx, double my, double delta) {
        if (mx >= box[0] && my >= box[1] && mx < box[0] + box[2] && my < box[1] + box[3]) {
            scroll -= (int) Math.round(delta * ROW * 2);
            return true;
        }
        return false;
    }
}
