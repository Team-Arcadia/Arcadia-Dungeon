package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.image.Blend;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Map;

/**
 * Actions de l'éditeur d'image (mode Peinture agrandi) et du dépliage UV à la main (mode Édition agrandi) : leurs
 * identifiants, leurs raccourcis par défaut (proches des éditeurs d'image courants, réassignables) et les listes des
 * menus et du panneau des réglages.
 */
final class AtelierImageActions {

    /** Bits de mode des raccourcis : éditeur d'image ({@code tab} 3) et dépliage UV ({@code tab} 4). */
    static final int IMAGE = 8, UVMODE = 16;
    private static final int C = AtelierKeys.CTRL, S = AtelierKeys.SHIFT, A = AtelierKeys.ALT;

    static final List<AtelierKeys.Def> KEYS = List.of(
            new AtelierKeys.Def("image.mode", GLFW.GLFW_KEY_P, 0, AtelierKeys.PAINT | IMAGE),
            new AtelierKeys.Def("uv.mode", GLFW.GLFW_KEY_U, 0, AtelierKeys.EDIT | UVMODE),
            new AtelierKeys.Def("paint.size_down", GLFW.GLFW_KEY_LEFT_BRACKET, 0, AtelierKeys.PAINT | IMAGE),
            new AtelierKeys.Def("paint.size_up", GLFW.GLFW_KEY_RIGHT_BRACKET, 0, AtelierKeys.PAINT | IMAGE),
            new AtelierKeys.Def("img.tool.brush", GLFW.GLFW_KEY_B, 0, IMAGE),
            new AtelierKeys.Def("img.tool.pencil", GLFW.GLFW_KEY_N, 0, IMAGE),
            new AtelierKeys.Def("img.tool.eraser", GLFW.GLFW_KEY_E, 0, IMAGE),
            new AtelierKeys.Def("img.tool.fill", GLFW.GLFW_KEY_G, 0, IMAGE),
            new AtelierKeys.Def("img.tool.gradient", GLFW.GLFW_KEY_G, S, IMAGE),
            new AtelierKeys.Def("img.tool.line", GLFW.GLFW_KEY_U, S, IMAGE),
            new AtelierKeys.Def("img.tool.rect", GLFW.GLFW_KEY_U, 0, IMAGE),
            new AtelierKeys.Def("img.tool.ellipse", GLFW.GLFW_KEY_U, C | S, IMAGE),
            new AtelierKeys.Def("img.tool.pipette", GLFW.GLFW_KEY_I, 0, IMAGE),
            new AtelierKeys.Def("img.tool.stamp", GLFW.GLFW_KEY_S, 0, IMAGE),
            new AtelierKeys.Def("img.tool.select_rect", GLFW.GLFW_KEY_M, 0, IMAGE),
            new AtelierKeys.Def("img.tool.select_ellipse", GLFW.GLFW_KEY_M, S, IMAGE),
            new AtelierKeys.Def("img.tool.lasso", GLFW.GLFW_KEY_L, 0, IMAGE),
            new AtelierKeys.Def("img.tool.wand", GLFW.GLFW_KEY_W, 0, IMAGE),
            new AtelierKeys.Def("img.tool.move", GLFW.GLFW_KEY_V, 0, IMAGE),
            new AtelierKeys.Def("img.swap_colors", GLFW.GLFW_KEY_X, 0, IMAGE),
            new AtelierKeys.Def("img.select_all", GLFW.GLFW_KEY_A, C, IMAGE),
            new AtelierKeys.Def("img.deselect", GLFW.GLFW_KEY_D, C, IMAGE),
            new AtelierKeys.Def("img.invert", GLFW.GLFW_KEY_I, C | S, IMAGE),
            new AtelierKeys.Def("img.copy", GLFW.GLFW_KEY_C, C, IMAGE),
            new AtelierKeys.Def("img.cut", GLFW.GLFW_KEY_X, C, IMAGE),
            new AtelierKeys.Def("img.paste", GLFW.GLFW_KEY_V, C, IMAGE),
            new AtelierKeys.Def("img.clear", GLFW.GLFW_KEY_DELETE, 0, IMAGE),
            new AtelierKeys.Def("img.layer_add", GLFW.GLFW_KEY_N, C | S, IMAGE),
            new AtelierKeys.Def("img.layer_merge", GLFW.GLFW_KEY_E, C, IMAGE),
            new AtelierKeys.Def("img.hue_up", GLFW.GLFW_KEY_U, C, IMAGE),
            new AtelierKeys.Def("img.zoom_fit", GLFW.GLFW_KEY_0, C, IMAGE | UVMODE),
            new AtelierKeys.Def("img.zoom_max", GLFW.GLFW_KEY_1, C | A, IMAGE | UVMODE),
            new AtelierKeys.Def("uv.rotate_cw", GLFW.GLFW_KEY_R, 0, UVMODE),
            new AtelierKeys.Def("uv.rotate_ccw", GLFW.GLFW_KEY_R, S, UVMODE),
            new AtelierKeys.Def("uv.flip_h", GLFW.GLFW_KEY_H, 0, UVMODE),
            new AtelierKeys.Def("uv.flip_v", GLFW.GLFW_KEY_H, S, UVMODE),
            new AtelierKeys.Def("uv.select_all", GLFW.GLFW_KEY_A, C, UVMODE),
            new AtelierKeys.Def("uv.copy", GLFW.GLFW_KEY_C, C, UVMODE),
            new AtelierKeys.Def("uv.paste", GLFW.GLFW_KEY_V, C, UVMODE),
            new AtelierKeys.Def("uv.snap", GLFW.GLFW_KEY_S, 0, UVMODE),
            new AtelierKeys.Def("uv.box", GLFW.GLFW_KEY_B, 0, UVMODE),
            new AtelierKeys.Def("uv.lock", GLFW.GLFW_KEY_L, 0, UVMODE),
            new AtelierKeys.Def("uv.checker", GLFW.GLFW_KEY_K, 0, UVMODE),
            new AtelierKeys.Def("uv.unwrap", GLFW.GLFW_KEY_W, 0, UVMODE),
            new AtelierKeys.Def("uv.density", GLFW.GLFW_KEY_D, 0, UVMODE),
            new AtelierKeys.Def("uv.move_pixels", GLFW.GLFW_KEY_M, 0, UVMODE));

