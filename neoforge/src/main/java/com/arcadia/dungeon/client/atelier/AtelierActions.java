package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Opérations de l'Atelier sur le document : table « identifiant d'action → geste » (la même pour les menus, les
 * boutons, les raccourcis et la palette de commandes), édition, publication et suivi de la réponse du serveur,
 * onglets de documents, menus de la barre du haut.
 */
final class AtelierActions extends AtelierPublish {

    private final Map<String, Runnable> table = new LinkedHashMap<>();
    private final List<List<AtelierUi.Menu>> menus = new ArrayList<>(java.util.Arrays.asList(null, null, null));

    AtelierActions(AtelierScreen screen) {
        super(screen);
        fill();
    }

    private void fill() {
        table.put("undo", this::undo);
        table.put("redo", this::redo);
        table.put("undo_list", () -> s.over.undoList(true));
        table.put("copy", () -> s.say("copied", AtelierTheme.TEXT_DIM, doc.copy()));
        table.put("paste", doc::paste);
        table.put("duplicate", this::duplicate);
        table.put("delete", this::delete);
        table.put("rename", this::startRename);
        table.put("select_all", this::selectAll);
        table.put("hide", this::hideSelected);
        table.put("add_cube", this::addCube);
        table.put("add_bone", this::addBone);
        for (int i = 0; i < 4; i++) {
            int n = i;
            table.put("tool." + i, () -> s.tool = n);
            table.put("view." + i, () -> s.camera.preset(n));
        }
        table.put("mirror", () -> {
            if (s.tab == 1) {
                s.paint.mirror = !s.paint.mirror;
            } else {
                doc.mirrorX = !doc.mirrorX;
            }
        });
        table.put("space", () -> {
            s.prefs.space = 1 - s.prefs.space;
            s.prefs.save();
        });
        for (int i = 0; i < AtelierPaint.TOOLS.length; i++) {
            int n = i;
            table.put("paint." + AtelierPaint.TOOLS[i], () -> s.paint.tool = n);
        }
        table.put("wire", () -> s.wire = !s.wire);
        table.put("background", () -> s.background = (s.background + 1) % 3);
        table.put("player", () -> s.player = !s.player);
        table.put("center", () -> s.view.center());
        table.put("frame", () -> s.view.frame());
        table.put("preview", () -> playPreview(!s.preview.active(), s.preview.anim));
        table.put("mode.next", () -> s.tab((s.tab + 1) % 3));
        table.put("tab.next", this::nextTab);
        table.put("palette", () -> s.over.palette(true));
        table.put("keys", () -> s.over.keys(true));
        table.put("scale.up", () -> s.scale(Math.min(AtelierScale.max(window()), current() + 1)));
        table.put("scale.down", () -> s.scale(Math.max(1, current() - 1)));
        table.put("scale.auto", () -> s.scale(0));
        table.put("search", () -> {
            s.dock.open("structure");
            s.editing = AtelierScreen.SEARCH;
        });
        table.put("publish", () -> {
            if (s.tab == 2) {
                s.anim.publish();
            } else {
                publish();
            }
        });
        table.put("export", this::export);
        table.put("import", () -> s.popup("import", AtelierClient.imports(), name -> guard("confirm.replace",
                "import", () -> importFileLater(name))));
        table.put("new_from", () -> s.popup("new_from", allModels(), id -> guard("confirm.replace", "new_from",
                () -> {
                    AtelierDoc other = AtelierClient.current(id);
                    if (other != null) {
                        doc.label(s.t("new_from"));
                        doc.replace(other.model(), other.pixels());
                        doc.label("");
                        s.say("imported", AtelierTheme.SUCCESS, id);
                    }
                })));
        table.put("history", this::askHistory);
        table.put("new_model", () -> {
            s.onClose();
            net.minecraft.client.Minecraft.getInstance().setScreen(new AtelierNewScreen(doc.id));
        });
        table.put("reset", () -> {
            if (com.arcadia.dungeon.core.model.ModelLimits.custom(doc.id)) {
                // Modèle personnalisé : il n'a pas de défaut, c'est une suppression (le serveur la refuse s'il sert).
                s.over.confirm(s.t("confirm.delete_model"), s.t("delete_model"), this::resetDefault);
            } else if (doc.dirty || ModelLibrary.overridden(doc.id)) {
                s.over.confirm(s.t("confirm.reset"), s.t("reset"), this::resetDefault);
            } else {
                resetDefault();
            }
        });
        table.put("uv_pack", this::packUv);
        table.put("paint.grow", this::growTexture);
        table.put("paint.png", () -> guard("confirm.png", "paint.png", this::importPng));
        table.put("menu.models", () -> AtelierClient.open(""));
        table.put("menu.close", s::onClose);
        table.put("help", () -> s.over.help = !s.over.help);
        table.put("ingame.spawn", game::spawn);
        table.put("ingame.despawn", game::despawn);
        table.put("ingame.play", () -> game.play(false));
        table.put("ingame.rest", () -> game.play(true));
        table.put("ingame.playat", () -> game.playAt(false));
        table.put("ingame.stop", () -> game.playAt(true));
        table.put("ingame.detach", game::detach);
        AtelierImageActions.register(table, s);
        for (String id : AtelierDock.ALL_PANELS) {
            table.put("dock." + id, () -> s.dock.toggle(id));
        }
        for (String grid : com.arcadia.dungeon.core.ui.DockLayout.GRIDS) {
            table.put("views." + grid, () -> s.dock.grid(grid));
        }
        table.put("views.next", () -> s.views.next());
        for (String preset : AtelierDock.PRESETS) {
            table.put("layout." + preset, () -> s.dock.applyPreset(preset));
        }
        table.put("layout.reset", () -> {
            s.dock.reset();
            s.say("dock.reset", AtelierTheme.TEXT_DIM);
        });
        table.put("layout.save", () -> s.ask("layout.ask_name", name -> s.say(s.dock.saveNamed(name)
                ? "dock.saved" : "dock.full", AtelierTheme.TEXT_DIM, name)));
        table.put("layout.delete", () -> s.popup("layout.delete", s.dock.named(), name -> {
            s.dock.deleteNamed(name);
            s.say("dock.deleted", AtelierTheme.TEXT_DIM, name);
        }));
    }

