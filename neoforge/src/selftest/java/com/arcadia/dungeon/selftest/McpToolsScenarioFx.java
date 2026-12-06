package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.function.Predicate;

import static com.arcadia.dungeon.selftest.McpScenario.async;
import static com.arcadia.dungeon.selftest.McpScenario.call;
import static com.arcadia.dungeon.selftest.McpScenario.error;
import static com.arcadia.dungeon.selftest.McpScenario.json;
import static com.arcadia.dungeon.selftest.McpToolsScenario.args;
import static com.arcadia.dungeon.selftest.McpToolsScenario.ask;
import static com.arcadia.dungeon.selftest.McpToolsScenario.save;

/**
 * Outils MCP du mode Effets : aide du format, création depuis un modèle de départ, calques, valeurs, clés, choix,
 * JSON, lecture, annuler, aperçu en chiffres, capture et bande d'images, motif peint, publication, liaisons,
 * restauration, essai en jeu, suppression. Chaque outil {@code atelier_fx_*} est appelé au moins une fois.
 */
final class McpToolsScenarioFx {

    /** Action du compositeur créée par les outils (lot FX3, T5), retirée à la fin. */
    private static final String ACTION = "mcp_t5";

    /** Nom neuf à chaque lancement : un brouillon laissé par un lancement interrompu ne gêne pas la création. */
    private static final String FX = "mcp_fx_" + Long.toString(System.currentTimeMillis() % 1_000_000L, 36);

    private McpToolsScenarioFx() {}

    /** Relit l'état jusqu'à ce que la condition tienne (réponse du serveur), au plus {@code ms}. */
    private static JsonObject until(Predicate<JsonObject> ok, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        JsonObject st = ask("atelier_fx_state");
        while (!ok.test(st) && System.currentTimeMillis() < end) {
            Thread.sleep(200);
            st = ask("atelier_fx_state");
        }
        return st;
    }

    private static java.awt.image.BufferedImage image(JsonArray content) throws Exception {
        byte[] png = java.util.Base64.getDecoder().decode(content.get(0).getAsJsonObject().get("data").getAsString());
        return javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
    }

    /** {@code null} si le rectangle montre l'effet : assez de pixels vifs et une image variée (pas un aplat). */
    private static String content(String what, java.awt.image.BufferedImage img, int x0, int y0, int w, int h) {
        int bright = 0;
        java.util.Set<Integer> colors = new java.util.HashSet<>();
        for (int y = y0; y < Math.min(img.getHeight(), y0 + h); y++) {
            for (int x = x0; x < Math.min(img.getWidth(), x0 + w); x++) {
                int p = img.getRGB(x, y), r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
                // Traits clairs de l'effet (le cercle d'essai est blanc) : les trois canaux hauts.
                if (Math.min(r, Math.min(g, b)) > 100) {
                    bright++;
                }
                colors.add((r >> 4) << 8 | (g >> 4) << 4 | b >> 4);
            }
        }
        int area = w * h;
        return bright >= area / 2000 && bright < area / 2 && colors.size() >= 40 ? null
                : what + " sans effet visible (" + bright + " px vifs sur " + area + ", " + colors.size() + " teintes)";
    }