    static final String[] IMAGE_MENU = {"image.mode", "", "img.select_all", "img.deselect", "img.invert",
            "img.select_islands", "", "img.copy", "img.cut", "img.paste", "img.flip_h", "img.flip_v", "img.rotate",
            "img.scale_up", "img.scale_down", "", "img.layer_add", "img.layer_delete", "img.layer_merge",
            "img.import_png", "img.import_layer", "img.export_png"};

    static final String[] UV_MENU = {"uv.mode", "", "uv.select_all", "uv.rotate_cw", "uv.rotate_ccw", "uv.flip_h",
            "uv.flip_v", "uv.snap", "uv.copy", "uv.paste", "", "uv.align_left", "uv.align_top", "uv.distribute_h",
            "uv.distribute_v", "", "uv.box", "uv.density", "uv.unwrap", "uv.lock", "uv.move_pixels", "uv.checker"};

    private AtelierImageActions() {}

    static void register(Map<String, Runnable> t, AtelierScreen s) {
        t.put("image.mode", () -> {
            s.image.on = !s.image.on;
            if (s.image.on) {
                // À l'ouverture, la planche tient dans la vue, centrée.
                s.image.canvas.zoom = 0;
                s.tab = 1;
                AtelierLayers.ensure(s.doc);
            }
        });
        t.put("uv.mode", () -> {
            s.uvt.on = !s.uvt.on;
            if (s.uvt.on) {
                s.uvt.reframe();
                s.tab = 0;
            }
        });
        t.put("paint.size_down", () -> s.paint.stepSize(-1));
        t.put("paint.size_up", () -> s.paint.stepSize(1));
        for (int i = 0; i < AtelierImage.TOOLS.length; i++) {
            int n = i;
            t.put("img.tool." + AtelierImage.TOOLS[i], () -> s.image.tool = n);
        }
        t.put("img.swap_colors", s.paint::swap);
        t.put("img.select_all", () -> s.image.ops.selectAll());
        t.put("img.deselect", () -> s.image.ops.deselect());
        t.put("img.invert", () -> s.image.ops.invert());
        t.put("img.select_islands", () -> s.image.ops.selectIslands(false));
        t.put("img.copy", () -> s.image.ops.copy());
        t.put("img.cut", () -> s.image.ops.cut());
        t.put("img.paste", () -> s.image.ops.paste(null, null));
        t.put("img.clear", () -> s.image.ops.clear());
        t.put("img.flip_h", () -> s.image.ops.transform("flip_h", 1));
        t.put("img.flip_v", () -> s.image.ops.transform("flip_v", 1));
        t.put("img.rotate", () -> s.image.ops.transform("rotate", 1));
        t.put("img.scale_up", () -> s.image.ops.transform("scale", 2));
        t.put("img.scale_down", () -> s.image.ops.transform("scale", 0.5));
        t.put("img.layer_add", () -> s.image.layerAdd(null, null));
        t.put("img.layer_delete", () -> s.image.layerDelete());
        t.put("img.layer_up", () -> s.image.layerMove(1));
        t.put("img.layer_down", () -> s.image.layerMove(-1));
        t.put("img.layer_merge", () -> s.image.layerMerge());
        t.put("img.layer_blend", () -> s.image.layerSet(Blend.values()[(s.image.layers().current().blend.ordinal() + 1)
                % Blend.values().length], null, null, null));
        t.put("img.layer_opacity_down", () -> s.image.layerSet(null, s.image.layers().current().opacity - 0.1f, null,
                null));
        t.put("img.layer_opacity_up", () -> s.image.layerSet(null, s.image.layers().current().opacity + 0.1f, null,
                null));
        t.put("img.layer_hide", () -> s.image.layerSet(null, null, !s.image.layers().current().visible, null));
        t.put("img.alpha_lock", () -> s.image.layerSet(null, null, null, !s.image.layers().current().alphaLock));
        t.put("img.hue_down", () -> s.image.ops.adjust("hsl", -15, 0, 0, 0, 0));
        t.put("img.hue_up", () -> s.image.ops.adjust("hsl", 15, 0, 0, 0, 0));
        t.put("img.sat_down", () -> s.image.ops.adjust("hsl", 0, -0.1f, 0, 0, 0));
        t.put("img.sat_up", () -> s.image.ops.adjust("hsl", 0, 0.1f, 0, 0, 0));
        t.put("img.light_down", () -> s.image.ops.adjust("hsl", 0, 0, -0.05f, 0, 0));
        t.put("img.light_up", () -> s.image.ops.adjust("hsl", 0, 0, 0.05f, 0, 0));
        t.put("img.contrast_down", () -> s.image.ops.adjust("contrast", -0.1f, 0, 0, 0, 0));
        t.put("img.contrast_up", () -> s.image.ops.adjust("contrast", 0.1f, 0, 0, 0, 0));
        t.put("img.replace", () -> s.image.ops.adjust("replace", 0, 0, 0, s.paint.secondary, s.paint.color));
        t.put("img.outline", () -> s.image.ops.adjust("outline", 0, 0, 0, s.paint.color, 0));
        t.put("img.dither", () -> s.image.ops.adjust("dither", 1, 0, 0, 0, 0));
        t.put("img.noise", () -> s.image.ops.adjust("noise", 12, 0, 0, 0, 0));
        t.put("img.tolerance", () -> s.image.tolerance = s.image.tolerance >= 128 ? 0 : s.image.tolerance == 0 ? 8
                : s.image.tolerance * 2);
        t.put("img.contiguous", () -> s.image.contiguous = !s.image.contiguous);
        t.put("img.symmetry", () -> s.image.symmetryV = !s.image.symmetryV);
        t.put("img.radial", () -> {
            s.paint.radial = com.arcadia.dungeon.core.image.RadialSymmetry.next(s.paint.radial);
            s.say("img.radial", AtelierTheme.TEXT_DIM, s.paint.radial);
        });
        t.put("img.islands", () -> s.image.showIslands = !s.image.showIslands);
        t.put("img.palette_extract", () -> s.image.ops.extractPalette(16));
        t.put("img.palette_save", () -> s.image.ops.savePalette(s.doc.id));
        // Lectures de fichier et décodage hors du fil de rendu ; le message arrive avec le résultat.
        t.put("img.palette_load", () -> s.image.ops.loadPaletteLater(s.doc.id, ok -> s.say(ok ? "img.palette_loaded"
                : "img.palette_missing", AtelierTheme.TEXT_DIM)));
        t.put("img.import_png", () -> s.image.ops.importLater(false, ok -> s.say(ok ? "imported" : "no_png",
                AtelierTheme.TEXT_DIM, s.doc.id + ".png")));
        t.put("img.import_layer", () -> s.image.ops.importLater(true, ok -> s.say(ok ? "imported" : "no_png",
                AtelierTheme.TEXT_DIM, s.doc.id + ".png")));
        t.put("img.export_png", () -> s.say("img.exported", AtelierTheme.SUCCESS, s.image.ops.exportPng().getFileName()));
        t.put("img.resize_up", () -> s.image.ops.resize(Math.min(512, s.doc.width() * 2), Math.min(512, s.doc.height() * 2), true));
        t.put("img.resize_down", () -> s.image.ops.resize(Math.max(16, s.doc.width() / 2), Math.max(16, s.doc.height() / 2), true));
        t.put("img.canvas_up", () -> s.image.ops.resize(Math.min(512, s.doc.width() * 2), Math.min(512, s.doc.height() * 2), false));
        t.put("img.zoom_fit", () -> {
            if (s.tab == 0) {
                s.uvt.reframe();
            } else {
                canvas(s).zoom = 0;
            }
        });
        t.put("img.zoom_max", () -> canvas(s).zoomTo(AtelierCanvas.MAX, s.doc.width() / 2, s.doc.height() / 2));
        t.put("uv.rotate_cw", () -> s.uvt.rotate(1));
        t.put("uv.rotate_ccw", () -> s.uvt.rotate(-1));
        t.put("uv.flip_h", () -> s.uvt.flip(true));
        t.put("uv.flip_v", () -> s.uvt.flip(false));
        t.put("uv.select_all", () -> s.uvt.selectAll());
        t.put("uv.copy", () -> s.uvt.copy());
        t.put("uv.paste", () -> s.uvt.paste());
        t.put("uv.snap", () -> s.uvt.snap());
        t.put("uv.align_left", () -> s.uvt.align("left"));
        t.put("uv.align_top", () -> s.uvt.align("top"));
        t.put("uv.distribute_h", () -> s.uvt.distribute(true));
        t.put("uv.distribute_v", () -> s.uvt.distribute(false));
        t.put("uv.box", () -> s.uvt.toggleBox());
        t.put("uv.density", () -> s.uvt.density(0));
        t.put("uv.unwrap", () -> s.say(s.uvt.unwrap(s.uvt.cubesOfSelection(), "uv.unwrap") ? "packed" : "too_big",
                AtelierTheme.TEXT_DIM, s.doc.width(), s.doc.height()));
        t.put("uv.lock", () -> s.uvt.toggleLock());
        t.put("uv.move_pixels", () -> s.uvt.movePixels = !s.uvt.movePixels);
        t.put("uv.checker", () -> s.uvt.checker(!AtelierView.checker));
    }

