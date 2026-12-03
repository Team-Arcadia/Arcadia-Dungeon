package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierImage;
import com.arcadia.dungeon.client.atelier.AtelierImageOps;
import com.arcadia.dungeon.client.atelier.AtelierLayers;
import com.arcadia.dungeon.client.atelier.AtelierPaint;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.arcadia.dungeon.core.image.Blend;
import com.arcadia.dungeon.core.image.ImageOps;
import com.arcadia.dungeon.core.image.Layer;
import com.arcadia.dungeon.core.image.Layers;
import com.arcadia.dungeon.core.image.Mask;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Base64;
import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.integer;
import static com.arcadia.dungeon.client.mcp.McpKit.number;
import static com.arcadia.dungeon.client.mcp.McpKit.string;
import static com.arcadia.dungeon.client.mcp.McpKit.tool;

/**
 * Outils MCP de l'éditeur d'image de l'Atelier : calques, peinture sur le calque actif, sélection, transformations,
 * réglages, palette, import et export PNG, vue agrandie et zoom.
 */
final class AtelierImageTools {

    private static final String COLOR = "#[0-9a-fA-F]{6}";
    private static final int MAX_POINTS = 4096;

    private AtelierImageTools() {}

    private static McpSchema xy(String what) {
        return McpSchema.array(what, McpSchema.integer("", 0, ModelLimits.MAX_TEXTURE), 2, 2);
    }

