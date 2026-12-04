package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.AnimEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bibliothèque latérale de la ligne de temps, repliable : effets et sons, avec recherche. Une ligne se tire sur une
 * piste (posée à l'instant visé) ou sur un os de la vue 3D (l'effet s'y attache) ; un clic simple pose à la tête de
 * lecture. Survoler un effet le joue sur le modèle, survoler un son le fait entendre. « Nouvel effet » passe à
 * l'onglet Effets et pose l'effet créé au retour. La touche E ouvre la recherche : on tape, Entrée pose le premier
 * résultat (ou celui choisi aux flèches) à la tête de lecture, Tab change d'onglet, Échap referme.
 */
final class AtelierAnimLibrary {

    private static final int ROW = 11;
    /** Ouverte ou repliée ({@code null} : selon la largeur), gardé le temps de la session. */
    static Boolean open;
    static int tab;

    private final AtelierAnimTimeline tl;
    private final AtelierAnimClip ed;
    String query = "";
    int sel, scroll;
    /** Ligne tirée (identifiant d'événement) et onglet d'où elle vient. */
    String dragId;
    int dragTab;
    private String hovered;
    private int hoverSince;
    private boolean heard;
    /** Tick où la recherche s'est ouverte au clavier : le caractère de la touche qui l'ouvre n'y entre pas. */
    private int openedAt = -1;
    private int lx, ly, lw, lh, listTop, rows;

    AtelierAnimLibrary(AtelierAnimTimeline tl) {
        this.tl = tl;
        this.ed = tl.ed;
    }

    boolean isOpen() {
        return open != null ? open : tl.w >= 520;
    }

    int width() {
        return !isOpen() ? 12 : tl.w < 560 ? 104 : 132;
    }

    void show(boolean value, int which) {
        open = value;
        tab = Math.max(0, Math.min(1, which));
        scroll = 0;
    }

    boolean inside(double mx, double my) {
        return mx >= lx && mx < lx + lw && my >= ly && my < ly + lh;
    }

    /** Identifiants de l'onglet, filtrés par la recherche. */
    List<String> items() {
        List<String> all = tab == 0 ? AtelierAnimExtras.fxIds() : AtelierAnimExtras.sounds();
        String q = query.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String id : all) {
            if (q.isEmpty() || label(id).toLowerCase(Locale.ROOT).contains(q)) {
                out.add(id);
            }
        }
        return out;
    }

    static String label(String id) {
        return AnimEvents.dataFx(id) ? AtelierAnimFx.effect(id) : id.replace(AnimEvents.SOUND_SPACE + ":", "");
    }

    static String type(int tab) {
        return tab == 0 ? AnimEvents.FX : AnimEvents.SOUND;
    }

    // ---------------------------------------------------------------- dessin

    void draw(GuiGraphics g) {
        AtelierScreen s = ed.screen;
        lw = width();
        lx = tl.x + tl.w - 1 - lw;
        ly = tl.ruler();
        lh = tl.bottom() - ly;
        g.fill(lx, ly, lx + lw, ly + lh, AtelierTheme.HEADER);
        g.fill(lx, ly, lx + 1, ly + lh, AtelierTheme.SEPARATOR);
        if (!isOpen()) {
            s.ui.iconButton(g, lx + 1, ly + 1, 10, AtelierIcons.CHEVRON_LEFT, s.t("anim.events_library"), false,
                    () -> show(true, tab));
            AtelierIcons.draw(g, AtelierIcons.SPARKLE, lx + 2, ly + 16, 8, AtelierTheme.TEXT_FAINT);
            AtelierIcons.draw(g, AtelierIcons.SOUND, lx + 2, ly + 28, 8, AtelierTheme.TEXT_FAINT);
            hovered = null;
            AtelierAnimFx.preview(null, 0);
            return;
        }
        int x = lx + 2, w = lw - 3, y = ly + 1;
        // Onglets Effets | Sons, puis le bouton qui replie.
        int half = (w - 12) / 2;
        for (int i = 0; i < 2; i++) {
            int which = i, bx = x + i * half;
            String label = s.t(i == 0 ? "anim.library.fx" : "anim.library.sound");
            AtelierUi.control(g, bx, y, half, 12, s.hover("lib:tab" + i, bx, y, half, 12), tab == i);
            AtelierUi.small(g, tl.font(), AtelierUi.fit(tl.font(), label, Math.round((half - 4) / AtelierUi.smallScale())),
                    bx + 3, y + 3, tab == i ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM);
            s.hot(bx, y, half, 12, "lib:tab" + i, () -> {
                tab = which;
                scroll = 0;
                sel = 0;
            }, label, "");
        }
        s.ui.iconButton(g, x + w - 11, y + 1, 10, AtelierIcons.CHEVRON_RIGHT, s.t("anim.library.close"), false,
                () -> show(false, tab));
        y += 14;
        boolean typing = tl.typing == 1;
        AtelierUi.well(g, x, y, w, 12, s.hover("lib:search", x, y, w, 12), typing ? 3 : 0);
        AtelierIcons.draw(g, AtelierIcons.SEARCH, x + 2, y + 2, 8, AtelierTheme.TEXT_DIM);
        String text = query.isEmpty() && !typing ? s.t("anim.library.search") : query + (typing && s.ticks / 10 % 2 == 0
                ? "_" : "");
        AtelierUi.small(g, tl.font(), AtelierUi.fit(tl.font(), text, Math.round((w - 14) / AtelierUi.smallScale())),
                x + 12, y + 3, query.isEmpty() && !typing ? AtelierTheme.TEXT_FAINT : AtelierTheme.TEXT);
        s.hot(x, y, w, 12, "lib:search", () -> tl.typing = 1, s.t("anim.library.search_tip"), "anim.event_search");
        y += 14;
        int footer = tab == 0 ? 15 : 0;
        listTop = y;
        rows = Math.max(0, (ly + lh - footer - y) / ROW);
        List<String> items = items();
        sel = Math.max(0, Math.min(sel, items.size() - 1));
        scroll = Math.max(0, Math.min(scroll, items.size() - rows));
        if (typing && sel < scroll) {
            scroll = sel;
        } else if (typing && sel >= scroll + rows) {
            scroll = sel - rows + 1;
        }
        String over = null;
        for (int i = 0; i < rows && i + scroll < items.size(); i++) {
            String id = items.get(i + scroll);
            int ry = y + i * ROW;
            String name = "lib:" + id;
            float hover = s.hover(name, x, ry, w, ROW);
            AtelierUi.row(g, x, ry, w, ROW, hover, typing && i + scroll == sel);
            AtelierIcons.draw(g, tab == 0 ? AtelierIcons.SPARKLE : AtelierIcons.SOUND, x + 2, ry + 2, 7,
                    tab == 0 ? AtelierTheme.ARCANE : AtelierTheme.SUCCESS);
            AtelierUi.small(g, tl.font(), AtelierUi.fit(tl.font(), label(id), Math.round((w - 12)
                    / AtelierUi.smallScale())), x + 11, ry + 2, hover > 0.5f ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM);
            int length = tab == 0 ? AtelierAnimDurations.fx(id) : AtelierAnimDurations.sound(id);
            s.hot(x, ry, w, ROW, name, () -> press(id), label(id) + " · " + length + " t · "
                    + s.t("anim.library.drag_tip"), "");
            if (s.mouseX() >= x && s.mouseX() < x + w && s.mouseY() >= ry && s.mouseY() < ry + ROW && ed.drag == 0
                    && !s.over.blocking()) {
                over = id;
            }
        }
        if (items.isEmpty() && rows > 0) {
            AtelierUi.small(g, tl.font(), s.t("anim.library.none"), x + 3, y + 2, AtelierTheme.TEXT_FAINT);
        }
        if (footer > 0) {
            s.button(g, x, ly + lh - 15, ed.tr("anim.library.new_fx"), false, () -> ed.events.newEffect(ed.tick()));
        }
        hover(over);
    }

    /** Survol : un effet joue sur le modèle ; un son se fait entendre une fois après un court arrêt. */
    private void hover(String id) {
        if (id == null ? hovered != null : !id.equals(hovered)) {
            hovered = id;
            hoverSince = ed.screen.ticks;
            heard = false;
        }
        AtelierAnimFx.preview(tab == 0 && id != null && AnimEvents.dataFx(id) ? id : null, hoverSince);
        if (tab == 1 && id != null && !heard && ed.screen.ticks - hoverSince >= 8) {
            heard = true;
            ResourceLocation rl = ResourceLocation.tryParse(id);
            SoundEvent sound = rl == null ? null : BuiltInRegistries.SOUND_EVENT.get(rl);
            if (sound != null) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1, 0.6f));
            }
        }
    }

    /** Étiquette qui suit le curseur pendant qu'une ligne est tirée (et l'os visé dans la vue). */
    void ghost(GuiGraphics g) {
        if (ed.drag != AtelierAnimTrackInput.LIBRARY || dragId == null) {
            return;
        }
        AtelierScreen s = ed.screen;
        String text = label(dragId);
        String bone = s.inView(s.mouseX(), s.mouseY()) ? ed.screen.anim.input.track.boneUnder(s.mouseX(), s.mouseY())
                : null;
        if (bone != null) {
            text += " → " + bone;
        }
        int w = tl.font().width(text) + 16;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        AtelierUi.floating(g, s.mouseX() + 8, s.mouseY() + 6, w, 13);
        AtelierIcons.draw(g, dragTab == 0 ? AtelierIcons.SPARKLE : AtelierIcons.SOUND, s.mouseX() + 10,
                s.mouseY() + 8, 9, AtelierTheme.AMBER);
        g.drawString(tl.font(), text, s.mouseX() + 21, s.mouseY() + 9, AtelierTheme.TEXT, false);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- gestes, clavier

    /** Appui sur une ligne : début d'un glisser (un clic sans glisser pose à la tête de lecture). */
    void press(String id) {
        dragId = id;
        dragTab = tab;
        ed.drag = AtelierAnimTrackInput.LIBRARY;
        ed.screen.anim.input.track.beginPress();
    }

    /** Point de la ligne d'un identifiant (onglet changé au besoin, liste défilée), ou {@code null}. */
    int[] itemPoint(String id) {
        int which = AtelierAnimExtras.sounds().contains(id) ? 1 : 0;
        if (!isOpen() || which != tab) {
            show(true, which);
            return null;
        }
        int i = items().indexOf(id);
        if (i < 0 || rows <= 0) {
            return null;
        }
        if (i < scroll || i >= scroll + rows) {
            scroll = i;
            return null;
        }
        return new int[] {lx + lw / 2, listTop + (i - scroll) * ROW + ROW / 2};
    }

    boolean scrolled(double mx, double my, double delta) {
        if (!inside(mx, my)) {
            return false;
        }
        scroll -= (int) Math.signum(delta) * 2;
        return true;
    }

    /** Touche E : bibliothèque ouverte, recherche active. */
    void search() {
        open = true;
        tl.typing = 1;
        openedAt = ed.screen.ticks;
        query = "";
        sel = 0;
        scroll = 0;
    }

    /** Touches pendant une saisie de la ligne de temps : toutes prises tant qu'elle dure. */
    boolean searchKey(int key) {
        if (tl.typing == 0) {
            return false;
        }
        boolean filter = tl.typing == 2;
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> {
                if (filter) {
                    tl.rows.filter = "";
                } else {
                    query = "";
                }
                tl.typing = 0;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                tl.typing = 0;
                List<String> items = items();
                if (!filter && !items.isEmpty()) {
                    String id = items.get(Math.max(0, Math.min(sel, items.size() - 1)));
                    ed.events.add(type(tab), id, ed.tick(), ed.bone);
                }
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (filter && !tl.rows.filter.isEmpty()) {
                    tl.rows.filter = tl.rows.filter.substring(0, tl.rows.filter.length() - 1);
                } else if (!filter && !query.isEmpty()) {
                    query = query.substring(0, query.length() - 1);
                    sel = 0;
                }
            }
            case GLFW.GLFW_KEY_DOWN -> sel++;
            case GLFW.GLFW_KEY_UP -> sel = Math.max(0, sel - 1);
            case GLFW.GLFW_KEY_TAB -> {
                if (!filter) {
                    tab = 1 - tab;
                    sel = 0;
                    scroll = 0;
                }
            }
            default -> {
            }
        }
        return true;
    }

    boolean typed(char c) {
        if (tl.typing == 0 || c < ' ') {
            return false;
        }
        char low = Character.toLowerCase(c);
        if (openedAt == ed.screen.ticks && tl.typing == 1 && query.isEmpty()) {
            openedAt = -1;
            return true;
        }
        openedAt = -1;
        if (tl.typing == 2) {
            if (tl.rows.filter.length() < 32) {
                tl.rows.filter += low;
            }
        } else if (query.length() < 48) {
            query += low;
            sel = 0;
            scroll = 0;
        }
        return true;
    }
}
