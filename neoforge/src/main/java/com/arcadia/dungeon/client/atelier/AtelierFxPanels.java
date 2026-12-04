package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxPresets;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Panneaux « Effets » (bibliothèque : créer depuis un modèle de départ, dupliquer, supprimer, ouvrir) et « Calques »
 * (ajouter par sorte, dupliquer, supprimer, monter, descendre, masquer, verrouiller, choisir) du mode Effets.
 */
final class AtelierFxPanels {

    private static final int ROW = 14;
    private final AtelierFx fx;
    private final AtelierScreen s;
    private int libraryScroll;
    private int layerScroll;
    private int[] libraryBox = new int[4];
    private int[] layerBox = new int[4];

    AtelierFxPanels(AtelierFx fx) {
        this.fx = fx;
        this.s = fx.s;
    }

    // ---------------------------------------------------------------- bibliothèque

    void library(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        int bx = x + 2;
        bx = s.ui.iconButton(g, bx, y + 2, 14, AtelierIcons.PLUS, s.t("fx.new"), false, () -> action("fx.new"));
        bx = s.ui.iconButton(g, bx, y + 2, 14, AtelierIcons.COPY, s.t("fx.duplicate"), false,
                () -> action("fx.duplicate"));
        s.ui.iconButton(g, bx, y + 2, 14, AtelierIcons.TRASH, s.t("fx.delete"), false, () -> action("fx.delete"));
        int top = y + 19, rows = Math.max(0, (y + h - top - 2) / ROW);
        libraryBox = new int[] {x, top, w, rows * ROW};
        List<String> ids = AtelierFxSession.ids();
        libraryScroll = Math.max(0, Math.min(libraryScroll, ids.size() - rows));
        Draft current = AtelierFxSession.current();
        Font font = s.font();
        for (int i = 0; i < rows && i + libraryScroll < ids.size(); i++) {
            String id = ids.get(i + libraryScroll);
            int ry = top + i * ROW;
            boolean on = current != null && current.id.equals(id);
            String name = "fxlib:" + id;
            AtelierUi.row(g, x + 1, ry, w - 2, ROW - 1, s.ui.hover(name, x + 1, ry, w - 2, ROW - 1), on);
            int dot = AtelierFxSession.drafted(id) ? AtelierTheme.AMBER : FxLibrary.published(id)
                    ? AtelierTheme.ARCANE : AtelierTheme.TEXT_OFF;
            AtelierIcons.draw(g, AtelierIcons.SPARKLE, x + 4, ry + 2, 9, dot);
            g.drawString(font, AtelierUi.fit(font, id, w - 20 - THUMB), x + 16, ry + 3,
                    on ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM, false);
            thumb(g, x + w - THUMB - 3, ry + 1, ROW - 3, id);
            s.ui.hot(x + 1, ry, w - 2, ROW - 1, name, () -> open(id), id + " · " + s.t(AtelierFxSession.drafted(id)
                    ? "fx.state.draft" : FxLibrary.published(id) ? "fx.state.published" : "fx.state.builtin"), "");
        }
    }

    /** Largeur d'une vignette animée de la bibliothèque (pixels). */
    static final int THUMB = 26;
    /** Calques montrés par vignette au plus. */
    private static final int THUMB_LAYERS = 3;

    /**
     * Vignette animée d'un effet (seulement pour les lignes visibles) : jusqu'à trois calques dessinés, chacun en
     * icône de sa sorte, teint de sa couleur et allumé selon son opacité au temps courant de la boucle ; un trait de
     * progression en bas. Rien n'est lu du disque : un brouillon non ouvert montre sa version publiée.
     */
    private void thumb(GuiGraphics g, int x, int y, int h, String id) {
        FxEffect e = AtelierFxSession.peek(id);
        g.fill(x, y, x + THUMB, y + h, 0xC0101018);
        if (e == null || e.length() <= 0) {
            return;
        }
        int t = s.ticks % Math.max(1, e.length());
        int k = 0;
        for (FxLayer l : e.layers()) {
            if (k >= THUMB_LAYERS) {
                break;
            }
            if (!com.arcadia.dungeon.client.fx.FxPreview.drawn(l.type)) {
                continue;
            }
            float local = t - l.start;
            boolean live = local >= 0 && local <= l.span();
            float a = live ? Math.max(0.15f, Math.min(1, l.prop(com.arcadia.dungeon.core.fx.FxProp.OPACITY,
                    local))) : 0.12f;
            int rgb = l.colorTrack() == null ? 0xFFFFFF : l.color(Math.max(0, local)) & 0xFFFFFF;
            AtelierIcons.draw(g, AtelierFxUi.icon(l.type), x + 1 + k * 8, y + (h - 9) / 2, 9,
                    AtelierTheme.alpha(0xFF000000 | rgb, a));
            k++;
        }
        g.fill(x, y + h - 1, x + Math.round(THUMB * (t + 1f) / e.length()), y + h, AtelierTheme.ARCANE);
    }