    static void fx(Scenario s) {
        async(s, "effets : aide, création, calques, valeurs, clés, choix, JSON, lecture, annuler", 900, () -> {
            JsonObject help = ask("atelier_fx_help");
            if (!help.getAsJsonObject("layer_types").has("ring") || !help.has("limits")
                    || !help.getAsJsonObject("layer_types").has("distort") || !help.has("distort")) {
                return "aide : " + help;
            }
            JsonObject st = ask("atelier_fx_open", "id", FX, "template", "circle");
            if (!st.get("id").getAsString().equals(FX) || !st.get("tab_effects").getAsBoolean()
                    || !st.has("post") || !st.getAsJsonObject("post").has("state")) {
                return "ouverture : " + st;
            }
            int layers = st.getAsJsonObject("effect").getAsJsonArray("layers").size();
            st = ask("atelier_fx_layer", "op", "add", "type", "ring");
            ask("atelier_fx_layer", "op", "select", "index", layers);
            ask("atelier_fx_set", "name", "length", "value", 40);
            ask("atelier_fx_key", "prop", "size", "t", 0, "value", 1, "ease", "smooth");
            ask("atelier_fx_key", "prop", "size", "t", 10, "value", 3);
            ask("atelier_fx_choice", "name", "label", "value", "Essai MCP");
            st = ask("atelier_fx_json", "json", ask("atelier_fx_state").getAsJsonObject("effect").toString());
            if (st.getAsJsonObject("effect").getAsJsonArray("layers").size() != layers + 1) {
                return "calque ou JSON : " + st;
            }
            ask("atelier_fx_play", "playing", false, "time", 5);
            ask("atelier_fx_undo");
            st = ask("atelier_fx_undo", "redo", true);
            return st.get("time").getAsFloat() == 5 && !st.get("playing").getAsBoolean() ? null : "lecture : " + st;
        });
        async(s, "effets : aperçu en chiffres, capture et bande d'images", 900, () -> {
            JsonObject pv = ask("atelier_fx_preview", "ticks", McpToolsScenario.array(0, 5));
            JsonArray samples = pv.getAsJsonArray("samples");
            if (samples.size() != 2 || samples.get(1).getAsJsonObject().get("active_count").getAsInt() == 0) {
                return "aperçu : " + pv;
            }
            JsonArray one = call("atelier_fx_capture", args("tick", 5, "yaw", 205, "pitch", 30).toString());
            JsonArray strip = call("atelier_fx_filmstrip", args("frames", 4, "yaw", 205, "pitch", 30).toString());
            int a = save(one, "mcp-fx-capture.png"), b = save(strip, "mcp-fx-bande.png");
            JsonObject film = json(strip);
            JsonObject st = ask("atelier_fx_state");
            if (!(a > 1000 && b > 1000 && film.getAsJsonArray("cells").size() == 4 && st.get("time").getAsFloat() == 5)) {
                return "captures : " + a + " / " + b + " " + film + " temps " + st.get("time");
            }
            // Contenu : l'effet (pixels vifs) et une image variée, pas des aplats de caméra collée à un cube.
            java.awt.image.BufferedImage capture = image(one);
            String bad = content("capture", capture, 0, 0, capture.getWidth(), capture.getHeight());
            if (bad != null) {
                return bad;
            }
            java.awt.image.BufferedImage sheet = image(strip);
            int cw = film.get("cell_width").getAsInt(), ch = film.get("cell_height").getAsInt(), good = 0;
            StringBuilder why = new StringBuilder();
            for (var e : film.getAsJsonArray("cells")) {
                JsonObject c = e.getAsJsonObject();
                String r = content("case " + c.get("tick"), sheet, c.get("x").getAsInt(), c.get("y").getAsInt(), cw, ch);
                if (r == null) {
                    good++;
                } else {
                    why.append(r).append("; ");
                }
            }
            // La dernière case tombe à la fin de l'effet (plus rien) ; la première montre l'anneau naissant.
            return good >= 2 ? null : "bande : " + good + "/4 cases avec l'effet : " + why;
        });
        async(s, "effets : motif peint, publication, liaisons, restauration", 1200, () -> {
            ask("atelier_fx_layer", "op", "add", "type", "motif");
            ask("atelier_fx_motif", "op", "paint");
            JsonObject back = ask("atelier_fx_motif", "op", "apply");
            if (!back.get("effect").getAsString().equals(FX)) {
                return "motif : " + back;
            }
            ask("atelier_fx_publish");
            JsonObject st = until(o -> o.get("published").getAsBoolean() && !o.get("draft").getAsBoolean(), 8000);
            if (!st.get("published").getAsBoolean()) {
                return "publication : " + st;
            }
            JsonObject binds = ask("atelier_fx_bind", "op", "list");
            if (binds.size() == 0) {
                return "liaisons : " + binds;
            }
            ask("atelier_fx_set", "name", "seed", "value", 7);
            if (!ask("atelier_fx_state").get("draft").getAsBoolean()) {
                return "pas de brouillon après modification";
            }
            st = ask("atelier_fx_restore");
            return !st.get("draft").getAsBoolean() && st.get("published").getAsBoolean() ? null
                    : "restauration : " + st;
        });
        async(s, "effets : cible d'aperçu, préréglages, fichiers (listes)", 600, () -> {
            JsonObject stage = ask("atelier_fx_stage", "target", true, "x", 1, "z", 4);
            if (!stage.get("target").getAsBoolean() || stage.get("z").getAsFloat() != 4) {
                return "cible : " + stage;
            }
            stage = ask("atelier_fx_stage", "target", false);
            if (stage.get("target").getAsBoolean()) {
                return "cible retirée : " + stage;
            }
            JsonObject presets = ask("atelier_fx_preset", "op", "list");
            if (presets.size() == 0) {
                return "préréglages : " + presets;
            }
            JsonObject files = ask("atelier_fx_file", "op", "list");
            return files.has("folder") && files.has("files") ? null : "fichiers : " + files;
        });
        async(s, "actions : modèle, gestes, bornes, publication, essai, retrait", 1600, () -> {
            JsonObject st = ask("atelier_action_open", "name", ACTION, "template", "shot");
            if (!st.get("actions_on").getAsBoolean() || !st.get("problem").getAsString().isEmpty()) {
                return "ouverture : " + st;
            }
            ask("atelier_action_edit", "op", "add", "track", "hits", "t", 5);
            st = ask("atelier_action_edit", "op", "set", "track", "hits", "index", 1, "field", "range", "value", "99");
            if (st.getAsJsonObject("action").getAsJsonArray("hits").get(1).getAsJsonObject().get("range")
                    .getAsFloat() != 16) {
                return "borne de portée : " + st;
            }
            if (error("atelier_action_edit", "{\"op\":\"set\",\"track\":\"hits\",\"index\":0,"
                    + "\"field\":\"form\",\"value\":\"square\"}") == null) {
                return "forme inconnue acceptée";
            }
            int steps = st.get("undo_steps").getAsInt();
            st = ask("atelier_action_edit", "op", "undo");
            if (st.get("undo_steps").getAsInt() != steps - 1) {
                return "annulation : " + st;
            }
            ask("atelier_action_play", "playing", false, "time", 8);
            ask("atelier_action_publish");
            long end = System.currentTimeMillis() + 8000;
            while (!(st = ask("atelier_action_state")).get("published").getAsBoolean()
                    && System.currentTimeMillis() < end) {
                Thread.sleep(200);
            }
            if (!st.get("published").getAsBoolean() || st.get("drafted").getAsBoolean()) {
                return "publication : " + st;
            }
            call("atelier_action_try", "{}");
            end = System.currentTimeMillis() + 15000;
            Thread.sleep(500);
            while (!(Scenarios.mc().screen instanceof AtelierScreen) && System.currentTimeMillis() < end) {
                Thread.sleep(200);
            }
            Scenarios.mc().execute(() -> {
                com.arcadia.dungeon.client.fx.FxPublish.reset(
                        com.arcadia.dungeon.core.fx.FxEffectLimits.action(ACTION));
                if (Scenarios.mc().screen instanceof AtelierScreen a) {
                    com.arcadia.dungeon.client.atelier.AtelierActApi.dropDraft(a);
                }
            });
            return Scenarios.mc().screen instanceof AtelierScreen ? null : "l'Atelier n'est pas revenu après l'essai";
        });
        async(s, "actions prêtes : modèle, annonce qui suit le coup, grande vue", 1200, () -> {
            JsonObject st = ask("atelier_action_open", "name", ACTION + "_r", "template", "cone_breath");
            JsonObject first = st.getAsJsonArray("hit_announces").get(0).getAsJsonObject();
            if (st.getAsJsonArray("ready_attacks").size() < 4 || !first.get("state").getAsString().equals("synced")) {
                return "attaque prête : " + st;
            }
            st = ask("atelier_action_edit", "op", "set", "track", "hits", "index", 0, "field", "angle", "value", "120");
            first = st.getAsJsonArray("hit_announces").get(0).getAsJsonObject();
            if (!first.get("zone").getAsString().equals("zone_cone_120") || !first.get("state").getAsString()
                    .equals("synced")) {
                return "annonce qui ne suit pas : " + first;
            }
            ask("atelier_action_edit", "op", "set", "track", "announces", "index", 0, "field", "fx", "value",
                    "magic_circle");
            st = ask("atelier_action_edit", "op", "announce", "index", 0);
            if (!st.getAsJsonArray("hit_announces").get(0).getAsJsonObject().get("state").getAsString()
                    .equals("synced")) {
                return "annonce non remise d'accord : " + st;
            }
            st = ask("atelier_action_view", "large", true, "now", true);
            boolean large = st.get("large_view").getAsBoolean();
            st = ask("atelier_action_view", "large", false, "now", true);
            Scenarios.mc().execute(() -> {
                if (Scenarios.mc().screen instanceof AtelierScreen a) {
                    com.arcadia.dungeon.client.atelier.AtelierActApi.dropDraft(a);
                }
            });
            return large && !st.get("large_view").getAsBoolean() ? null : "grande vue : " + st;
        });
        async(s, "effets : essai en jeu, suppression, refus", 1200, () -> {
            call("atelier_fx_try", "{}");
            long end = System.currentTimeMillis() + 12000;
            Thread.sleep(500);
            while (!(Scenarios.mc().screen instanceof AtelierScreen) && System.currentTimeMillis() < end) {
                Thread.sleep(200);
            }
            if (!(Scenarios.mc().screen instanceof AtelierScreen)) {
                return "l'Atelier n'est pas revenu après l'essai";
            }
            ask("atelier_fx_open", "id", FX);
            JsonObject del = ask("atelier_fx_delete");
            if (!del.get("unpublished").getAsBoolean()) {
                return "suppression : " + del;
            }
            ask("atelier_fx_open", "id", FX);
            String refused = error("atelier_fx_delete", "{}");
            JsonObject st = ask("atelier_fx_state");
            ask("atelier_view", "tab", "model");
            return refused != null && !st.get("published").getAsBoolean() ? null
                    : "refus " + refused + " / état " + st;
        });
    }
}