    /** Menus à refaire (cases des panneaux, dispositions nommées). */
    void dropMenus() {
        for (int i = 0; i < menus.size(); i++) {
            menus.set(i, null);
        }
    }

    /** Menu Disposition : vues, préréglages, dispositions nommées, réinitialisation. */
    private List<AtelierUi.Item> layoutMenu() {
        List<AtelierUi.Item> out = items("views.1", "views.2h", "views.2v", "views.3", "views.4", "views.next", "",
                "layout.blockbench", "layout.paint_wide", "layout.animation", "");
        for (String name : s.dock.named()) {
            out.add(new AtelierUi.Item(s.t("layout.load") + " " + name, () -> {
                s.dock.loadNamed(name);
                s.say("dock.loaded", AtelierTheme.TEXT_DIM, name);
            }));
        }
        out.addAll(items("layout.save", "layout.delete", "", "layout.reset", "", "scale.up", "scale.down",
                "scale.auto"));
        return out;
    }

    /** Cases des panneaux du mode : cochées si ouverts ; un clic ferme ou rouvre. */
    private List<AtelierUi.Item> panelItems() {
        List<AtelierUi.Item> out = new ArrayList<>();
        for (String id : AtelierDock.panels(s.tab)) {
            int slot = s.dock.slotOf(id);
            out.add(new AtelierUi.Item((s.dock.current().isOpen(id) ? "\u2714 " : "    ") + s.screenTitle(slot),
                    () -> run("dock." + id), AtelierKeys.def("dock." + id) == null ? "" : "dock." + id));
        }
        return out;
    }

    /** Lance {@code action} ; si le document a du travail non publié, demande d'abord dans une fenêtre. */
    private void guard(String message, String button, Runnable action) {
        if (doc.dirty) {
            s.over.confirm(s.t(message), s.t(button), action);
        } else {
            action.run();
        }
    }