    void open(String id) {
        AtelierFxSession.open(id);
        fx.time(0);
        fx.play(true);
    }

    // ---------------------------------------------------------------- calques

    void layers(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        Draft d = fx.draft();
        int bx = x + 2;
        bx = s.ui.iconButton(g, bx, y + 2, 14, AtelierIcons.PLUS, s.t("fx.layer.add"), false,
                () -> action("fx.layer.add"));
        bx = s.ui.iconButton(g, bx, y + 2, 14, AtelierIcons.COPY, s.t("duplicate"), false,
                () -> layerOp("duplicate"));
        bx = s.ui.iconButton(g, bx, y + 2, 14, AtelierIcons.TRASH, s.t("delete"), false, () -> layerOp("delete"));
        bx = s.ui.iconButton(g, bx + 4, y + 2, 14, AtelierIcons.CHEVRON_UP, s.t("fx.layer.up"), false,
                () -> layerOp("up"));
        s.ui.iconButton(g, bx, y + 2, 14, AtelierIcons.CHEVRON_DOWN, s.t("fx.layer.down"), false,
                () -> layerOp("down"));
        int top = y + 19, rows = Math.max(0, (y + h - top - 2) / ROW);
        layerBox = new int[] {x, top, w, rows * ROW};
        List<FxLayer> layers = d.effect().layers();
        layerScroll = Math.max(0, Math.min(layerScroll, layers.size() - rows));
        Font font = s.font();
        for (int i = 0; i < rows && i + layerScroll < layers.size(); i++) {
            int index = i + layerScroll, ry = top + i * ROW;
            FxLayer layer = layers.get(index);
            boolean on = index == d.layer, hidden = d.flag(index, AtelierFxSession.HIDDEN);
            boolean locked = d.flag(index, AtelierFxSession.LOCKED);
            String name = "fxlayer:" + index;
            AtelierUi.row(g, x + 1, ry, w - 2, ROW - 1, s.ui.hover(name, x + 1, ry, w - 30, ROW - 1), on);
            int tint = hidden ? AtelierTheme.TEXT_OFF : on ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM;
            AtelierUi.soft(g, x + 3, ry + 3, 3, ROW - 7, layer.colorTrack() == null ? AtelierTheme.TEXT_OFF
                    : 0xFF000000 | layer.color(0));
            AtelierIcons.draw(g, AtelierFxUi.icon(layer.type), x + 8, ry + 1, 11, tint);
            g.drawString(font, AtelierUi.fit(font, label(layer), w - 52), x + 22, ry + 3, tint, false);
            s.ui.hot(x + 1, ry, w - 30, ROW - 1, name, () -> select(index), label(layer), "");
            int ix = x + w - 28;
            s.ui.iconButton(g, ix, ry + 1, 12, hidden ? AtelierIcons.EYE_OFF : AtelierIcons.EYE, s.t("hide"), false,
                    () -> flag(index, AtelierFxSession.HIDDEN, "hide"));
            s.ui.iconButton(g, ix + 13, ry + 1, 12, locked ? AtelierIcons.LOCK : AtelierIcons.LOCK_OPEN,
                    s.t("fx.layer.lock"), locked, () -> flag(index, AtelierFxSession.LOCKED, "fx.layer.lock"));
        }
    }

    /** Nom affiché d'un calque : son nom, sinon sa sorte. */
    String label(FxLayer layer) {
        return layer.name.isEmpty() ? s.t("fx.type." + layer.type.json()) : layer.name;
    }

    void select(int index) {
        Draft d = fx.draft();
        d.layer = index;
        d.key = -1;
    }

    boolean scrolled(double mx, double my, double delta) {
        if (in(libraryBox, mx, my)) {
            libraryScroll -= (int) Math.signum(delta);
            return true;
        }
        if (in(layerBox, mx, my)) {
            layerScroll -= (int) Math.signum(delta);
            return true;
        }
        return false;
    }

