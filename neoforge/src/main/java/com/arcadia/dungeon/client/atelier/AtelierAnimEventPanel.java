package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.fx.FxBindings;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Panneau de gauche de l'événement choisi sur la ligne de temps (à la place du panneau Image clé) : effet ou son,
 * attache, os, instant, durée, « Modifier l'effet » et « Supprimer » ; pour plusieurs événements choisis, leur nombre,
 * le décalage et la suppression.
 */
final class AtelierAnimEventPanel {

    private static final int ROW = AtelierTheme.ROW, FIELD = AtelierTheme.FIELD_H;
    static final int[] ICONS = {AtelierIcons.SPARKLE, AtelierIcons.SOUND, AtelierIcons.SHAKE};

    private final AtelierAnimEvents events;
    private final AtelierAnimClip ed;

    AtelierAnimEventPanel(AtelierAnimEvents events) {
        this.events = events;
        this.ed = events.ed;
    }

    private Font font() {
        return ed.screen.font();
    }

    private String t(String key) {
        return ed.tr(key).getString();
    }

    /** Ligne « libellé : valeur » cliquable (choix dans une fenêtre) ; rend l'ordonnée suivante. */
    private int field(GuiGraphics g, int x, int y, int w, String label, String value, String name, Runnable action) {
        int lw = Math.min(46, w / 3), fx = x + lw, fw = w - lw;
        AtelierUi.text(g, font(), AtelierUi.fit(font(), label, lw - 3), x, y + (FIELD - 7) / 2, AtelierTheme.TEXT_DIM);
        float hover = action == null ? 0 : ed.screen.hover(name, fx, y, fw, FIELD);
        AtelierUi.well(g, fx, y, fw, FIELD, hover, 0);
        AtelierUi.text(g, font(), AtelierUi.fit(font(), value, fw - 8), fx + 4, y + (FIELD - 7) / 2, AtelierTheme.TEXT);
        if (action != null) {
            ed.screen.hot(fx, y, fw, FIELD, name, action, label + " : " + value, "");
        }
        return y + FIELD + 3;
    }

    /** Petit bouton à icône ; rend l'abscisse suivante. */
    private int icon(GuiGraphics g, int x, int y, int icon, String tip, Runnable action) {
        return ed.screen.ui.iconButton(g, x, y, FIELD, icon, tip, false, action) + 1;
    }

    boolean draw(GuiGraphics g, int x, int y, int w, int h) {
        List<AnimClip.Event> list = events.selection();
        if (list.isEmpty() || w < 40) {
            return false;
        }
        int left = x + 6, width = w - 12, bottom = y + h, ly = y + 3;
        AnimClip.Event e = list.get(0);
        int type = AtelierAnimEvents.typeIndex(e);
        AtelierIcons.draw(g, ICONS[type], left, ly + 1, 10, AtelierTheme.AMBER);
        String title = list.size() > 1 ? Component.translatable(AtelierScreen.K + "anim.event.many", list.size())
                .getString() : ed.fx.text(e);
        AtelierUi.label(g, font(), title, left + 13, ly, width - 13, ROW, AtelierTheme.TEXT);
        ly += ROW + 3;
        if (list.size() == 1 && ly + FIELD <= bottom) {
            ly = single(g, e, left, ly, width, bottom);
        }
        if (ly + FIELD <= bottom) {
            // Décaler d'un tick, ou de cinq avec Maj, puis supprimer.
            int bx = icon(g, left, ly, AtelierIcons.CHEVRON_LEFT, t("anim.event.earlier"),
                    () -> events.shift(net.minecraft.client.gui.screens.Screen.hasShiftDown() ? -5 : -1));
            bx = icon(g, bx, ly, AtelierIcons.CHEVRON_RIGHT, t("anim.event.later"),
                    () -> events.shift(net.minecraft.client.gui.screens.Screen.hasShiftDown() ? 5 : 1));
            bx = icon(g, bx, ly, AtelierIcons.COPY, t("anim.duplicate"), events::duplicate);
            icon(g, bx, ly, AtelierIcons.TRASH, t("anim.event.delete"), events::delete);
            ly += FIELD + 4;
        }
        if (list.size() == 1 && AnimEvents.dataFx(e.id()) && ly + FIELD <= bottom) {
            ed.screen.button(g, left, ly, ed.tr("anim.event.edit_fx"), true, events::editEffect);
            ly += FIELD + 3;
        }
        if (ly + 9 <= bottom) {
            for (var line : font().split(ed.tr("anim.event.panel_hint"), width)) {
                if (ly + 9 > bottom) {
                    break;
                }
                g.drawString(font(), line, left, ly, AtelierTheme.TEXT_FAINT, false);
                ly += 10;
            }
        }
        return true;
    }