    private com.mojang.blaze3d.platform.Window window() {
        return Minecraft.getInstance().getWindow();
    }

    private int current() {
        return (int) Math.round(window().getGuiScale());
    }

    /** Identifiants de toutes les actions, dans l'ordre de la palette de commandes. */
    List<String> ids() {
        List<String> out = new ArrayList<>(table.keySet());
        if (s.tab == 2) {
            for (AtelierKeys.Def def : AtelierAnim.KEYS) {
                out.add(def.id());
            }
        }
        return out;
    }

    /** Exécute une action par son identifiant ; faux si elle n'existe pas. */
    boolean run(String id) {
        if (s.tab == 2 && s.anim.run(id)) {
            return true;
        }
        Runnable action = table.get(id);
        if (action == null) {
            return false;
        }
        doc.label(s.actionLabel(id));
        try {
            action.run();
        } finally {
            doc.label("");
        }
        return true;
    }

    // ---------------------------------------------------------------- menus de la barre du haut

    AtelierUi.Item item(String id) {
        return new AtelierUi.Item(s.actionLabel(id), () -> run(id), AtelierKeys.def(id) == null ? "" : id);
    }

    private List<AtelierUi.Item> items(String... ids) {
        List<AtelierUi.Item> out = new ArrayList<>();
        for (String id : ids) {
            out.add(id.isEmpty() ? AtelierUi.Item.separator() : item(id));
        }
        return out;
    }

    /** Menus selon le mode (les mêmes actions que les boutons et les raccourcis). */
    /** Modèles dont on peut repartir : les personnalisés publiés, puis ceux du mod. */
    private static List<String> allModels() {
        List<String> out = new ArrayList<>(ModelLibrary.customIds());
        out.addAll(ModelLibrary.ids());
        return out;
    }

    List<AtelierUi.Menu> menus() {
        if (menus.get(s.tab) != null) {
            return menus.get(s.tab);
        }
        List<AtelierUi.Menu> out = new ArrayList<>();
        out.add(new AtelierUi.Menu(s.t("menu.file"), items("new_model", "import", "export", "new_from", "", "history", "reset",
                "publish", "", "menu.models", "menu.close")));
        out.add(new AtelierUi.Menu(s.t("menu.edit"), items("undo", "redo", "undo_list", "", "copy", "paste",
                "duplicate", "delete", "rename", "select_all", "hide", "", "add_bone", "add_cube", "search")));
        if (s.tab == 0) {
            out.add(new AtelierUi.Menu(s.t("menu.transform"), items("tool.0", "tool.1", "tool.2", "tool.3", "",
                    "mirror", "space")));
            List<AtelierUi.Item> uv = items("uv_pack", "paint.grow", "paint.png", "");
            uv.addAll(items(AtelierImageActions.UV_MENU));
            out.add(new AtelierUi.Menu(s.t("menu.uv"), uv));
        } else if (s.tab == 1) {
            List<AtelierUi.Item> image = items("paint.grow", "paint.png", "uv_pack", "mirror", "");
            image.addAll(items(AtelierImageActions.IMAGE_MENU));
            out.add(new AtelierUi.Menu(s.t("menu.image"), image));
        } else {
            out.add(new AtelierUi.Menu(s.t("menu.animation"), s.anim.menuAnimation()));
            out.add(new AtelierUi.Menu(s.t("menu.keyframe"), s.anim.menuKeyframe()));
            out.add(new AtelierUi.Menu(s.t("menu.clip"), s.anim.menuClip()));
        }
        List<AtelierUi.Item> view = items("view.0", "view.1", "view.2", "view.3", "", "wire", "background", "player",
                "center", "frame", "preview", "");
        view.addAll(panelItems());
        view.addAll(items("", "mode.next", "tab.next"));
        out.add(new AtelierUi.Menu(s.t("menu.view"), view));
        out.add(new AtelierUi.Menu(s.t("menu.layout"), layoutMenu()));
        out.add(new AtelierUi.Menu(s.t("menu.ingame"), items("ingame.spawn", "ingame.play", "ingame.rest",
                "ingame.despawn", "", "ingame.playat", "ingame.stop", "", "ingame.detach")));
        out.add(new AtelierUi.Menu(s.t("menu.help"), items("help", "keys", "palette")));
        menus.set(s.tab, out);
        return out;
    }

