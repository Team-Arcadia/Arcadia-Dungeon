package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierPaint;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierUv;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.model.ModelTemplates;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.integer;
import static com.arcadia.dungeon.client.mcp.McpKit.tool;

/**
 * Outils de l'Atelier sur la texture : peinture, taille de la texture, UV des cubes.
 */
final class AtelierPaintTools {

    private AtelierPaintTools() {}

    // ---------------------------------------------------------------- texture

    static int[] point(AtelierDoc doc, JsonElement value, String what) {
        if (value == null) {
            throw fail("'" + what + "' is required for this operation.");
        }
        JsonArray a = value.getAsJsonArray();
        int x = a.get(0).getAsInt();
        int y = a.get(1).getAsInt();
        if (x >= doc.width() || y >= doc.height()) {
            throw fail("Pixel [" + x + ", " + y + "] is outside the " + doc.width() + "x" + doc.height() + " texture.");
        }
        return new int[] {x, y};
    }

    static McpResult paint(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        AtelierPaint paint = screen.paint();
        String op = args.get("op").getAsString();
        // Tout est vérifié avant de toucher l'image : un appel refusé ne laisse pas d'étape d'annulation.
        List<int[]> points = new ArrayList<>();
        if (op.equals("pixels")) {
            if (!args.has("points")) {
                throw fail("'points' is required for op 'pixels'.");
            }
            for (JsonElement p : args.getAsJsonArray("points")) {
                points.add(point(doc, p, "points"));
            }
        } else {
            points.add(point(doc, args.get("from"), "from"));
            if (!op.equals("fill")) {
                points.add(point(doc, args.get("to"), "to"));
            }
        }
        if (args.has("color")) {
            String hex = args.get("color").getAsString().substring(1);
            paint.color(Integer.parseInt(hex, 16));
        }
        int tool = paint.tool, size = paint.size;
        float opacity = paint.opacity;
        boolean mirror = paint.mirror;
        int before = 0;
        for (int px : doc.pixels()) {
            before = 31 * before + px;
        }
        doc.label("MCP");
        doc.pushPaint();
        doc.label("");
        try {
            paint.tool = flag(args, "erase", false) ? AtelierPaint.ERASER : AtelierPaint.PENCIL;
            paint.size = 1;
            paint.opacity = 1f;
            paint.mirror = false;
            int[] a = points.get(0);
            switch (op) {
                case "pixels" -> points.forEach(p -> paint.stamp(doc, p[0], p[1]));
                case "line" -> paint.line(doc, a[0], a[1], points.get(1)[0], points.get(1)[1]);
                case "fill" -> paint.fill(doc, a[0], a[1]);
                default -> {
                    int[] b = points.get(1);
                    if (flag(args, "filled", true)) {
                        for (int y = Math.min(a[1], b[1]); y <= Math.max(a[1], b[1]); y++) {
                            paint.line(doc, a[0], y, b[0], y);
                        }
                    } else {
                        paint.rect(doc, a[0], a[1], b[0], b[1]);
                    }
                }
            }
        } finally {
            paint.tool = tool;
            paint.size = size;
            paint.opacity = opacity;
            paint.mirror = mirror;
        }
        doc.touchTexture();
        int after = 0, opaque = 0;
        for (int px : doc.pixels()) {
            after = 31 * after + px;
            opaque += px >>> 24 != 0 ? 1 : 0;
        }
        JsonObject out = new JsonObject();
        out.addProperty("changed", before != after);
        out.addProperty("opaque_pixels", opaque);
        out.addProperty("color", String.format("#%06X", paint.color & 0xFFFFFF));
        return McpResult.json(out);
    }

    static McpResult texture(JsonObject args) {
        AtelierDoc doc = atelier().doc();
        int w = doc.width(), h = doc.height();
        int zoom = Math.max(1, Math.min(integer(args, "zoom", 4), 1024 / Math.max(w, h)));
        int[] source = doc.pixels();
        int[] pixels = new int[w * zoom * h * zoom];
        for (int y = 0; y < h * zoom; y++) {
            for (int x = 0; x < w * zoom; x++) {
                pixels[y * w * zoom + x] = source[y / zoom * w + x / zoom];
            }
        }
        JsonObject info = new JsonObject();
        info.addProperty("texture_width", w);
        info.addProperty("texture_height", h);
        info.addProperty("zoom", zoom);
        return McpResult.png(AtelierView.png(pixels, w * zoom, h * zoom), info);
    }

    static McpResult uv(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        boolean done;
        if (args.get("op").getAsString().equals("pack")) {
            done = AtelierUv.repack(doc);
        } else {
            int w = integer(args, "width", doc.width());
            int h = integer(args, "height", doc.height());
            if (!ModelTemplates.validTexture(w, h)) {
                throw fail("Invalid texture size " + w + "x" + h + ".");
            }
            done = AtelierUv.resize(doc, w, h);
        }
        JsonObject out = new JsonObject();
        out.addProperty("done", done);
        out.addProperty("texture_width", doc.width());
        out.addProperty("texture_height", doc.height());
        out.addProperty("uv_overlap", AtelierUv.overlaps(doc.model()));
        return McpResult.json(out);
    }
}