    static final int PLANK_PAN = 94;

    /** Action d'une touche : celles du mode agrandi d'abord, puis celles de l'onglet. */
    static String find(AtelierScreen s, int key, int mods) {
        String id = s.tab == 1 && s.image.on ? AtelierKeys.find(key, mods, 3)
                : s.tab == 0 && s.uvt.on ? AtelierKeys.find(key, mods, 4) : null;
        return id != null ? id : AtelierKeys.find(key, mods, s.tab);
    }

    private static List<AtelierUi.Item> menu(AtelierScreen s, String[] ids) {
        List<AtelierUi.Item> out = new java.util.ArrayList<>();
        for (String id : ids) {
            out.add(id.isEmpty() ? AtelierUi.Item.separator() : s.act.item(id));
        }
        return out;
    }

    /** Clic dans une vue agrandie (ou bouton du milieu sur la planche) ; faux : l'écran le traite comme d'habitude. */
    static boolean press(AtelierScreen s, double mx, double my, int button) {
        if (button == 0 && s.ui.at(mx, my) != null || s.over.help) {
            return false;
        }
        boolean image = s.tab == 1 && s.image.on, uv = s.tab == 0 && s.uvt.on;
        if (!image && !uv) {
            if (button == 2 && s.side.plankBox() != null && s.side.plankCanvas.inside(mx, my)) {
                s.drag = PLANK_PAN;
                return true;
            }
            return false;
        }
        if (!s.views.canvasHit(mx, my)) {
            // Vue scindée : un clic dans une vue 3D va à la vue 3D, pas à l'image.
            return false;
        }
        if (image && s.inPanel(3) && button == 0) {
            return true;
        }
        AtelierCanvas c = canvas(s);
        if (button == 1 && c.inside(mx, my)) {
            s.contextMenu(menu(s, image ? IMAGE_MENU : UV_MENU));
            return true;
        }
        return image ? s.image.press(mx, my, button, net.minecraft.client.gui.screens.Screen.hasShiftDown(),
                net.minecraft.client.gui.screens.Screen.hasAltDown(), net.minecraft.client.gui.screens.Screen
                        .hasControlDown()) : s.uvt.press(mx, my, button,
                net.minecraft.client.gui.screens.Screen.hasShiftDown());
    }

    /** Molette : zoom vers le curseur de la vue agrandie ou de la planche. */
    static boolean scrolled(AtelierScreen s, double mx, double my, double amount) {
        if (AtelierImagePanel.scrolled(s, amount)) {
            return true;
        }
        if ((s.tab == 1 && s.image.on || s.tab == 0 && s.uvt.on) && s.views.canvasHit(mx, my)
                && canvas(s).inside(mx, my)) {
            int[] in = AtelierImageDraw.inset(s);
            if (mx >= in[0] && my >= in[1] && mx < in[0] + in[2] && my < in[1] + in[3]) {
                return false;
            }
            canvas(s).zoomAt(mx, my, amount);
            return true;
        }
        return s.side.plankScrolled(mx, my, amount);
    }

    /** Planche de la vue agrandie du mode en cours. */
    static AtelierCanvas canvas(AtelierScreen s) {
        return s.tab == 0 ? s.uvt.canvas : s.image.canvas;
    }
}
