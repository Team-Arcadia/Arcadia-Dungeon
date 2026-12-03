package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierView;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.Base64;

import static com.arcadia.dungeon.selftest.McpScenario.async;
import static com.arcadia.dungeon.selftest.McpScenario.call;
import static com.arcadia.dungeon.selftest.McpScenario.error;
import static com.arcadia.dungeon.selftest.McpToolsScenario.args;
import static com.arcadia.dungeon.selftest.McpToolsScenario.ask;
import static com.arcadia.dungeon.selftest.McpToolsScenarioRig.client;

/**
 * Outils MCP de l'éditeur d'image et du dépliage UV à la main : calques et fusion, peinture sur un calque, sélections,
 * transformations, réglages, palette, PNG, vues agrandies, faces d'UV et vérification (chevauchements, densités).
 */
final class McpToolsScenarioImage {

    private McpToolsScenarioImage() {}

    private static JsonArray pts(int... xy) {
        JsonArray out = new JsonArray();
        for (int i = 0; i < xy.length; i += 2) {
            JsonArray p = new JsonArray();
            p.add(xy[i]);
            p.add(xy[i + 1]);
            out.add(p);
        }
        return out;
    }

    private static int pixel(int x, int y) throws Exception {
        return client(() -> {
            AtelierScreen a = (AtelierScreen) Scenarios.mc().screen;
            return a.doc().pixels()[y * a.doc().width() + x];
        });
    }