    // ---------------------------------------------------------------- onglets de documents

    void switchTo(AtelierDoc other) {
        if (other != doc) {
            Minecraft.getInstance().setScreen(new AtelierScreen(other));
        }
    }

    private void nextTab() {
        List<AtelierDoc> open = AtelierTabs.open();
        if (open.size() > 1) {
            switchTo(open.get((open.indexOf(doc) + 1) % open.size()));
        }
    }

    /** Ferme un onglet (après confirmation s'il est modifié) ; le dernier ferme l'Atelier. */
    void closeTab(AtelierDoc which) {
        Runnable close = () -> {
            List<AtelierDoc> open = AtelierTabs.open();
            int index = open.indexOf(which);
            AtelierTabs.remove(which);
            if (which == doc && open.isEmpty()) {
                s.onClose();
            } else if (which == doc) {
                switchTo(open.get(Math.min(index, open.size() - 1)));
            }
        };
        if (which.dirty) {
            s.over.confirm(net.minecraft.network.chat.Component.translatable(AtelierScreen.K + "confirm.close",
                    which.id).getString(), s.t("menu.close"), close);
        } else {
            close.run();
        }
    }

    // ---------------------------------------------------------------- édition

    /** Déplace, redimensionne, tourne ou décale le pivot de la sélection (une étape d'annulation). */
    void nudge(int mode, double dx, double dy, double dz) {
        // Hors du mode Édition (Peinture, Animation), la sélection n'est pas montrée : les flèches n'y touchent pas.
        if (s.tab != 0 || doc.selection.isEmpty()) {
            return;
        }
        doc.label(s.t("tool." + Math.max(0, Math.min(3, mode))));
        doc.push();
        doc.label("");
        doc.transform(mode, dx, dy, dz);
    }

    void addCube() {
        Sel at = doc.primary();
        doc.label(s.t("add_cube"));
        Sel made = doc.addCube(at == null ? "" : at.bone());
        doc.label("");
        if (made == null && !doc.room(0, 1)) {
            limit();
        } else {
            s.say(made == null ? "nothing" : "cube_added", AtelierTheme.TEXT_DIM);
        }
    }

    void addBone() {
        Sel at = doc.primary();
        doc.label(s.t("add_bone"));
        Sel made = doc.addBone(at == null ? "" : at.bone());
        doc.label("");
        if (made == null) {
            limit();
        }
    }

    void duplicate() {
        doc.label(s.t("duplicate"));
        int made = doc.duplicate();
        doc.label("");
        if (made < 0) {
            limit();
        }
    }

    /** Avis de refus : l'ajout passerait les plafonds du format (rien n'a changé). */
    private void limit() {
        s.say("limit", AtelierTheme.DANGER, com.arcadia.dungeon.core.model.ModelLimits.MAX_BONES,
                com.arcadia.dungeon.core.model.ModelLimits.MAX_CUBES);
        UiSounds.tick(0.6f);
    }

    /** Vrai si l'action touche un os visé par les animations et n'a pas encore été confirmée (second appel). */
    private boolean guarded(String action) {
        List<String> required = ModelLibrary.requiredBones(doc.id);
        for (Sel sel : doc.selection) {
            if (sel.cube() < 0 && required.contains(sel.bone()) && !confirm.equals(action + sel.bone())) {
                confirm = action + sel.bone();
                s.say("required", AtelierTheme.DANGER, sel.bone());
                UiSounds.tick(0.6f);
                return true;
            }
        }
        confirm = "";
        return false;
    }

    void delete() {
        if (!guarded("delete")) {
            doc.label(s.t("delete"));
            doc.delete();
            doc.label("");
        }
    }

    boolean rename(String name) {
        Sel sel = doc.primary();
        if (sel == null || guarded("rename")) {
            return false;
        }
        doc.label(s.t("rename"));
        boolean done = doc.rename(sel, name);
        doc.label("");
        s.say(done ? "renamed" : "bad_name", done ? AtelierTheme.TEXT_DIM : AtelierTheme.DANGER);
        return done;
    }