    /** Réglages d'un seul événement : effet ou son, attache, os, instant, durée. */
    private int single(GuiGraphics g, AnimClip.Event e, int left, int ly, int width, int bottom) {
        boolean data = AnimEvents.FX.equals(e.type()) && AnimEvents.dataFx(e.id());
        String value = data ? AtelierAnimFx.effect(e.id()) : e.id();
        ly = field(g, left, ly, width, t(AnimEvents.SOUND.equals(e.type()) ? "anim.event.sound_field"
                : AnimEvents.SHAKE.equals(e.type()) ? "anim.event.shake_field" : "anim.event.fx_field"), value,
                "ev:id", () -> pickId(e));
        if (data && ly + FIELD <= bottom) {
            ly = field(g, left, ly, width, t("anim.event.anchor_field"),
                    ed.fx.anchorName(AtelierAnimFx.anchor(e.id())), "ev:anchor", () -> pickAnchor(e));
        }
        if (ly + FIELD <= bottom) {
            ly = field(g, left, ly, width, t("anim.event.bone_field"), e.bone().isEmpty() ? t("anim.event.no_bone")
                    : e.bone(), "ev:bone", () -> pickBone(e));
        }
        if (ly + FIELD <= bottom) {
            ly = field(g, left, ly, width, t("anim.event.at_field"), Component.translatable(AtelierScreen.K
                    + "anim.event.at_value", e.at(), AtelierAnimEvents.duration(e)).getString(), "ev:at",
                    () -> ed.screen.ask("anim.event.at_ask", text -> {
                        try {
                            events.edit(e, new AnimClip.Event(Integer.parseInt(text), e.type(), e.id(), e.bone()));
                        } catch (NumberFormatException ex) {
                            ed.screen.say("bad_number", AtelierTheme.DANGER);
                        }
                    }));
        }
        return ly + 1;
    }

    private void pickId(AnimClip.Event e) {
        List<String> ids = switch (e.type()) {
            case AnimEvents.SOUND -> AtelierAnimExtras.sounds();
            case AnimEvents.SHAKE -> AnimEvents.SHAKE_IDS;
            default -> AtelierAnimExtras.fxIds();
        };
        ed.screen.popup("anim.event." + e.type(), ids, id -> {
            String next = id;
            if (AnimEvents.dataFx(id) && AnimEvents.dataFx(e.id()) && !AtelierAnimFx.anchor(e.id()).equals(FxBindings.FEET)) {
                next = id + "@" + AtelierAnimFx.anchor(e.id());
            }
            events.edit(e, new AnimClip.Event(e.at(), e.type(), next, e.bone()));
        });
    }

    private void pickAnchor(AnimClip.Event e) {
        Map<String, String> anchors = ed.fx.anchors();
        ed.screen.popup("anim.event.anchor", new ArrayList<>(anchors.keySet()),
                label -> events.anchor(e, anchors.getOrDefault(label, FxBindings.FEET)));
    }

    private void pickBone(AnimClip.Event e) {
        List<String> names = new ArrayList<>();
        names.add(t("anim.event.no_bone"));
        ed.doc.model().bones().forEach(b -> names.add(b.name()));
        ed.screen.popup("anim.event.bone_field", names, name -> events.edit(e, new AnimClip.Event(e.at(), e.type(),
                e.id(), names.indexOf(name) == 0 ? "" : name)));
    }
}