    static void image(Scenario s) {
        async(s, "éditeur d'image : calques, peinture par calque, sélection, réglages, palette, PNG, zoom", 1200, () -> {
            ask("atelier_view", "tab", "paint");
            int undo = client(() -> ((AtelierScreen) Scenarios.mc().screen).doc().undoSize());
            JsonObject view = ask("atelier_image_view", "op", "image", "on", true);
            if (!view.get("image_editor").getAsBoolean()) {
                return "éditeur d'image non ouvert : " + view;
            }
            ask("atelier_image_view", "op", "zoom", "zoom", 64, "center", pts(2, 2).get(0));
            JsonObject cam = ask("atelier_image_view", "op", "camera", "distance", 0.03);
            if (cam.get("canvas_zoom").getAsDouble() != 64 || cam.get("camera_distance").getAsDouble() > 0.031) {
                return "zoom : " + cam;
            }
            ask("atelier_image_view", "op", "status");
            JsonObject l = ask("atelier_image_layer", "op", "add", "name", "haut");
            int layers = l.getAsJsonArray("layers").size();
            ask("atelier_image_paint", "op", "pixels", "color", "#FF0000", "points", pts(1, 1));
            ask("atelier_image_layer", "op", "set", "blend", "multiply", "opacity", 1.0);
            ask("atelier_image_layer", "op", "select", "index", 0);
            ask("atelier_image_paint", "op", "rect", "color", "#808080", "from", pts(0, 0).get(0), "to",
                    pts(3, 3).get(0), "filled", true);
            int mult = pixel(1, 1);
            if (layers < 2 || mult != 0xFF800000) {
                return String.format("calques %d, multiplier %08X", layers, mult);
            }
            ask("atelier_image_paint", "op", "line", "from", pts(0, 5).get(0), "to", pts(3, 5).get(0), "size", 1);
            ask("atelier_image_paint", "op", "ellipse", "from", pts(4, 4).get(0), "to", pts(8, 8).get(0));
            ask("atelier_image_paint", "op", "gradient", "from", pts(0, 9).get(0), "to", pts(6, 9).get(0),
                    "color", "#000000", "color2", "#FFFFFF");
            ask("atelier_image_paint", "op", "fill", "from", pts(10, 10).get(0), "color", "#00FF00", "tolerance", 0);
            JsonObject wand = ask("atelier_select", "op", "wand", "from", pts(1, 1).get(0), "tolerance", 0);
            if (wand.get("selected_pixels").getAsInt() < 1) {
                return "baguette : " + wand;
            }
            ask("atelier_select", "op", "rect", "from", pts(0, 0).get(0), "to", pts(3, 3).get(0));
            ask("atelier_select", "op", "ellipse", "mode", "add", "from", pts(4, 4).get(0), "to", pts(6, 6).get(0));
            ask("atelier_select", "op", "lasso", "mode", "subtract", "points", pts(0, 0, 2, 0, 0, 2));
            ask("atelier_select", "op", "invert");
            ask("atelier_select", "op", "invert");
            ask("atelier_select", "op", "info");
            JsonObject hsl = ask("atelier_adjust", "op", "hsl", "hue", 120, "lightness", 0.1);
            ask("atelier_adjust", "op", "contrast", "amount", 0.2);
            ask("atelier_adjust", "op", "replace", "from", "#808080", "color", "#404040", "tolerance", 8);
            ask("atelier_adjust", "op", "noise", "amount", 4);
            ask("atelier_image_edit", "op", "copy");
            ask("atelier_image_edit", "op", "flip_h");
            ask("atelier_image_edit", "op", "rotate");
            ask("atelier_image_edit", "op", "scale", "factor", 2);
            ask("atelier_image_edit", "op", "paste", "at", pts(12, 12).get(0));
            ask("atelier_select", "op", "none");
            ask("atelier_adjust", "op", "outline", "color", "#000000");
            JsonObject pal = ask("atelier_palette", "op", "extract", "max", 8);
            ask("atelier_palette", "op", "set", "colors", strings("#000000", "#FFFFFF", "#C8874A"));
            ask("atelier_adjust", "op", "dither", "amount", 1);
            ask("atelier_palette", "op", "save");
            ask("atelier_palette", "op", "get");
            JsonObject merged = ask("atelier_image_layer", "op", "merge", "index", 1);
            if (hsl.get("changed_pixels").getAsInt() < 1 || pal.getAsJsonArray("colors").size() < 1
                    || merged.getAsJsonArray("layers").size() != layers - 1) {
                return "réglages : " + hsl + " / palette " + pal + " / fusion " + merged;
            }
            JsonArray png = call("atelier_png", args("op", "export").toString());
            byte[] bytes = Base64.getDecoder().decode(png.get(0).getAsJsonObject().get("data").getAsString());
            int w = client(() -> ((AtelierScreen) Scenarios.mc().screen).doc().width());
            JsonObject imported = ask("atelier_png", "op", "import", "as_layer", true, "png_base64",
                    Base64.getEncoder().encodeToString(bytes));
            if (imported.getAsJsonArray("layers").size() != layers || bytes.length < 8
                    || error("atelier_png", args("op", "import", "png_base64", Base64.getEncoder().encodeToString(
                    client(() -> AtelierView.png(new int[4], 2, 2)))).toString()) == null
                    || error("atelier_image_layer", args("op", "select", "index", 15).toString()) == null) {
                return "PNG : " + imported;
            }
            ask("atelier_image_layer", "op", "move", "to", 0);
            ask("atelier_image_layer", "op", "delete", "index", 0);
            ask("atelier_image_layer", "op", "list");
            ask("atelier_png", "op", "resize", "width", w, "height", w, "scale_uv", false);
            error("atelier_palette", args("op", "load").toString());
            ask("atelier_image_view", "op", "image", "on", false);
            undoTo(undo);
            return null;
        });
        async(s, "dépliage UV à la main : face déplacée, tournée, densité, chevauchement, damier", 1200, () -> {
            ask("atelier_view", "tab", "model");
            int undo = client(() -> ((AtelierScreen) Scenarios.mc().screen).doc().undoSize());
            ask("atelier_image_view", "op", "uv", "on", true);
            JsonObject check = ask("atelier_uv_check", "checker", true);
            JsonArray faces = check.getAsJsonArray("faces");
            if (faces.isEmpty() || !check.get("checker").getAsBoolean()) {
                return "vérification : " + check;
            }
            String first = faces.get(0).getAsJsonObject().get("face").getAsString();
            String second = null;
            for (int i = 1; i < faces.size(); i++) {
                String f = faces.get(i).getAsJsonObject().get("face").getAsString();
                if (!f.substring(0, f.lastIndexOf('/')).equals(first.substring(0, first.lastIndexOf('/')))) {
                    second = f;
                    break;
                }
            }
                ask("atelier_uv_face", "op", "select", "faces", strings(first));
            ask("atelier_uv_face", "op", "move", "du", 2, "dv", 1, "move_pixels", true);
            ask("atelier_uv_face", "op", "rotate", "quarters", 1);
            ask("atelier_uv_face", "op", "flip", "horizontal", true);
            ask("atelier_uv_face", "op", "resize", "width", 4, "height", 4);
            ask("atelier_uv_face", "op", "snap");
            ask("atelier_uv_face", "op", "copy");
            ask("atelier_uv_face", "op", "density", "density", 0);
            ask("atelier_uv_face", "op", "set", "rect", nums(0, 0, 4, 4));
            ask("atelier_uv_face", "op", "paste");
            if (second != null) {
                ask("atelier_uv_face", "op", "select", "faces", strings(first, second));
                ask("atelier_uv_face", "op", "align", "mode", "left");
                ask("atelier_uv_face", "op", "distribute", "horizontal", true);
                JsonArray now = ask("atelier_uv_check").getAsJsonArray("faces");
                JsonArray r = null;
                for (int i = 0; i < now.size(); i++) {
                    if (now.get(i).getAsJsonObject().get("face").getAsString().equals(second)) {
                        r = now.get(i).getAsJsonObject().getAsJsonArray("rect");
                    }
                }
                ask("atelier_uv_face", "op", "set", "faces", strings(first), "rect", r);
                JsonObject after = ask("atelier_uv_check", "faces", false);
                boolean pair = false;
                for (var o : after.getAsJsonArray("overlaps")) {
                    String a0 = o.getAsJsonArray().get(0).getAsString(), a1 = o.getAsJsonArray().get(1).getAsString();
                    pair |= a0.equals(first) && a1.equals(second) || a0.equals(second) && a1.equals(first);
                }
                if (!pair) {
                    undoTo(undo);
                    return "chevauchement " + first + " / " + second + " non détecté : " + after;
                }
            }
            ask("atelier_uv_face", "op", "lock", "faces", strings(first));
            JsonObject locked = ask("atelier_uv_check", "faces", false);
            ask("atelier_uv_face", "op", "unlock");
            ask("atelier_uv_face", "op", "box");
            error("atelier_uv_face", args("op", "unwrap").toString());
            boolean refused = error("atelier_uv_face", args("op", "move", "faces", strings("nope/0/north")).toString())
                    != null;
            ask("atelier_uv_check", "checker", false);
            ask("atelier_image_view", "op", "uv", "on", false);
            undoTo(undo);
            return locked.getAsJsonArray("locked").isEmpty() || !refused ? "verrou : " + locked : null;
        });
    }

    private static boolean undoTo(int size) throws Exception {
        for (int i = 0; i < 200 && client(() -> ((AtelierScreen) Scenarios.mc().screen).doc().undoSize()) > size; i++) {
            ask("atelier_undo");
        }
        return true;
    }

    private static JsonArray nums(double... values) {
        JsonArray out = new JsonArray();
        for (double v : values) {
            out.add(v);
        }
        return out;
    }

    private static JsonArray strings(String... values) {
        JsonArray out = new JsonArray();
        for (String v : values) {
            out.add(v);
        }
        return out;
    }
}
