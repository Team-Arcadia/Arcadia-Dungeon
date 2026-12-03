package com.arcadia.dungeon.client.atelier;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Briques communes de l'Atelier : zones cliquables de la dernière image (nommées, pour le clic, l'info-bulle et
 * l'auto-test), fondus de survol, boutons de texte et à icône, rangée de boutons qui omet ce qui ne tient pas, et
 * info-bulle retardée avec le raccourci de l'action.
 */
final class AtelierWidgets {

    /** Zone cliquable : {@code tip} (peut être {@code null}) est montré en info-bulle, {@code key} est l'action dont on affiche le raccourci. */
    record Hot(int x, int y, int w, int h, String name, Runnable action, String tip, String key) {
        boolean has(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    final List<Hot> hots = new ArrayList<>();
    final AtelierUi.Fades fades = new AtelierUi.Fades();
    /** Vrai pendant le dessin des fenêtres : leurs boutons gardent leur survol alors que le reste est gelé. */
    boolean overlay;
    /** Info-bulle imposée pour cette image (drapeaux de l'arbre, texte coupé). */
    String tip;
    private final AtelierScreen s;
    private int fx, fy, fRight;
    private String tipId = "";
    private long tipFrom, tipSeen;
    private Map<String, String> keyOf;

    AtelierWidgets(AtelierScreen screen) {
        this.s = screen;
    }

    void frame() {
        hots.clear();
        tipTops.clear();
        fades.frame();
        overlay = false;
    }

    void hot(int x, int y, int w, int h, String name, Runnable action, String tip, String key) {
        hots.add(new Hot(x, y, w, h, name, action, tip, key == null ? "" : key));
    }

    /** Zones dont l'info-bulle passe au-dessus de la ligne {@code top}, pour ne pas couvrir les boutons voisins. */
    private final java.util.Map<String, Integer> tipTops = new java.util.HashMap<>();

    void tipAbove(String name, int x, int top) {
        tipTops.put(name + x, top);
    }

    /** Nombre de zones posées depuis le début de l'image (repère des panneaux flottants). */
    int count() {
        return hots.size();
    }

    /** Zone du dessus sous la souris, ou {@code null}. */
    Hot at(double mx, double my) {
        return at(mx, my, 0);
    }

    /** Zone du dessus sous la souris parmi celles posées à partir du rang {@code from}, ou {@code null}. */
    Hot at(double mx, double my, int from) {
        for (int i = hots.size() - 1; i >= Math.max(0, from); i--) {
            if (hots.get(i).has(mx, my)) {
                return hots.get(i);
            }
        }
        return null;
    }

    /** Fondu de survol (0 à 1) ; nul sous une fenêtre ou un menu, et pendant un geste. */
    float hover(String name, int x, int y, int w, int h) {
        boolean free = overlay || !s.over.blocking();
        boolean on = free && s.drag == 0 && s.mouseX >= x && s.mouseX < x + w && s.mouseY >= y && s.mouseY < y + h;
        return fades.get(name + '@' + x + ',' + y, on);
    }

    /** Action à raccourci dont le libellé affiché est {@code label}, ou chaîne vide. */
    String keyOf(String label) {
        if (keyOf == null) {
            keyOf = new HashMap<>();
            for (AtelierKeys.Def def : AtelierKeys.defs()) {
                keyOf.putIfAbsent(Component.translatable(AtelierScreen.K + def.id()).getString(), def.id());
            }
        }
        return keyOf.getOrDefault(label, "");
    }

    /** Bouton de texte de 14 px de haut ; rend l'abscisse suivante. Actif : bleu arcane. */
    int button(GuiGraphics g, int x, int y, Component label, boolean on, Runnable action) {
        String text = label.getString();
        int w = s.font().width(text) + 8;
        if (g != null) {
            AtelierUi.control(g, x, y, w, 14, hover(text, x, y, w, 14), on);
            g.drawString(s.font(), text, x + 4, y + 3, AtelierTheme.TEXT, false);
            String key = keyOf(text);
            hot(x, y, w, 14, text, action, key.isEmpty() ? null : text, key);
        }
        return x + w + 2;
    }

    /** Bouton fantôme à icône : son libellé sert d'info-bulle et de nom pour l'auto-test. */
    int iconButton(GuiGraphics g, int x, int y, int size, int icon, String label, boolean on, Runnable action) {
        float hover = hover(label, x, y, size, size);
        AtelierUi.ghost(g, x, y, size, size, hover, on);
        int pad = size >= 16 ? 2 : 1;
        AtelierIcons.draw(g, icon, x + pad, y + pad, size - 2 * pad, on ? AtelierTheme.ARCANE
                : AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, hover));
        hot(x, y, size, size, label, action, label, keyOf(label));
        return x + size + 1;
    }

    void flowStart(int left, int y, int right) {
        fx = left;
        fy = y;
        fRight = right;
    }

    int flowX() {
        return fx;
    }

    /** Bouton de texte à la suite du précédent ; sans place, il n'est pas dessiné (il reste au menu). */
    void flow(GuiGraphics g, int gap, Component label, boolean on, Runnable action) {
        if (fx + gap + s.font().width(label) + 8 <= fRight) {
            fx = button(g, fx + gap, fy + 1, label, on, action);
        }
    }

    void flowIcon(GuiGraphics g, int gap, int icon, Component label, boolean on, Runnable action) {
        if (fx + gap + 16 <= fRight) {
            fx = iconButton(g, fx + gap, fy, 16, icon, label.getString(), on, action);
        }
    }

    /** Info-bulle : après 400 ms d'arrêt, tout de suite si une autre vient d'être montrée. */
    void tooltip(GuiGraphics g, int mx, int my) {
        String text = tip, key = "", id = tip;
        tip = null;
        if (text == null && !s.over.menuOpen() && s.drag == 0) {
            Hot hot = at(mx, my);
            if (hot != null && hot.tip != null) {
                text = hot.tip;
                key = hot.key;
                id = hot.name + hot.x;
            }
        }
        long now = Util.getMillis();
        if (text == null) {
            tipId = "";
            return;
        }
        if (!id.equals(tipId)) {
            tipId = id;
            tipFrom = now + (now - tipSeen < 600 ? 0 : AtelierTheme.TIP_DELAY_MS);
        }
        if (now < tipFrom) {
            return;
        }
        tipSeen = now;
        // Au-dessus d'une ligne donnée : la bulle se pose comme si le pointeur était assez haut pour la mettre là.
        Integer top = tipTops.get(id);
        AtelierUi.tooltip(g, s.font(), text, key.isEmpty() ? "" : AtelierKeys.label(key), mx,
                top == null ? my : top - 29, s.width, s.height,
                Math.max(0.25f, Math.min(1f, (now - tipFrom) / AtelierTheme.HOVER_MS)));
    }
}