    private static boolean in(int[] r, double mx, double my) {
        return mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3];
    }

    // ---------------------------------------------------------------- opérations

    private void flag(int index, int bit, String label) {
        Draft d = fx.draft();
        int[] flags = d.flags.clone();
        flags[index] ^= bit;
        d.changeLayers(s.t(label), FxEdit.layers(d.effect(), new ArrayList<>(d.effect().layers())), flags, d.layer);
    }

    /** Opération sur le calque choisi : duplicate, delete, hide, up, down, lock. */
    void layerOp(String op) {
        Draft d = fx.draft();
        int i = d.layer;
        FxEffect e = d.effect();
        if (i < 0 || i >= e.layers().size()) {
            return;
        }
        List<Integer> order = new ArrayList<>();
        for (int k = 0; k < d.flags.length; k++) {
            order.add(d.flags[k]);
        }
        switch (op) {
            case "duplicate" -> {
                if (e.layers().size() >= FxEffectLimits.MAX_LAYERS) {
                    s.say("fx.layers_full", AtelierTheme.WARNING, FxEffectLimits.MAX_LAYERS);
                    return;
                }
                order.add(i + 1, order.get(i));
                d.changeLayers(s.t("duplicate"), FxEdit.duplicateLayer(e, i), unbox(order), i + 1);
            }
            case "delete" -> {
                if (e.layers().size() <= 1) {
                    s.say("fx.last_layer", AtelierTheme.WARNING);
                    return;
                }
                order.remove(i);
                d.changeLayers(s.t("delete"), FxEdit.removeLayer(e, i), unbox(order), Math.min(i,
                        e.layers().size() - 2));
            }
            case "up", "down" -> {
                int to = op.equals("up") ? i - 1 : i + 1;
                if (to < 0 || to >= e.layers().size()) {
                    return;
                }
                order.add(to, order.remove(i));
                d.changeLayers(s.t("fx.layer." + op), FxEdit.moveLayer(e, i, to), unbox(order), to);
            }
            case "hide" -> flag(i, AtelierFxSession.HIDDEN, "hide");
            case "lock" -> flag(i, AtelierFxSession.LOCKED, "fx.layer.lock");
            default -> {
            }
        }
    }

    /** Ajoute un calque de cette sorte après le calque choisi. */
    void addLayer(FxLayerType type) {
        Draft d = fx.draft();
        FxEffect e = d.effect();
        if (e.layers().size() >= FxEffectLimits.MAX_LAYERS) {
            s.say("fx.layers_full", AtelierTheme.WARNING, FxEffectLimits.MAX_LAYERS);
            return;
        }
        if (type == FxLayerType.MOTIF && e.motifs().isEmpty()) {
            e = FxEdit.motif(e, 0, AtelierFxTry.blankMotif());
        }
        String sound = type == FxLayerType.SOUND ? AtelierFxProps.sounds().stream().findFirst().orElse("") : "";
        FxLayer layer = FxPresets.layer(type, e.length(), sound);
        int at = Math.max(0, d.layer + 1);
        int[] flags = Arrays.copyOf(d.flags, d.flags.length + 1);
        System.arraycopy(d.flags, at, flags, at + 1, d.flags.length - at);
        flags[at] = 0;
        d.changeLayers(s.t("fx.type." + type.json()), FxEdit.addLayer(e, at, layer), flags, at);
    }

    private static int[] unbox(List<Integer> list) {
        return list.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Familles du menu d'ajout (lot FX2) : les calques libres d'abord, le cercle magique en dernier. */
    static final String[] FAMILIES = {"particles", "volume", "energy", "screen", "compose", "circle"};
    private static final FxLayerType[][] FAMILY_TYPES = {
            {FxLayerType.PARTICLES, FxLayerType.IMAGE, FxLayerType.TRAIL},
            {FxLayerType.SHAPE, FxLayerType.MODEL, FxLayerType.SPHERE, FxLayerType.COLUMN, FxLayerType.WAVE},
            {FxLayerType.LIGHTNING, FxLayerType.ARC, FxLayerType.BEAM, FxLayerType.LIGHT},
            {FxLayerType.FLASH, FxLayerType.SHAKE, FxLayerType.DISTORT, FxLayerType.SOUND},
            {FxLayerType.ZONE, FxLayerType.EFFECT},
            {FxLayerType.RING, FxLayerType.RUNES, FxLayerType.POLYGON, FxLayerType.GLYPHS, FxLayerType.MOTIF}};

    /** Menu d'ajout : les préréglages, puis une entrée par famille, qui ouvre la liste de ses sortes. */
    void addMenu() {
        List<AtelierUi.Item> items = new ArrayList<>();
        items.add(new AtelierUi.Item(s.t("fx.family.presets") + "  >", () -> fx.props.compose.menu(), ""));
        items.add(AtelierUi.Item.separator());
        for (int i = 0; i < FAMILIES.length; i++) {
            if (i == FAMILIES.length - 1) {
                items.add(AtelierUi.Item.separator());
            }
            int f = i;
            items.add(new AtelierUi.Item(s.t("fx.family." + FAMILIES[i]) + "  >", () -> familyMenu(f), ""));
        }
        s.contextMenu(items);
    }

    /** Sortes d'une famille du menu d'ajout. */
    void familyMenu(int family) {
        List<AtelierUi.Item> items = new ArrayList<>();
        for (FxLayerType type : FAMILY_TYPES[family]) {
            items.add(new AtelierUi.Item(s.t("fx.type." + type.json()), () -> addLayer(type), ""));
        }
        s.contextMenu(items);
    }

    /** Actions de la bibliothèque et des calques ; faux si l'identifiant n'est pas d'ici. */
    boolean action(String id) {
        Draft d = fx.draft();
        switch (id) {
            case "fx.new" -> {
                List<String> names = new ArrayList<>(FxPresets.TEMPLATES);
                names.addAll(FxEffectLimits.BUILTIN);
                List<String> labels = names.stream().map(n -> FxPresets.TEMPLATES.contains(n)
                        ? s.t("fx.template." + n) : n).toList();
                s.popup("fx.template", labels, label -> {
                    String from = names.get(labels.indexOf(label));
                    s.ask("fx.new_name", name -> create(name, template(from)));
                });
            }
            case "fx.duplicate" -> s.ask("fx.new_name", name -> create(name, d.effect()));
            case "fx.delete" -> delete(d);
            case "fx.layer.add" -> addMenu();
            case "fx.preset.menu" -> fx.props.compose.menu();
            case "fx.layer.lock" -> layerOp("lock");
            case "fx.layer.up" -> layerOp("up");
            case "fx.layer.down" -> layerOp("down");
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Effet de départ : modèle fait ici, ou effet livré. */
    static FxEffect template(String name) {
        if (FxPresets.TEMPLATES.contains(name)) {
            return FxPresets.template(name, AtelierFxProps.sounds().stream().findFirst().orElse(""));
        }
        FxLibrary.Compiled known = FxLibrary.get(name);
        return known != null ? known.effect : FxPresets.template("empty", "");
    }

    /** Nouvel effet (nom contrôlé) ; refusé si le nom est pris par un effet existant. */
    boolean create(String name, FxEffect from) {
        if (!FxEffectLimits.validId(name)) {
            s.say("fx.bad_name", AtelierTheme.DANGER, name);
            return false;
        }
        if (AtelierFxSession.ids().contains(name)) {
            s.say("fx.name_taken", AtelierTheme.DANGER, name);
            return false;
        }
        AtelierFxSession.create(name, from);
        fx.time(0);
        fx.play(true);
        s.say("fx.created", AtelierTheme.SUCCESS, name);
        return true;
    }

    /**
     * Suppression sans confirmation (MCP) : brouillon oublié, effet publié retiré du serveur par le paquet de l'écran.
     * Rend un refus, ou une chaîne vide.
     */
    String deleteNow() {
        String id = fx.draft().id;
        boolean published = FxLibrary.published(id);
        if (!published && !AtelierFxSession.drafted(id)) {
            return FxEffectLimits.BUILTIN.contains(id) ? "shipped effect: it cannot be deleted, only overridden"
                    : "nothing to delete: " + id + " is neither drafted nor published";
        }
        if (published && FxPublish.sending()) {
            return "a publication is still being sent; call again in a moment";
        }
        AtelierFxSession.dropDraft(id);
        if (published) {
            FxPublish.reset(id);
        }
        s.say("fx.deleted", AtelierTheme.TEXT_DIM, id);
        return "";
    }

    /** Supprime le brouillon ; un effet publié est retiré du serveur (après confirmation). */
    private void delete(Draft d) {
        String id = d.id;
        boolean published = FxLibrary.published(id);
        if (FxEffectLimits.BUILTIN.contains(id) && !published && !AtelierFxSession.drafted(id)) {
            s.say("fx.builtin", AtelierTheme.WARNING, id);
            return;
        }
        s.over.confirm(Component.translatable(AtelierScreen.K + (published ? "fx.confirm_unpublish"
                : "fx.confirm_delete"), id).getString(), s.t("fx.delete"), () -> {
            AtelierFxSession.dropDraft(id);
            if (published) {
                FxPublish.reset(id);
            }
            s.say("fx.deleted", AtelierTheme.TEXT_DIM, id);
        });
    }
}
