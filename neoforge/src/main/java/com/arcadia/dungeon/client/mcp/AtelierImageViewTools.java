package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierImage;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.arcadia.dungeon.core.image.Layers;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.Base64;

import static com.arcadia.dungeon.client.mcp.AtelierImageTools.layersJson;
import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.integer;
import static com.arcadia.dungeon.client.mcp.McpKit.number;
import static com.arcadia.dungeon.client.mcp.McpKit.string;

/** Outils MCP de l'éditeur d'image : import et export PNG, taille de la texture, vues agrandies et zoom. */
final class AtelierImageViewTools {

    private AtelierImageViewTools() {}

    // ---------------------------------------------------------------- fichiers et vues

    static McpResult png(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        AtelierImage im = screen.image();
        JsonObject info = new JsonObject();
        switch (args.get("op").getAsString()) {
            case "export" -> {
                int[] px = doc.pixels();
                if (args.has("layer")) {
                    Layers layers = im.layers();
                    int i = args.get("layer").getAsInt();
                    if (i >= layers.size()) {
                        throw fail("Layer " + i + " does not exist.");
                    }
                    px = layers.get(i).pixels();
                }
                info.addProperty("file", "export/" + im.ops.exportPng().getFileName());
                info.addProperty("texture_width", doc.width());
                info.addProperty("texture_height", doc.height());
                return McpResult.png(AtelierView.png(px, doc.width(), doc.height()), info);
            }
            case "import" -> {
                String b64 = string(args, "png_base64", null);
                if (b64 == null) {
                    throw fail("'png_base64' is required for op 'import'.");
                }
                byte[] png;
                try {
                    png = Base64.getDecoder().decode(b64);
                } catch (IllegalArgumentException e) {
                    throw fail("png_base64 is not valid base64.");
                }
                if (!im.ops.importPng(png, flag(args, "as_layer", false))) {
                    throw fail("Not a PNG of " + doc.width() + "x" + doc.height() + " (or too many layers).");
                }
            }
            default -> {
                int w = integer(args, "width", doc.width()), h = integer(args, "height", doc.height());
                if (!im.ops.resize(w, h, flag(args, "scale_uv", true))) {
                    throw fail("Texture size " + w + "x" + h + " refused (16 to 512, UVs must fit).");
                }
            }
        }
        JsonObject out = layersJson(doc);
        out.addProperty("texture_width", doc.width());
        out.addProperty("texture_height", doc.height());
        return McpResult.json(out);
    }

    static McpResult view(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierImage im = screen.image();
        switch (args.get("op").getAsString()) {
            case "image" -> {
                boolean on = flag(args, "on", true);
                if (im.on != on) {
                    screen.runAction("image.mode");
                }
            }
            case "uv" -> {
                boolean on = flag(args, "on", true);
                if (screen.uvTools().on != on) {
                    screen.runAction("uv.mode");
                }
            }
            case "zoom" -> {
                JsonArray c = args.has("center") ? args.getAsJsonArray("center") : null;
                screen.zoomCanvas((float) number(args, "zoom", 0), c == null ? screen.doc().width() / 2
                        : c.get(0).getAsInt(), c == null ? screen.doc().height() / 2 : c.get(1).getAsInt());
            }
            case "camera" -> screen.cameraDistance((float) number(args, "distance", 4.2));
            default -> {
            }
        }
        JsonObject out = new JsonObject();
        out.addProperty("image_editor", im.on);
        out.addProperty("uv_view", screen.uvTools().on);
        out.addProperty("canvas_zoom", screen.canvasZoom());
        out.addProperty("camera_distance", screen.cameraDistance(-1));
        out.addProperty("brush_size", screen.paint().size);
        return McpResult.json(out);
    }
}