    boolean reparent(Sel what, String parent) {
        doc.label(s.t("status.reparented").replace("%s", parent));
        boolean done = doc.reparent(what, parent);
        doc.label("");
        s.say(done ? "reparented" : "bad_parent", done ? AtelierTheme.TEXT_DIM : AtelierTheme.DANGER, parent);
        return done;
    }

    void undo() {
        s.say((s.tab == 2 ? s.anim.undo() : doc.undo()) ? "undone" : "nothing", AtelierTheme.TEXT_DIM);
    }

    void redo() {
        s.say((s.tab == 2 ? s.anim.redo() : doc.redo()) ? "redone" : "nothing", AtelierTheme.TEXT_DIM);
    }

    void startRename() {
        if (doc.primary() != null) {
            s.editing = AtelierScreen.RENAME;
            s.buffer = "";
        }
    }

    /** Tous les cubes des os visibles et non verrouillés. */
    void selectAll() {
        doc.selection.clear();
        for (Bone bone : doc.model().bones()) {
            for (int i = 0; bone.visible() && !doc.locked.contains(bone.name()) && i < bone.cubes().size(); i++) {
                doc.selection.add(new Sel(bone.name(), i));
            }
        }
    }

    /** Masque ou montre les os de la sélection. */
    void hideSelected() {
        List<String> seen = new ArrayList<>();
        for (Sel sel : List.copyOf(doc.selection)) {
            if (!seen.contains(sel.bone())) {
                seen.add(sel.bone());
                doc.toggle(sel.bone(), 0);
            }
        }
    }

    void packUv() {
        // Îles verrouillées : seuls les cubes libres sont rangés autour d'elles.
        s.say((doc.uvLocked.isEmpty() ? AtelierUv.repack(doc) : s.uvt.packUnlocked()) ? "packed" : "too_big", AtelierTheme.TEXT_DIM, doc.width(), doc.height());
    }

    void growTexture() {
        s.say(AtelierUv.resize(doc, Math.min(512, doc.width() * 2), Math.min(512, doc.height() * 2)) ? "packed"
                : "too_big", AtelierTheme.TEXT_DIM, doc.width(), doc.height());
    }

    void importPng() {
        // m3 : PNG lu et décodé hors du fil de rendu, appliqué au retour.
        AtelierDoc target = doc;
        AtelierClient.importPngLater(target, ok -> s.say(ok ? "imported" : "no_png", AtelierTheme.TEXT_DIM,
                target.id + ".png"));
    }

    /** m3 : import depuis le menu, lecture et analyse hors du fil de rendu ; {@link #importFile} reste synchrone. */
    void importFileLater(String name) {
        AtelierDoc target = doc;
        target.label(s.t("import"));
        AtelierClient.importFileLater(target, name, problem -> {
            target.label("");
            if (problem.isEmpty()) {
                target.forgetMarks();
                s.say("imported", AtelierTheme.SUCCESS, name);
            } else {
                s.status(problem, AtelierTheme.DANGER);
            }
        });
    }

    void playPreview(boolean on, int which) {
        if (!s.preview.available()) {
            s.say("no_preview", AtelierTheme.DANGER);
            return;
        }
        if (on) {
            AtelierView.sync(doc);
            s.preview.show(doc);
            s.preview.play(which);
        } else {
            s.preview.stop();
        }
    }

    String importFile(String name) {
        doc.label(s.t("import"));
        String problem = AtelierClient.importFile(doc, name);
        doc.label("");
        if (problem.isEmpty()) {
            // Autre modèle : les verrous et les faces choisies de l'ancien ne valent plus.
            doc.forgetMarks();
            s.say("imported", AtelierTheme.SUCCESS, name);
        } else {
            s.status(problem, AtelierTheme.DANGER);
        }
        return problem;
    }

    void export() {
        s.say("exported", AtelierTheme.SUCCESS, AtelierClient.export(doc, doc.id).getFileName().toString());
    }
}
