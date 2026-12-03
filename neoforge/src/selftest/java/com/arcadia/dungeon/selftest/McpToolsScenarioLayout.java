package com.arcadia.dungeon.selftest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import static com.arcadia.dungeon.selftest.McpScenario.async;
import static com.arcadia.dungeon.selftest.McpScenario.error;
import static com.arcadia.dungeon.selftest.McpToolsScenario.args;
import static com.arcadia.dungeon.selftest.McpToolsScenario.ask;

/**
 * Outil MCP de la disposition de l'Atelier : ancrer un panneau à droite, l'empiler en onglet, le détacher en
 * flottant (ramené dans l'écran), fermer et rouvrir, replier, vue en 4 et mode d'une vue, préréglage, disposition
 * nommée enregistrée puis rechargée, texte relu, refus expliqués, réinitialisation.
 */
final class McpToolsScenarioLayout {

    private McpToolsScenarioLayout() {}

    private static JsonObject panel(JsonObject state, String id) {
        for (JsonElement e : state.getAsJsonArray("panels")) {
            if (e.getAsJsonObject().get("panel").getAsString().equals(id)) {
                return e.getAsJsonObject();
            }
        }
        return null;
    }

    private static int[] rect(JsonObject p) {
        JsonArray r = p == null ? null : p.getAsJsonArray("rect");
        return r == null ? null : new int[] {r.get(0).getAsInt(), r.get(1).getAsInt(), r.get(2).getAsInt(),
                r.get(3).getAsInt()};
    }

    static void layout(Scenario s) {
        async(s, "disposition : ancrer, onglet, flottant, fermer, vue en 4, préréglage, disposition nommée", 900, () -> {
            ask("atelier_view", "tab", "model");
            JsonObject st = ask("atelier_layout", "op", "reset");
            int width = st.get("screen_width").getAsInt(), height = st.get("screen_height").getAsInt();
            st = ask("atelier_layout", "op", "dock", "panel", "textures", "target", "element", "zone", "top");
            int[] r = rect(panel(st, "textures"));
            if (r == null || r[0] < width / 2) {
                return "Textures pas à droite : " + st;
            }
            st = ask("atelier_layout", "op", "dock", "panel", "textures", "target", "structure", "zone", "tab");
            if (!panel(st, "textures").getAsJsonArray("stack").toString().contains("structure")) {
                return "pas en onglet : " + st;
            }
            st = ask("atelier_layout", "op", "activate", "panel", "structure");
            if (panel(st, "textures").get("shown").getAsBoolean()) {
                return "onglet Textures toujours montré : " + st;
            }
            st = ask("atelier_layout", "op", "float", "panel", "history", "rect", array(5000, 5000, 120, 90));
            r = rect(panel(st, "history"));
            if (!"floating".equals(panel(st, "history").get("state").getAsString()) || r == null
                    || r[0] + r[2] > width || r[1] + r[3] > height) {
                return "flottant hors de l'écran : " + st;
            }
            st = ask("atelier_layout", "op", "close", "panel", "plank");
            if (!"closed".equals(panel(st, "plank").get("state").getAsString())) {
                return "UV pas fermé : " + st;
            }
            st = ask("atelier_layout", "op", "open", "panel", "plank");
            ask("atelier_layout", "op", "fold", "panel", "element");
            st = ask("atelier_layout", "op", "unfold", "panel", "element");
            if (!"docked".equals(panel(st, "plank").get("state").getAsString())
                    || panel(st, "element").get("folded").getAsBoolean()) {
                return "rouvrir / déplier : " + st;
            }
            st = ask("atelier_layout", "op", "grid", "grid", "4");
            st = ask("atelier_layout", "op", "view_mode", "slot", 3, "mode", "top");
            if (st.getAsJsonArray("views").size() != 4 || !st.getAsJsonArray("views").get(3).getAsJsonObject()
                    .get("mode").getAsString().equals("top")) {
                return "vue en 4 : " + st;
            }
            String saved = st.get("text").getAsString();
            ask("atelier_layout", "op", "save", "name", "essai_mcp");
            st = ask("atelier_layout", "op", "preset", "preset", "paint_wide");
            if (!st.get("grid").getAsString().equals("2h")) {
                return "préréglage Peinture large : " + st;
            }
            st = ask("atelier_layout", "op", "load", "name", "essai_mcp");
            if (!st.get("text").getAsString().equals(saved) || !st.getAsJsonArray("named").toString()
                    .contains("essai_mcp")) {
                return "disposition nommée : " + st.get("text") + " / " + saved;
            }
            st = ask("atelier_layout", "op", "set", "text", saved);
            ask("atelier_layout", "op", "delete", "name", "essai_mcp");
            if (error("atelier_layout", args("op", "dock", "panel", "plank", "target", "view", "zone", "tab")
                    .toString()) == null || error("atelier_layout", args("op", "close", "panel", "timeline")
                    .toString()) == null) {
                return "refus attendus non rendus";
            }
            st = ask("atelier_layout", "op", "reset");
            st = ask("atelier_layout", "op", "get");
            return st.get("grid").getAsString().equals("1") && st.getAsJsonArray("named").isEmpty()
                    && "docked".equals(panel(st, "textures").get("state").getAsString())
                    && "closed".equals(panel(st, "history").get("state").getAsString()) ? null : "après reset : " + st;
        });
    }

    private static JsonArray array(int... values) {
        JsonArray out = new JsonArray();
        for (int v : values) {
            out.add(v);
        }
        return out;
    }
}
