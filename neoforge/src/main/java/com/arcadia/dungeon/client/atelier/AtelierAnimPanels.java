package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimCurve;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Panneaux et menus de l'onglet « Animer » : outils de la barre d'outils, menus « Animation » et « Image clé »,
 * panneau des états (code ou clip), panneau Image clé (valeurs de l'os au temps courant), menus contextuels.
 */
final class AtelierAnimPanels {

    private static final int[] TOOL_ICONS = {AtelierIcons.ROTATE, AtelierIcons.MOVE, AtelierIcons.IK};
    private static final int ROW = AtelierTheme.ROW, FIELD = AtelierTheme.FIELD_H;

    private final AtelierAnimClip ed;
    private final AtelierAnimPose poses;
    /** Dernier rectangle dessiné de la liste des états (clic droit). */
    private int statesX, statesY, statesW, statesH;

    AtelierAnimPanels(AtelierAnimClip ed, AtelierAnimPose poses) {
        this.ed = ed;
        this.poses = poses;
    }

    private Font font() {
        return Minecraft.getInstance().font;
    }

    // ---------------------------------------------------------------- barre d'outils, menus

    /** Outils du mode Animation, dans la barre d'outils de l'écran ; le reste est dans les menus. */
    void toolbar(GuiGraphics g) {
        AtelierScreen s = ed.screen;
        for (int i = 0; i < 3; i++) {
            int t = i;
            s.flowIcon(g, 0, TOOL_ICONS[i], ed.tr("anim.tool." + i), ed.tool == i, () -> ed.tool = t);
        }
        s.flowIcon(g, 8, AtelierIcons.KEY, ed.tr("anim.key"), false, ed::keySelected);
        s.flowIcon(g, 0, AtelierIcons.MIRROR, ed.tr("anim.mirror_pose"), false, poses::mirrorPose);
        s.flowIcon(g, 8, AtelierIcons.ONION, ed.tr("anim.onion"), ed.onion, () -> ed.onion = !ed.onion);
        s.flowIcon(g, 0, AtelierIcons.PERSON, ed.tr("anim.entity"), ed.entity, () -> ed.entity(!ed.entity));
        s.flowIcon(g, 0, AtelierIcons.PARTICLES, ed.tr("anim.events_shown"), AtelierAnimFx.shown(),
                () -> AtelierAnimFx.show(!AtelierAnimFx.shown()));
        s.flow(g, 8, ed.tr("anim.bake"), false, poses::bake);
        s.flow(g, 0, ed.tr("anim.to_code"), false, ed.files::backToCode);
    }

    private AtelierUi.Item item(String key, Runnable action) {
        return new AtelierUi.Item(ed.tr(key).getString(), action);
    }

    /** Entrée dont le libellé est celui de son raccourci (montré à droite dans le menu). */
    private AtelierUi.Item keyed(String id) {
        return new AtelierUi.Item(ed.tr(id).getString(), () -> ed.screen.anim().run(id), id);
    }

    private void importPopup() {
        ed.screen.popup("import", AtelierClient.animImports(), ed.files::importFile);
    }

    private void exportNow() {
        ed.screen.say("exported", AtelierTheme.SUCCESS, ed.files.export().getFileName().toString());
    }

    /** Précision de cuisson Bézier de l'export Bedrock, montrée dans son libellé ; un clic passe à la suivante. */
    private AtelierUi.Item bakeItem() {
        AtelierPrefs prefs = AtelierPrefs.get();
        String now = ed.tr("anim.bake_precision." + prefs.bake).getString();
        return new AtelierUi.Item(net.minecraft.network.chat.Component.translatable(AtelierScreen.K
                + "anim.bake_precision", now).getString(), () -> {
            prefs.bake = (prefs.bake + 1) % AtelierPrefs.BAKE.length;
            prefs.save();
            ed.screen.say("anim.bake_precision", AtelierTheme.TEXT_DIM,
                    ed.tr("anim.bake_precision." + prefs.bake).getString());
        });
    }

    /** Menu « Animation » : clip de l'état (cuisson du code, fichiers, publication) et aides de la vue. */
    List<AtelierUi.Item> menuAnimation() {
        List<AtelierUi.Item> out = new ArrayList<>(List.of(item("anim.bake", poses::bake),
                item("anim.import", this::importPopup),
                item("anim.export", this::exportNow),
                bakeItem(),
                item("anim.to_code", ed.files::backToCode),
                item("anim.publish", ed.files::publish),
                keyed("anim.onion"),
                keyed("anim.entity"),
                AtelierUi.Item.separator()));
        out.addAll(ed.extras.stateItems());
        return out;
    }

    /** Menu « Couches » : couche éditée, mode, poids, masque. */
    List<AtelierUi.Item> menuLayers() {
        return ed.extras.layerItems();
    }

    /** Menu « Événements » : son, effet, secousse au temps courant. */
    List<AtelierUi.Item> menuEvents() {
        return ed.extras.eventItems();
    }

    /** Menu « Image clé » : clé au temps courant, poses (copier, coller, miroir, bibliothèque). */
    List<AtelierUi.Item> menuKeyframe() {
        return List.of(keyed("anim.key"),
                keyed("anim.copy_pose"),
                item("anim.paste_pose", () -> poses.pastePose(false)),
                item("anim.paste_mirror", () -> poses.pastePose(true)),
                keyed("anim.mirror_pose"),
                item("anim.save_pose", poses::savePose),
                item("anim.library", poses::libraryPopup));
    }

    // ---------------------------------------------------------------- menus contextuels

    /** Menu « Clip » : couches (mode, poids, masque) puis événements (son, effet, secousse). */
    List<AtelierUi.Item> menuClip() {
        List<AtelierUi.Item> out = new ArrayList<>(menuLayers());
        out.add(AtelierUi.Item.separator());
        out.addAll(menuEvents());
        return out;
    }

    /** Clic droit sur une clé (feuille ou courbes) : supprimer, copier, coller, interpolation, repère, événement. */
    List<AtelierUi.Item> keyMenu(int tick) {
        List<AtelierUi.Item> out = new ArrayList<>();
        out.add(keyed("anim.delete_keys"));
        out.add(keyed("anim.copy"));
        out.add(keyed("anim.paste"));
        out.add(keyed("anim.duplicate"));
        out.add(AtelierUi.Item.separator());
        for (int i = 0; i < 3; i++) {
            int interp = i;
            out.add(item("anim.interp." + AnimCurve.INTERP[i], () -> ed.interp(interp)));
        }
        if (ed.curves) {
            out.add(item("anim.handle_auto", ed::autoHandles));
        }
        out.add(AtelierUi.Item.separator());
        out.add(keyed("anim.marker"));
        out.addAll(AtelierAnimInput.addItems(ed, tick));
        return out;
    }

    /** Clic droit sur une piste (ou dans le vide des courbes) : clé ici, coller, poses, repère, événement. */
    List<AtelierUi.Item> trackMenu(int tick) {
        List<AtelierUi.Item> out = new ArrayList<>(List.of(keyed("anim.key"),
                keyed("anim.paste"),
                AtelierUi.Item.separator(),
                keyed("anim.copy_pose"),
                item("anim.paste_pose", () -> poses.pastePose(false)),
                item("anim.paste_mirror", () -> poses.pastePose(true)),
                keyed("anim.mirror_pose"),
                AtelierUi.Item.separator(),
                keyed("anim.marker")));
        out.addAll(AtelierAnimInput.addItems(ed, tick));
        return out;
    }

    /** Clic droit sur le nom d'un os : canaux, repli des enfants, pistes vides, puis le menu de piste. */
    List<AtelierUi.Item> boneMenu(String bone, AtelierAnimRows rows) {
        List<AtelierUi.Item> out = new ArrayList<>();
        out.add(item("anim.channels", () -> rows.channels(bone, !rows.opened.contains(bone))));
        out.add(item(rows.folded.contains(bone) ? "anim.tl_unfold" : "anim.tl_fold", () -> {
            if (!rows.folded.remove(bone)) {
                rows.folded.add(bone);
            }
        }));
        out.add(item("anim.tracks_empty", () -> rows.hideEmpty = !rows.hideEmpty));
        out.add(AtelierUi.Item.separator());
        out.addAll(trackMenu(ed.tick()));
        return out;
    }

    /** Clic droit sur la règle : repère d'impact, clé, boucle, fin du clip, durée, événement. */
    List<AtelierUi.Item> rulerMenu() {
        List<AtelierUi.Item> out = new ArrayList<>(List.of(keyed("anim.marker"), keyed("anim.key"),
                AtelierUi.Item.separator(), keyed("anim.loop"),
                item("anim.end." + AnimClip.ENDS[ed.clip.end], ed::cycleEnd),
                item("anim.length_ask", () -> ed.screen.anim.timeline.transport.askLength()),
                keyed("anim.view_all"), AtelierUi.Item.separator()));
        out.addAll(AtelierAnimInput.addItems(ed, ed.tick()));
        return out;
    }

    /** Clic droit sur un bloc d'événement : modifier l'effet, attache, dupliquer, copier, supprimer, ajouter. */
    List<AtelierUi.Item> blockMenu(int tick) {
        AtelierAnimEvents ev = ed.events;
        List<AtelierUi.Item> out = new ArrayList<>();
        List<AnimClip.Event> list = ev.selection();
        if (list.size() == 1 && com.arcadia.dungeon.core.anim.AnimEvents.dataFx(list.get(0).id())) {
            out.add(item("anim.event.edit_fx", ev::editEffect));
        }
        out.add(item("anim.duplicate", ev::duplicate));
        out.add(item("anim.copy", ev::copy));
        out.add(item("anim.event.delete", ev::delete));
        out.add(AtelierUi.Item.separator());
        out.addAll(AtelierAnimInput.addItems(ed, tick));
        return out;
    }

    /** Clic droit dans le vide d'une piste d'événements : ajouter ici, coller, nouvel effet. */
    List<AtelierUi.Item> laneMenu(int tick) {
        List<AtelierUi.Item> out = new ArrayList<>(AtelierAnimInput.addItems(ed, tick));
        out.add(AtelierUi.Item.separator());
        out.add(new AtelierUi.Item(ed.tr("anim.paste").getString(), () -> ed.events.paste(tick)));
        out.add(item("anim.library.new_fx", () -> ed.events.newEffect(tick)));
        out.add(keyed("anim.event_search"));
        return out;
    }

    /** Clic droit sur un état : son clip (créer depuis le code, publier, revenir au code, fichiers). */
    List<AtelierUi.Item> stateMenu() {
        return List.of(item("anim.bake", poses::bake),
                item("anim.publish", ed.files::publish),
                item("anim.to_code", ed.files::backToCode),
                AtelierUi.Item.separator(),
                item("anim.import", this::importPopup),
                item("anim.export", this::exportNow),
                AtelierUi.Item.separator(),
                ed.extras.stateItems().get(0), ed.extras.stateItems().get(1), ed.extras.stateItems().get(2));
    }

    // ---------------------------------------------------------------- panneau des états

    /** Hauteur voulue du panneau Animations (en-tête compris). */
    int statesHeight() {
        return AtelierTheme.HEAD + 4 + ed.states.size() * ROW;
    }

    /** État sous le curseur dans la liste dessinée, ou {@code null}. */
    String stateAt(double mx, double my) {
        int row = (int) Math.floor((my - statesY - 2) / ROW);
        boolean in = mx >= statesX && mx < statesX + statesW && my >= statesY + 2 && my < statesY + statesH;
        return in && row >= 0 && row < ed.states.size() && statesY + 2 + (row + 1) * ROW <= statesY + statesH
                ? ed.states.get(row) : null;
    }

    Component stateName(String name) {
        // État libre : son nom tel quel (« attack_x » compris).
        return AtelierPreview.label(name, ed.states.indexOf(name) >= ed.fixed);
    }

    /** Panneau Animations : les états du modèle, chacun avec le badge de sa source (code, clip, brouillon). */
    void states(GuiGraphics g, int x, int y, int w, int h) {
        statesX = x;
        statesY = y;
        statesW = w;
        statesH = h;
        int ly = y + 2;
        for (String name : ed.states) {
            if (ly + ROW > y + h) {
                break;
            }
            boolean on = name.equals(ed.state);
            String source = ed.edited.containsKey(name) ? "draft" : ClipLibrary.source(ed.doc.id, name);
            String hot = "state:" + name;
            AtelierUi.row(g, x + 1, ly, w - 2, ROW, ed.screen.hover(hot, x + 1, ly, w - 2, ROW), on);
            // Badge de la source à droite ; omis si le nom de l'état n'aurait plus la place de se lire.
            String badge = ed.tr("anim.source." + source).getString();
            int bw = font().width(badge) + 6, room = w - 12;
            if (bw <= room - 36) {
                int bx = x + w - 5 - bw;
                AtelierUi.soft(g, bx, ly + 1, bw, ROW - 2, AtelierTheme.CONTROL);
                AtelierUi.text(g, font(), badge, bx + 3, ly + 2, source.equals("code") ? AtelierTheme.TEXT_DIM
                        : source.equals("draft") ? AtelierTheme.BRONZE : AtelierTheme.SUCCESS);
                room -= bw + 4;
            }
            AtelierUi.label(g, font(), stateName(name).getString(), x + 7, ly, room, ROW, on ? AtelierTheme.TEXT
                    : AtelierTheme.TEXT_DIM);
            ed.screen.hot(x + 1, ly, w - 2, ROW, hot, () -> ed.state(name));
            ly += ROW;
        }
    }

    // ---------------------------------------------------------------- panneau Image clé

    /** Petit bouton à icône (14 px) avec info-bulle ; rend l'abscisse suivante. */
    private int iconButton(GuiGraphics g, int x, int y, int icon, String name, Component tip, Runnable action) {
        float hover = ed.screen.hover(name, x, y, FIELD, FIELD);
        AtelierUi.control(g, x, y, FIELD, FIELD, hover, false);
        AtelierIcons.draw(g, icon, x + 2, y + 2, FIELD - 4, AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, hover));
        ed.screen.hot(x, y, FIELD, FIELD, name, action, tip.getString(), "");
        return x + FIELD + 2;
    }

    /** Panneau Image clé : os choisi, canal (rotation, position, échelle), valeurs au temps courant, clé choisie. */
    void keyPanel(GuiGraphics g, int x, int y, int w, int h) {
        AnimClip clip = ed.clip;
        String bone = ed.bone;
        int group = ed.group, bottom = y + h;
        int ly = y + 3;
        AtelierUi.label(g, font(), bone.isEmpty() ? ed.tr("anim.no_bone").getString() : bone, x + 6, ly, w - 12, ROW,
                bone.isEmpty() ? AtelierTheme.TEXT_DIM : AtelierTheme.TEXT);
        ly += ROW + 2;
        int seg = (w - 12 - 4) / 3;
        for (int i = 0; i < 3 && ly + FIELD <= bottom; i++) {
            int gi = i, bx = x + 6 + i * (seg + 2);
            String name = "group:" + i;
            AtelierUi.control(g, bx, ly, seg, FIELD, ed.screen.hover(name, bx, ly, seg, FIELD), group == i);
            String text = AtelierUi.fit(font(), ed.tr("anim.group." + AtelierAnimClip.GROUPS[i] + ".short").getString(),
                    seg - 4);
            AtelierUi.text(g, font(), text, bx + (seg - font().width(text)) / 2, ly + (FIELD - 7) / 2,
                    group == i ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM);
            ed.screen.hot(bx, ly, seg, FIELD, name, () -> ed.group = gi, ed.tr("anim.group."
                    + AtelierAnimClip.GROUPS[i]).getString(), "");
        }
        ly += FIELD + 4;
        Component less = ed.tr("anim.less"), more = ed.tr("anim.more");
        for (int axis = 0; !bone.isEmpty() && axis < 3 && ly + FIELD <= bottom; axis++) {
            int ch = group * 3 + axis;
            double v = ed.extras.value(bone, ch);
            double step = group == 0 ? 5 : group == 1 ? 0.5 : 0.1;
            // Champ : pastille d'axe, nom du canal en atténué, valeur à droite (ambre pendant qu'on tire l'axe).
            int fx = x + 6, fw = w - 12 - 2 * (FIELD + 2);
            boolean held = ed.drag == 3 && ed.tool == group && ed.dragAxis == axis;
            AtelierUi.well(g, fx, ly, fw, FIELD, 0, held ? 3 : 0);
            g.fill(fx + 2, ly + 3, fx + 4, ly + FIELD - 3, AtelierTheme.AXIS[axis]);
            String value = String.format(Locale.ROOT, "%.2f", v);
            int vw = font().width(value);
            if (fw - vw - 12 >= font().width(AnimClip.CHANNELS[ch])) {
                AtelierUi.text(g, font(), AnimClip.CHANNELS[ch], fx + 7, ly + (FIELD - 7) / 2, AtelierTheme.TEXT_DIM);
            }
            AtelierUi.text(g, font(), AtelierUi.fit(font(), value, fw - 10), fx + fw - 4 - Math.min(vw, fw - 10),
                    ly + (FIELD - 7) / 2, held ? AtelierTheme.AMBER : clip.keyed(bone, ch) ? AtelierTheme.TEXT
                            : AtelierTheme.TEXT_DIM);
            int bx = iconButton(g, fx + fw + 2, ly, AtelierIcons.MINUS, "nudge-:" + axis, less, () -> {
                ed.push();
                ed.nudge(ch, -step);
            });
            iconButton(g, bx, ly, AtelierIcons.PLUS, "nudge+:" + axis, more, () -> {
                ed.push();
                ed.nudge(ch, step);
            });
            ly += FIELD + 2;
        }
        ly += 2;
        if (!ed.selected.isEmpty() && ly + ROW + FIELD + 3 <= bottom) {
            AnimCurve.Key k = ed.firstSelectedKey();
            AtelierUi.label(g, font(), Component.translatable(AtelierScreen.K + "anim.key_at", ed.selected.first(),
                    ed.selected.size()).getString(), x + 6, ly, w - 12, ROW, AtelierTheme.TEXT_DIM);
            ly += ROW;
            ed.screen.button(g, x + 6, ly, ed.tr("anim.interp." + AnimCurve.INTERP[k == null ? 2 : k.interp]), true,
                    () -> ed.interp(-1));
            ly += FIELD + 3;
        }
        // Couche éditée : un clic passe à la suivante, « + » en ajoute une additive.
        if (ly + FIELD + 2 <= bottom) {
            int lw = w - 12 - (FIELD + 2);
            float hover = ed.screen.hover("layer", x + 6, ly, lw, FIELD);
            AtelierUi.control(g, x + 6, ly, lw, FIELD, hover, ed.layerIndex() > 0);
            AtelierUi.text(g, font(), AtelierUi.fit(font(), ed.extras.layerText(), lw - 6), x + 9,
                    ly + (FIELD - 7) / 2, AtelierTheme.TEXT);
            ed.screen.hot(x + 6, ly, lw, FIELD, "layer", () -> ed.extras.pickLayer(ed.layerIndex() + 1),
                    ed.tr("anim.layer.next").getString() + " : " + ed.extras.layerText(), "");
            iconButton(g, x + 6 + lw + 2, ly, AtelierIcons.PLUS, "layer+", ed.tr("anim.layer.add"),
                    ed.extras::addLayer);
            ly += FIELD + 4;
        }
        // Durées du serveur : en lecture seule, un clip ne les change pas.
        if (ed.serverLength > 0) {
            for (var line : font().split(Component.translatable(AtelierScreen.K + (ed.serverWindup > 0
                    ? "anim.server_attack" : "anim.server_length"), ed.serverLength, ed.serverWindup), w - 12)) {
                if (ly + 9 > bottom) {
                    break;
                }
                g.drawString(font(), line, x + 6, ly, AtelierTheme.TEXT_DIM, false);
                ly += 10;
            }
        }
        String warn = ed.warning();
        if (!warn.isEmpty()) {
            for (var line : font().split(Component.literal(warn), w - 12)) {
                if (ly + 9 > bottom) {
                    break;
                }
                g.drawString(font(), line, x + 6, ly, AtelierTheme.WARNING, false);
                ly += 10;
            }
        }
    }
}