    static List<McpTool> all() {
        return List.of(
                tool("atelier_image_layer", "Layers of the texture of the open model (image editor). 'list' returns them"
                        + " bottom first; 'add' creates one above the active layer (optionally from png_base64 via"
                        + " atelier_png); 'delete', 'select', 'move' (to index), 'merge' (active into the one below),"
                        + " 'set' (blend normal|multiply|screen|add, opacity 0-1, visible, alpha_lock). The model"
                        + " texture is always the composite; it is flattened when published. One undo step per call.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "list", "add", "delete", "select", "move",
                                        "merge", "set"))
                                .opt("index", McpSchema.integer("Layer index (0 = bottom); default: the active one.",
                                        0, Layers.MAX_LAYERS - 1))
                                .opt("to", McpSchema.integer("move: new index.", 0, Layers.MAX_LAYERS - 1))
                                .opt("name", McpSchema.string("add: layer name.", 32))
                                .opt("blend", McpSchema.choice("set: blend mode.", "normal", "multiply", "screen",
                                        "add"))
                                .opt("opacity", McpSchema.number("set: opacity.", 0, 1))
                                .opt("visible", McpSchema.bool("set: visibility."))
                                .opt("alpha_lock", McpSchema.bool("set: alpha lock.")), false,
                        AtelierImageTools::layer),
                tool("atelier_image_paint", "Paints on the ACTIVE LAYER of the texture, limited to the current"
                        + " selection when there is one (atelier_select). op 'pixels' (points), 'line', 'rect',"
                        + " 'ellipse', 'gradient' (from colour to color2) use from/to; 'fill' flood-fills from 'from'"
                        + " with 'tolerance'. size is the brush size (1-64). One undo step.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "pixels", "line", "rect", "ellipse",
                                        "fill", "gradient"))
                                .opt("color", McpSchema.pattern("Colour #RRGGBB.", 7, COLOR))
                                .opt("color2", McpSchema.pattern("gradient: end colour.", 7, COLOR))
                                .opt("erase", McpSchema.bool("Erase to transparent."))
                                .opt("size", McpSchema.integer("Brush size in texture pixels.", 1,
                                        AtelierPaint.MAX_SIZE))
                                .opt("tolerance", McpSchema.integer("fill: colour tolerance.", 0, 255))
                                .opt("filled", McpSchema.bool("rect/ellipse: filled (default false)."))
                                .opt("points", McpSchema.array("Pixels [[x, y], ...].", xy(""), 1, MAX_POINTS))
                                .opt("from", xy("Start or first corner [x, y]."))
                                .opt("to", xy("End or opposite corner [x, y].")), false,
                        AtelierImageTools::paint),
                tool("atelier_select", "Pixel selection of the image editor: 'rect', 'ellipse' (from/to), 'lasso'"
                        + " (points), 'wand' (from, tolerance, contiguous), 'islands' (UV islands of the selected"
                        + " cubes), 'all', 'none', 'invert'. mode replace|add|subtract. Returns the count and bounds.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "rect", "ellipse", "lasso", "wand",
                                        "islands", "all", "none", "invert", "info"))
                                .opt("mode", McpSchema.choice("Combination.", "replace", "add", "subtract"))
                                .opt("from", xy("First corner or wand pixel [x, y]."))
                                .opt("to", xy("Opposite corner [x, y]."))
                                .opt("points", McpSchema.array("Lasso polygon [[x, y], ...].", xy(""), 3, MAX_POINTS))
                                .opt("tolerance", McpSchema.integer("wand: tolerance 0-255.", 0, 255))
                                .opt("contiguous", McpSchema.bool("wand: contiguous only (default true).")), false,
                        AtelierImageTools::select),
                tool("atelier_image_edit", "Pixels of the selection on the active layer: 'copy', 'cut', 'paste'"
                        + " (at its place or at [x, y]), 'flip_h', 'flip_v', 'rotate' (quarter turn), 'scale'"
                        + " (factor). One undo step.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "copy", "cut", "paste", "flip_h", "flip_v",
                                        "rotate", "scale"))
                                .opt("at", xy("paste: top-left corner."))
                                .opt("factor", McpSchema.number("scale: factor.", 0.05, 16)), false,
                        AtelierImageTools::edit),
                tool("atelier_adjust", "Adjustments on the active layer within the selection: 'hsl' (hue degrees,"
                        + " saturation and lightness offsets -1..1), 'contrast' (amount -1..1), 'replace' (from colour"
                        + " to colour, tolerance), 'outline' (colour around opaque pixels), 'dither' (to the current"
                        + " palette), 'noise' (amount 0-255). Returns the number of changed pixels.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "hsl", "contrast", "replace", "outline",
                                        "dither", "noise"))
                                .opt("hue", McpSchema.number("hsl: hue shift in degrees.", -360, 360))
                                .opt("saturation", McpSchema.number("hsl: saturation offset.", -1, 1))
                                .opt("lightness", McpSchema.number("hsl: lightness offset.", -1, 1))
                                .opt("amount", McpSchema.number("contrast -1..1, noise 0-255, dither 0-1.", -1, 255))
                                .opt("from", McpSchema.pattern("replace: colour to replace.", 7, COLOR))
                                .opt("color", McpSchema.pattern("replace: new colour; outline: colour.", 7, COLOR))
                                .opt("tolerance", McpSchema.integer("replace: tolerance.", 0, 255)), false,
                        AtelierImageTools::adjust),
                tool("atelier_palette", "Palette of the image editor: 'get', 'extract' (most used colours of the"
                        + " image, up to max), 'set' (colors), 'save' and 'load' (palettes/<model>.hex).",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "get", "extract", "set", "save", "load"))
                                .opt("max", McpSchema.integer("extract: number of colours.", 1, 64))
                                .opt("colors", McpSchema.array("set: colours.", McpSchema.pattern("", 7, COLOR), 1,
                                        256)), false,
                        AtelierImageTools::palette),
                tool("atelier_png", "PNG of the texture: 'export' returns the flattened image (or one layer with"
                        + " 'layer') and writes export/<model>.png; 'import' takes png_base64 of the texture size and"
                        + " replaces the image or adds it as a layer (as_layer); 'resize' changes the texture size,"
                        + " scaling the UVs and pixels (scale_uv true) or only the canvas (false).",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "export", "import", "resize"))
                                .opt("layer", McpSchema.integer("export: one layer only.", 0, Layers.MAX_LAYERS - 1))
                                .opt("png_base64", McpSchema.string("import: PNG in base64.",
                                        AtelierImportTools.MAX_PNG_BASE64))
                                .opt("as_layer", McpSchema.bool("import: add as a new layer."))
                                .opt("width", McpSchema.integer("resize: width.", ModelLimits.MIN_TEXTURE,
                                        ModelLimits.MAX_TEXTURE))
                                .opt("height", McpSchema.integer("resize: height.", ModelLimits.MIN_TEXTURE,
                                        ModelLimits.MAX_TEXTURE))
                                .opt("scale_uv", McpSchema.bool("resize: UVs and pixels follow (default true).")),
                        false, AtelierImageViewTools::png),
                tool("atelier_image_view", "Large views of the Atelier and zoom: 'status'; 'image' opens or closes"
                        + " the image editor (Paint mode), 'uv' the UV unwrap view (Edit mode); 'zoom' sets the zoom of"
                        + " the large canvas (pixels per texel, 0 = fit, up to 64) centred on [x, y]; 'camera' sets the"
                        + " 3D distance (blocks, down to 0.03) so that a single texel can be aimed at.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "status", "image", "uv", "zoom", "camera"))
                                .opt("on", McpSchema.bool("image/uv: open (default true)."))
                                .opt("zoom", McpSchema.number("zoom: pixels per texel.", 0, 64))
                                .opt("center", xy("zoom: texel at the centre."))
                                .opt("distance", McpSchema.number("camera: distance in blocks.", 0.03, 40)), false,
                        AtelierImageViewTools::view));
    }

    // ---------------------------------------------------------------- calques

    static JsonObject layersJson(AtelierDoc doc) {
        JsonObject out = new JsonObject();
        JsonArray list = new JsonArray();
        Layers layers = doc.layers;
        int n = layers == null ? 1 : layers.size();
        for (int i = 0; i < n; i++) {
            JsonObject l = new JsonObject();
            Layer layer = layers == null ? null : layers.get(i);
            l.addProperty("index", i);
            l.addProperty("name", layer == null ? Layers.BACKGROUND : layer.name);
            l.addProperty("blend", layer == null ? "normal" : layer.blend.id());
            l.addProperty("opacity", layer == null ? 1 : layer.opacity);
            l.addProperty("visible", layer == null || layer.visible);
            l.addProperty("alpha_lock", layer != null && layer.alphaLock);
            list.add(l);
        }
        out.add("layers", list);
        out.addProperty("active", layers == null ? 0 : layers.active());
        return out;
    }

    static McpResult layer(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierImage im = screen.image();
        AtelierDoc doc = screen.doc();
        String op = args.get("op").getAsString();
        if (!op.equals("list")) {
            Layers layers = im.layers();
            if (args.has("index")) {
                int index = args.get("index").getAsInt();
                if (index >= layers.size()) {
                    throw fail("Layer " + index + " does not exist (" + layers.size() + " layers).");
                }
                layers.active(index);
            }
            boolean done = switch (op) {
                case "add" -> im.layerAdd(null, string(args, "name", null));
                case "delete" -> im.layerDelete();
                case "move" -> im.layerMove(integer(args, "to", layers.active()) - layers.active());
                case "merge" -> im.layerMerge();
                case "set" -> {
                    im.layerSet(args.has("blend") ? Blend.of(args.get("blend").getAsString()) : null,
                            args.has("opacity") ? (float) args.get("opacity").getAsDouble() : null,
                            args.has("visible") ? flag(args, "visible", true) : null,
                            args.has("alpha_lock") ? flag(args, "alpha_lock", false) : null);
                    yield true;
                }
                default -> true;
            };
            if (!done) {
                throw fail("Layer operation '" + op + "' refused (at most " + Layers.MAX_LAYERS
                        + " layers, at least one, merge needs a layer below).");
            }
        }
        return McpResult.json(layersJson(doc));
    }

    // ---------------------------------------------------------------- peinture

    private static int color(JsonObject args, String key, int fallback) {
        return args.has(key) ? 0xFF000000 | Integer.parseInt(args.get(key).getAsString().substring(1), 16) : fallback;
    }

    private static int[] point(AtelierDoc doc, JsonElement value, String what) {
        if (value == null) {
            throw fail("'" + what + "' is required for this operation.");
        }
        return AtelierPaintTools.point(doc, value, what);
    }

    static McpResult paint(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        AtelierImage im = screen.image();
        AtelierPaint paint = screen.paint();
        String op = args.get("op").getAsString();
        int w = doc.width(), h = doc.height();
        int c = flag(args, "erase", false) ? 0 : color(args, "color", paint.color);
        int[] a = op.equals("pixels") ? null : point(doc, args.get("from"), "from");
        int[] b = op.equals("pixels") || op.equals("fill") ? null : point(doc, args.get("to"), "to");
        List<int[]> pts = new java.util.ArrayList<>();
        if (op.equals("pixels")) {
            if (!args.has("points")) {
                throw fail("'points' is required for op 'pixels'.");
            }
            args.getAsJsonArray("points").forEach(p -> pts.add(point(doc, p, "points")));
        }
        im.layers();
        doc.label("MCP");
        doc.pushPaint();
        doc.label("");
        int[] t = doc.paintTarget(), before = t.clone();
        Mask sel = im.mask().empty() ? null : im.mask();
        boolean lock = AtelierLayers.alphaLock(doc);
        int size = integer(args, "size", 1);
        int[] touched = null;
        boolean partial = false;
        switch (op) {
            case "fill" -> ImageOps.fill(t, w, h, sel, a[0], a[1], c, integer(args, "tolerance", 0), lock);
            case "gradient" -> ImageOps.gradient(t, w, h, sel, a[0], a[1], b[0], b[1], c, color(args, "color2", c), lock);
            case "ellipse" -> ImageOps.ellipse(t, w, h, sel, a[0], a[1], b[0], b[1], c, flag(args, "filled", false), lock);
            default -> {
                // Chaque point pose un carré de la taille du pinceau ; un rectangle n'est que un à quatre grands
                // carrés. Les carrés sont posés en une passe sur l'image, quels que soient leur nombre et leur taille.
                int lo = (size - 1) / 2, hi = size / 2 + 1;
                List<int[]> boxes = new java.util.ArrayList<>();
                if (op.equals("rect")) {
                    int x0 = Math.min(a[0], b[0]), y0 = Math.min(a[1], b[1]), x1 = Math.max(a[0], b[0]),
                            y1 = Math.max(a[1], b[1]);
                    if (flag(args, "filled", false)) {
                        boxes.add(new int[] {x0 - lo, y0 - lo, x1 + hi, y1 + hi});
                    } else {
                        boxes.add(new int[] {x0 - lo, y0 - lo, x1 + hi, y0 + hi});
                        boxes.add(new int[] {x0 - lo, y1 - lo, x1 + hi, y1 + hi});
                        boxes.add(new int[] {x0 - lo, y0 - lo, x0 + hi, y1 + hi});
                        boxes.add(new int[] {x1 - lo, y0 - lo, x1 + hi, y1 + hi});
                    }
                } else {
                    for (int[] p : op.equals("line") ? line(a, b) : pts) {
                        boxes.add(new int[] {p[0] - lo, p[1] - lo, p[0] + hi, p[1] + hi});
                    }
                }
                touched = ImageOps.boxes(t, w, h, sel, boxes, c, lock);
                partial = true;
            }
        }
        if (!partial) {
            AtelierLayers.whole(doc);
        } else if (touched != null) {
            // Seul le rectangle retouché est recomposé et renvoyé à l'écran.
            AtelierLayers.touch(doc, touched[0], touched[1], touched[2], touched[3]);
        }
        int changed = 0;
        for (int i = 0; i < t.length; i++) {
            changed += t[i] != before[i] ? 1 : 0;
        }
        JsonObject out = new JsonObject();
        out.addProperty("changed_pixels", changed);
        out.addProperty("layer", doc.layers.active());
        return McpResult.json(out);
    }

    private static List<int[]> line(int[] a, int[] b) {
        List<int[]> out = new java.util.ArrayList<>();
        int n = Math.max(Math.abs(b[0] - a[0]), Math.abs(b[1] - a[1]));
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : (double) i / n;
            out.add(new int[] {(int) Math.round(a[0] + (b[0] - a[0]) * t), (int) Math.round(a[1] + (b[1] - a[1]) * t)});
        }
        return out;
    }

    // ---------------------------------------------------------------- sélection, transformations, réglages

    private static JsonObject maskJson(Mask m) {
        JsonObject out = new JsonObject();
        out.addProperty("selected_pixels", m.count());
        if (!m.empty()) {
            int[] b = m.bounds();
            JsonArray bounds = new JsonArray();
            for (int v : b) {
                bounds.add(v);
            }
            out.add("bounds", bounds);
        }
        return out;
    }

    static McpResult select(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        AtelierImage im = screen.image();
        Mask m = im.mask();
        String mode = string(args, "mode", "replace");
        int how = mode.equals("add") ? Mask.ADD : mode.equals("subtract") ? Mask.SUBTRACT : Mask.REPLACE;
        switch (args.get("op").getAsString()) {
            case "rect" -> {
                int[] a = point(doc, args.get("from"), "from"), b = point(doc, args.get("to"), "to");
                m.rect(a[0], a[1], b[0], b[1], how);
            }
            case "ellipse" -> {
                int[] a = point(doc, args.get("from"), "from"), b = point(doc, args.get("to"), "to");
                m.ellipse(a[0], a[1], b[0], b[1], how);
            }
            case "lasso" -> {
                if (!args.has("points")) {
                    throw fail("'points' is required for op 'lasso'.");
                }
                JsonArray pts = args.getAsJsonArray("points");
                int[] xs = new int[pts.size()], ys = new int[pts.size()];
                for (int i = 0; i < pts.size(); i++) {
                    xs[i] = pts.get(i).getAsJsonArray().get(0).getAsInt();
                    ys[i] = pts.get(i).getAsJsonArray().get(1).getAsInt();
                }
                m.polygon(xs, ys, how);
            }
            case "wand" -> {
                int[] a = point(doc, args.get("from"), "from");
                m.wand(doc.pixels(), a[0], a[1], integer(args, "tolerance", im.tolerance),
                        flag(args, "contiguous", true), how);
            }
            case "islands" -> im.ops.selectIslands(how == Mask.ADD);
            case "all" -> im.ops.selectAll();
            case "none" -> im.ops.deselect();
            case "invert" -> im.ops.invert();
            default -> {
            }
        }
        return McpResult.json(maskJson(im.mask()));
    }

    static McpResult edit(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierImageOps ops = screen.image().ops;
        String op = args.get("op").getAsString();
        boolean done = switch (op) {
            case "copy" -> {
                ops.copy();
                yield true;
            }
            case "cut" -> {
                ops.cut();
                yield true;
            }
            case "paste" -> {
                JsonArray at = args.has("at") ? args.getAsJsonArray("at") : null;
                yield ops.paste(at == null ? null : at.get(0).getAsInt(), at == null ? null : at.get(1).getAsInt());
            }
            case "scale" -> ops.transform("scale", number(args, "factor", 2));
            default -> ops.transform(op, 1);
        };
        if (!done) {
            throw fail(op.equals("paste") ? "Nothing to paste: copy first."
                    : op.equals("scale") && !ops.scaleFits(number(args, "factor", 2))
                            ? "Scaled selection would exceed " + ImageOps.MAX_SCALED_PIXELS + " pixels: use a smaller"
                                    + " factor or a smaller selection."
                            : "The selection is empty.");
        }
        JsonObject out = maskJson(screen.image().mask());
        out.addProperty("done", true);
        return McpResult.json(out);
    }

    static McpResult adjust(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierImage im = screen.image();
        String op = args.get("op").getAsString();
        if (args.has("tolerance")) {
            im.tolerance = args.get("tolerance").getAsInt();
        }
        float amount = (float) number(args, "amount", op.equals("noise") ? 12 : op.equals("dither") ? 1 : 0.2);
        int n = switch (op) {
            case "hsl" -> im.ops.adjust("hsl", (float) number(args, "hue", 0), (float) number(args, "saturation", 0),
                    (float) number(args, "lightness", 0), 0, 0);
            case "replace" -> im.ops.adjust("replace", 0, 0, 0, color(args, "from", screen.paint().secondary),
                    color(args, "color", screen.paint().color));
            case "outline" -> im.ops.adjust("outline", 0, 0, 0, color(args, "color", screen.paint().color), 0);
            default -> im.ops.adjust(op, amount, 0, 0, 0, 0);
        };
        JsonObject out = new JsonObject();
        out.addProperty("changed_pixels", n);
        return McpResult.json(out);
    }

    static McpResult palette(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierImage im = screen.image();
        switch (args.get("op").getAsString()) {
            case "extract" -> im.ops.extractPalette(integer(args, "max", 16));
            case "set" -> {
                JsonArray colors = args.getAsJsonArray("colors");
                if (colors == null) {
                    throw fail("'colors' is required for op 'set'.");
                }
                int[] p = new int[colors.size()];
                for (int i = 0; i < p.length; i++) {
                    p[i] = 0xFF000000 | Integer.parseInt(colors.get(i).getAsString().substring(1), 16);
                }
                im.palette = p;
            }
            case "save" -> im.ops.savePalette(screen.doc().id);
            case "load" -> {
                if (!im.ops.loadPalette(screen.doc().id)) {
                    throw fail("No saved palette for this model (save one first).");
                }
            }
            default -> {
            }
        }
        JsonObject out = new JsonObject();
        JsonArray colors = new JsonArray();
        for (int c : im.palette) {
            colors.add(String.format("#%06X", c & 0xFFFFFF));
        }
        out.add("colors", colors);
        return McpResult.json(out);
    }
}
