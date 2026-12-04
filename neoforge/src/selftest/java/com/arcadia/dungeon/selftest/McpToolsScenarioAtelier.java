package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.TreeMap;

import static com.arcadia.dungeon.selftest.McpScenario.async;
import static com.arcadia.dungeon.selftest.McpScenario.call;
import static com.arcadia.dungeon.selftest.McpScenario.error;
import static com.arcadia.dungeon.selftest.McpScenario.json;

import static com.arcadia.dungeon.selftest.McpToolsScenario.*;

/** Étapes de {@link McpToolsScenario} : les outils de l'Atelier, appelés par le client HTTP du test. */
final class McpToolsScenarioAtelier {

    // ---------------------------------------------------------------- Atelier

    static void atelier(Scenario s) {
        async(s, "aide et listes", () -> {
            JsonObject help = ask("help");
            JsonObject humanoid = help.getAsJsonObject("templates").getAsJsonObject("humanoid");
            if (!names(humanoid.getAsJsonArray("bones"), "name").containsAll(List.of("root", "head", "arm_r", "leg_l"))
                    || !help.has("states") || !help.has("limits") || !help.has("events")) {
                return "aide : " + help;
            }
            JsonObject states = ask("help", "topic", "states");
            if (states.has("limits") || !states.getAsJsonObject("states").has("enemy")) {
                return "aide par sujet : " + states;
            }
            JsonObject list = ask("atelier_list");
            return list.get("custom").toString().contains(ID) && list.getAsJsonArray("builtin").size() > 20 ? null
                    : "liste : " + list;
        });
        async(s, "édition : modifier, déplacer, copier, coller, dupliquer, symétrie, texture, UV, UV par face", () -> {
            call("atelier_view", "{\"tab\":\"model\"}");
            ask("atelier_edit", "bone", "head", "cube", 0, "name", "visage");
            JsonObject moved = ask("atelier_move", "bone", "head", "offset", array(0, 1, 0));
            if (!moved.toString().contains("\"visage\"") || !moved.toString().contains("[0.0,13.0,0.0]")) {
                return "renommer puis déplacer : " + moved;
            }
            ask("atelier_move", "bone", "head", "offset", array(0, -1, 0));
            ask("atelier_add_bone", "name", "arm_r", "parent", "root", "pivot", array(-5, 11, 0));
            ask("atelier_add_cube", "bone", "arm_r", "name", "bras", "from", array(-7, 2, -1), "size", array(2, 10, 2));
            JsonObject twin = ask("atelier_clipboard", "op", "duplicate", "select", sel("arm_r", -1));
            String made = twin.getAsJsonArray("selection").get(0).getAsJsonObject().get("bone").getAsString();
            if (twin.get("bone_count").getAsInt() != 4 || made.equals("arm_r")) {
                return "dupliquer : " + twin;
            }
            ask("atelier_edit", "bone", made, "name", "arm_l", "pivot", array(5, 11, 0));
            ask("atelier_edit", "bone", "arm_l", "cube", 0, "from", array(5, 2, -1));
            JsonObject copied = ask("atelier_clipboard", "op", "copy", "select", sel("head", 0));
            JsonObject pasted = ask("atelier_clipboard", "op", "paste", "select", sel("root", -1));
            if (copied.get("copied").getAsInt() != 1 || pasted.get("cube_count").getAsInt() != 5) {
                return "copier, coller : " + copied + " " + pasted;
            }
            JsonObject deleted = ask("atelier_delete", "bone", "root", "cube", 1);
            JsonObject symmetry = ask("atelier_clipboard", "op", "symmetry", "on", true);
            ask("atelier_clipboard", "op", "symmetry", "on", false);
            if (deleted.get("cube_count").getAsInt() != 4 || !symmetry.get("symmetry").getAsBoolean()) {
                return "supprimer, symétrie : " + deleted.get("cube_count") + " " + symmetry;
            }
            JsonArray texture = call("atelier_texture", "{\"zoom\":2}");
            JsonObject packed = ask("atelier_uv", "op", "pack");
            if (save(texture, "mcp-outil-texture.png") < 100 || json(texture).get("texture_width").getAsInt() != 64
                    || packed.get("uv_overlap").getAsBoolean()) {
                return "texture, rangement des UV : " + json(texture) + " " + packed;
            }
            JsonObject faces = ask("atelier_face_uv", "bone", "head", "cube", 0, "mode", "faces");
            JsonObject north = ask("atelier_face_uv", "bone", "head", "cube", 0, "face", "north", "uv",
                    array(8, 40, 14, 46), "rotation", 90);
            JsonObject hidden = ask("atelier_face_uv", "bone", "head", "cube", 0, "face", "down", "enabled", false);
            if (!faces.has("faces") || !north.getAsJsonObject("faces").get("north").toString().equals(
                    "[8.0,40.0,14.0,46.0,90]") || hidden.getAsJsonObject("faces").has("down")) {
                return "UV par face : " + faces + " " + north + " " + hidden;
            }
            if (error("atelier_face_uv", "{\"bone\":\"head\",\"cube\":0,\"face\":\"up\",\"uv\":[0,0,200,4]}") == null) {
                return "rectangle hors texture accepté";
            }
            call("atelier_view", "{\"tab\":\"paint\",\"select\":{\"bone\":\"head\",\"cube\":0}}");
            return null;
        });
        s.waitTicks(15).shot("UV par face réglée par MCP");
        async(s, "animation : état libre, courbes, clés en lot, poses, couches, événements", 1200, () -> {
            JsonObject box = ask("atelier_face_uv", "bone", "head", "cube", 0, "mode", "box");
            if (!box.has("uv")) {
                return "retour à l'UV boîte : " + box;
            }
            JsonObject created = ask("atelier_state", "op", "create", "name", "taunt");
            if (!created.get("current").getAsString().equals("taunt")) {
                return "état libre : " + created;
            }
            ask("atelier_clip", "state", "taunt", "length", 20, "end", "loop");
            key("head", "rx", 0, 0);
            key("head", "rx", 10, 30);
            key("arm_r", "rz", 0, 0);
            key("arm_r", "rz", 10, -40);
            JsonObject linear = ask("atelier_key_curve", "bone", "head", "tick", 0, "channel", "rx", "interp", "linear");
            JsonObject free = ask("atelier_key_curve", "bone", "head", "tick", 10, "channel", "rx", "left",
                    array(-3, -5), "right", array(3, 5));
            JsonObject read = ask("atelier_key_curve", "bone", "head", "tick", 10);
            JsonObject handle = read.getAsJsonArray("keys").get(0).getAsJsonObject();
            if (!linear.toString().contains("\"interp\":\"linear\"") || !free.get("changed").getAsBoolean()
                    || read.get("changed").getAsBoolean() || !handle.get("handle").getAsString().equals("free")
                    || !handle.get("right").toString().equals("[3.0,5.0]")) {
                return "courbes : " + linear + " " + free + " " + read;
            }
            JsonObject copied = ask("atelier_keys", "op", "copy", "bone", "head", "ticks", array(0, 10));
            JsonObject pasted = ask("atelier_keys", "op", "paste", "bone", "arm_l", "tick", 0);
            ask("atelier_keys", "op", "move", "bone", "arm_l", "ticks", array(10), "delta", 5);
            JsonObject erased = ask("atelier_keys", "op", "delete", "bone", "arm_l", "ticks", array(0, 15));
            JsonObject longer = ask("atelier_keys", "op", "stretch", "length", 40);
            if (copied.get("copied").getAsInt() != 2 || pasted.get("pasted").getAsInt() != 2
                    || erased.get("key_count").getAsInt() != 4 || longer.get("length").getAsInt() != 40) {
                return "clés en lot : " + copied + " " + pasted + " " + erased + " " + longer;
            }
            ask("atelier_pose", "op", "copy", "tick", 20);
            ask("atelier_pose", "op", "paste_mirrored", "tick", 40);
            ask("atelier_pose", "op", "mirror", "tick", 0);
            ask("atelier_pose", "op", "paste", "tick", 0);
            JsonObject layered = ask("atelier_layer", "op", "add", "weight", 0.5, "mask", strings("head"));
            JsonObject top = layered.getAsJsonArray("layers").get(1).getAsJsonObject();
            if (layered.get("layer").getAsInt() != 1 || top.get("weight").getAsDouble() != 0.5
                    || !top.get("mode").getAsString().equals("additive") || !top.get("mask").toString().equals(
                    "[\"head\"]")) {
                return "couche : " + layered;
            }
            key("head", "ry", 20, 15);
            ask("atelier_layer", "op", "add");
            JsonObject removed = ask("atelier_layer", "op", "remove", "index", 2);
            JsonObject replaced = ask("atelier_layer", "op", "set", "index", 1, "additive", false, "mute", false);
            JsonObject base = ask("atelier_layer", "op", "select", "index", 0);
            if (removed.getAsJsonArray("layers").size() != 2 || base.get("layer").getAsInt() != 0
                    || !replaced.toString().contains("\"mode\":\"replace\"")
                    || error("atelier_layer", "{\"op\":\"remove\",\"index\":0}") == null) {
                return "couches : " + removed + " " + replaced + " " + base;
            }
            ask("atelier_layer", "op", "set", "index", 1, "additive", true);
            ask("atelier_layer", "op", "select", "index", 0);
            JsonObject allowed = ask("atelier_event", "op", "list").getAsJsonObject("allowed");
            String sound = allowed.getAsJsonArray("sound").get(0).getAsString();
            ask("atelier_event", "op", "add", "tick", 8, "type", "shake", "id", "medium");
            ask("atelier_event", "op", "add", "tick", 12, "type", "fx", "id", "flash");
            ask("atelier_event", "op", "add", "tick", 12, "type", "sound", "id", sound);
            JsonObject events = ask("atelier_event", "op", "remove", "tick", 12);
            if (!allowed.get("fx").toString().contains("flash") || events.getAsJsonArray("events").size() != 1
                    || error("atelier_event", "{\"op\":\"add\",\"tick\":4,\"type\":\"fx\",\"id\":\"lightning\"}") == null
                    || error("atelier_event", "{\"op\":\"add\",\"tick\":4,\"type\":\"sound\",\"id\":"
                    + "\"minecraft:entity.generic.explode\"}") == null) {
                return "événements : " + allowed + " " + events;
            }
            JsonObject renamed = ask("atelier_state", "op", "rename", "name", "salute");
            ask("atelier_state", "op", "create", "name", "tmp_state");
            JsonObject deleted = ask("atelier_state", "op", "delete", "state", "tmp_state");
            List<String> states = names(deleted.getAsJsonArray("states"), "state");
            String fixed = states.get(0);
            if (!renamed.get("current").getAsString().equals("salute") || states.contains("tmp_state")
                    || states.contains("taunt") || !states.contains("salute") || !renamed.has("server")
                    || !deleted.get("server").getAsString().startsWith("Nothing removed")
                    || error("atelier_state", "{\"op\":\"delete\",\"state\":\"" + fixed + "\"}") == null) {
                return "états : " + renamed.get("current") + " " + states;
            }
            ask("atelier_clip", "state", "salute");
            ask("atelier_play", "state", "salute", "tick", 20);
            return null;
        });
        s.waitTicks(15).check("vu dans l'Atelier : état libre de 40 ticks, deux couches, un événement", () -> {
            AnimClip clip = clip();
            AtelierScreen a = (AtelierScreen) Scenarios.mc().screen;
            return clip != null && a.anim().state().equals("salute") && clip.length == 40 && clip.layers.size() == 2
                    && clip.layers.get(1).additive && clip.layers.get(1).mask.contains("head")
                    && clip.events.size() == 1 && clip.events.get(0).type().equals("shake") ? null
                    : "clip : " + (clip == null ? "absent" : a.anim().state() + " " + clip.length + " ticks, "
                    + clip.layers.size() + " couches, " + clip.events.size() + " événements");
        }).shot("état libre, couche et événement posés par MCP");
        async(s, "captures de la vue 3D : un angle, planche de cinq angles, bande de huit images", 1200, () -> {
            JsonObject before = ask("atelier_view");
            JsonArray one = call("atelier_view_capture", "{\"yaw\":25,\"pitch\":15,\"max_width\":640}");
            JsonArray sheet = call("atelier_view_sheet", "{}");
            JsonArray strip = call("atelier_filmstrip", "{\"state\":\"salute\",\"frames\":8,\"yaw\":205,\"pitch\":10}");
            JsonObject after = ask("atelier_view");
            int a = save(one, "mcp-outil-vue-3d.png"), b = save(sheet, "mcp-outil-planche.png"),
                    c = save(strip, "mcp-outil-bande.png");
            JsonObject info = json(sheet), film = json(strip);
            JsonArray ticks = film.getAsJsonArray("cells");
            if (json(one).get("width").getAsInt() > 640 || info.getAsJsonArray("cells").size() != 5
                    || info.get("columns").getAsInt() != 4 || ticks.size() != 8
                    || ticks.get(7).getAsJsonObject().get("tick").getAsDouble() != 40 || a < 500 || b < 2000 || c < 2000) {
                return "captures : " + json(one) + " " + info + " " + film;
            }
            return before.get("yaw").equals(after.get("yaw")) && before.get("distance").equals(after.get("distance"))
                    && before.get("tab").equals(after.get("tab")) ? null : "vue dérangée : " + before + " " + after;
        });
        McpToolsScenarioRig.rig(s);
        McpToolsScenarioRig.imports(s);
        McpToolsScenarioImage.image(s);
        McpToolsScenarioLayout.layout(s);
        McpToolsScenarioFx.fx(s);
        async(s, "export puis import : format du mod, bbmodel, Bedrock, clips", 1200, () -> {
            // « Essayer en jeu » (mode Effets) rouvre l'Atelier : l'état choisi revient au premier ; le clip de
            // salute doit avoir survécu (brouillon écrit à la fermeture, relu à l'ouverture) avec sa secousse.
            ask("atelier_clip", "state", "salute");
            // Onglet Modèle : atelier_undo y défait l'import (sur l'onglet Animer il déferait une étape du clip).
            JsonObject tree = ask("atelier_view", "tab", "model").get("tab").getAsString().equals("model")
                    ? ask("atelier_tree") : new JsonObject();
            cubes = tree.get("cube_count").getAsInt();
            TreeMap<String, String> files = new TreeMap<>();
            for (String format : List.of("model_json", "bbmodel", "bbmodel_animated", "geo", "bedrock_animation",
                    "clip_json")) {
                JsonObject out = ask("atelier_export", "format", format);
                files.put(format, out.get("content").getAsString());
                if (out.get("characters").getAsInt() < 50 || !out.get("content").getAsString().startsWith("{")) {
                    return "export " + format + " : " + out.get("characters");
                }
            }
            if (!files.get("bedrock_animation").contains("salute") || !files.get("geo").contains("1.12.0")
                    || !files.get("clip_json").contains("shake")) {
                return "contenu exporté inattendu : salute " + files.get("bedrock_animation").contains("salute")
                        + ", geo " + files.get("geo").contains("1.12.0") + ", shake "
                        + files.get("clip_json").contains("shake") + " ; clip " + files.get("clip_json")
                        .substring(0, Math.min(300, files.get("clip_json").length()));
            }
            JsonObject geo = ask("atelier_import", "format", "geo", "content", files.get("geo"));
            JsonObject undone = ask("atelier_undo");
            JsonObject bb = ask("atelier_import", "format", "bbmodel", "content", files.get("bbmodel"));
            if (geo.get("cube_count").getAsInt() != cubes || geo.get("texture_imported").getAsBoolean()
                    || undone.get("undone").getAsInt() != 1 || bb.get("cube_count").getAsInt() != cubes
                    || !bb.get("texture_imported").getAsBoolean()) {
                return "import de modèle : " + geo.get("cube_count") + " " + undone + " " + bb.get("cube_count");
            }
            JsonObject bedrock = ask("atelier_import", "format", "bedrock_animation", "content",
                    files.get("bedrock_animation"));
            JsonObject animated = ask("atelier_import", "format", "bbmodel_animation", "content",
                    files.get("bbmodel_animated"));
            if (bedrock.get("imported").getAsInt() < 1 || animated.get("imported").getAsInt() < 1
                    || error("atelier_import", "{\"format\":\"bbmodel\",\"content\":\"{pas du json\"}") == null) {
                return "import d'animations : " + bedrock.get("imported") + " " + animated.get("imported");
            }
            SelfTest.note("mcp : exports " + files.entrySet().stream().map(e -> e.getKey() + " "
                    + e.getValue().length()).toList());
            return null;
        });
        s.check("texture gardée par l'aller-retour, modèle entier", () -> {
            AtelierScreen a = (AtelierScreen) Scenarios.mc().screen;
            int opaque = 0;
            for (int pixel : a.doc().pixels()) {
                opaque += pixel >>> 24 != 0 ? 1 : 0;
            }
            return a.doc().model().cubeCount() == cubes && a.doc().model().bone("arm_l") != null && opaque > 300
                    ? null : a.doc().model().cubeCount() + " cubes, " + opaque + " pixels opaques";
        });
        async(s, "publication, refus du serveur en erreur d'outil, historique, restauration", 2400, () -> {
            JsonObject first = ask("atelier_publish");
            ask("atelier_clip", "state", "salute");
            JsonObject clip = ask("atelier_publish", "target", "clip");
            ask("atelier_view", "tab", "model");
            call("atelier_paint", "{\"op\":\"pixels\",\"color\":\"#FF0000\",\"points\":[[63,63]]}");
            JsonObject second = ask("atelier_publish");
            if (first.get("unsaved_changes").getAsBoolean() || second.get("unsaved_changes").getAsBoolean()) {
                return "publication : " + first + " " + clip + " " + second;
            }
            // Refus structuré : reconnu à son code, pas à un texte ni à la couleur du chat.
            String refused = error("model_spawn", "{\"id\":\"sf_absent\"}");
            if (refused == null || !refused.contains("refused")
                    || !refused.contains("arcadia_dungeon.model.spawn.unknown_model")) {
                return "refus du serveur non rendu en erreur avec son code : " + refused;
            }
            JsonArray versions = ask("atelier_history").getAsJsonArray("versions");
            if (versions.isEmpty()) {
                return "historique vide après deux publications";
            }
            call("atelier_paint", "{\"op\":\"pixels\",\"color\":\"#00FF00\",\"points\":[[62,63]]}");
            String version = versions.get(0).getAsString();
            if (error("atelier_restore", "{\"version\":\"" + version + "\"}") == null) {
                return "restauration acceptée malgré un travail non publié";
            }
            JsonObject restored = ask("atelier_restore", "version", version, "discard_changes", true);
            SelfTest.note("mcp : " + versions.size() + " version(s) dans l'historique, restaurée " + version);
            return restored.get("reloaded").getAsBoolean() ? null : "restauration : " + restored.get("reloaded");
        });
        s.check("version restaurée dans l'Atelier : le pixel de la seconde publication n'y est plus", () -> {
            AtelierScreen a = (AtelierScreen) Scenarios.mc().screen;
            int pixel = a.doc().pixels()[63 * a.doc().width() + 63];
            return pixel != 0xFFFF0000 && !a.doc().dirty ? null : String.format("pixel %08X, modifié %s", pixel,
                    a.doc().dirty);
        });
        McpToolsScenarioRig.rename(s);
        async(s, "client MCP indépendant : tools/mcp/mcp_probe.py", 1800, McpToolsScenario::probe);
        async(s, "configurateur : liste, attribution d'un modèle et d'une échelle, refus", 1800, () -> {
            String guard = guardNotice();
            if (guard != null) {
                return guard;
            }
            Thread.sleep(1200);
            JsonObject list = ask("content_list");
            List<String> enemies = names(list.getAsJsonArray("enemies"), "id");
            List<String> npcs = names(list.getAsJsonArray("npcs"), "id");
            if (!enemies.contains(SOLDIER) || npcs.isEmpty()) {
                return "liste : " + enemies + " " + npcs;
            }
            Thread.sleep(1200);
            JsonObject dressed = ask("content_assign", "kind", "enemy", "id", SOLDIER, "model", ID, "scale", 1.5)
                    .getAsJsonObject("entry");
            if (!dressed.get("model").getAsString().equals(ID) || dressed.get("scale").getAsDouble() != 1.5) {
                return "attribution : " + dressed;
            }
            Thread.sleep(1200);
            String unknown = error("content_assign", "{\"kind\":\"enemy\",\"id\":\"" + SOLDIER
                    + "\",\"model\":\"sf_absent\"}");
            Thread.sleep(1200);
            String worn = error("model_reset", "{\"id\":\"" + ID + "\"}");
            if (unknown == null || !unknown.contains("refused") || worn == null || !worn.contains("refused")
                    || !worn.contains("arcadia_dungeon.model.in_use")) {
                return "refus attendus : " + unknown + " / " + worn;
            }
            String detached = detach();
            if (detached != null) {
                return detached;
            }
            Thread.sleep(1200);
            npc = npcs.get(0);
            JsonObject merchant = ask("content_assign", "kind", "npc", "id", npc, "model", ID)
                    .getAsJsonObject("entry");
            Thread.sleep(1200);
            JsonObject back = ask("content_assign", "kind", "npc", "id", npc, "model", "").getAsJsonObject("entry");
            Thread.sleep(1200);
            JsonObject bare = ask("content_assign", "kind", "enemy", "id", SOLDIER, "model", "", "scale", 1)
                    .getAsJsonObject("entry");
            return merchant.get("model").getAsString().equals(ID) && back.get("model").getAsString().isEmpty()
                    && bare.get("model").getAsString().isEmpty() ? null : "personnage : " + merchant + " " + back
                    + " " + bare;
        });
        McpToolsScenarioRig.admin(s);
        McpToolsScenarioRig.chat(s);
        s.act("difficulté normale pour le mannequin", () -> {
            net.minecraft.world.Difficulty before = Scenarios.server(server -> {
                net.minecraft.world.Difficulty was = server.getWorldData().getDifficulty();
                server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                return was;
            });
            if (McpScenario.difficulty == null) {
                McpScenario.difficulty = before;
            }
        });
        async(s, "écran fermé, mannequin posé, état libre joué", () -> {
            JsonObject closed = ask("close_screen");
            ask("model_spawn", "id", ID, "state", "salute");
            JsonObject played = ask("model_play", "state", "salute");
            return closed.get("closed").getAsString().equals("AtelierScreen") && played.get("sent").getAsString()
                    .endsWith("model play salute") ? null : closed + " " + played;
        });
        s.waitTicks(30).shot("mannequin posé par MCP, état libre joué");
        McpToolsScenarioRig.cadence(s);
        async(s, "model_play_at : refus sans cible, puis état joué par le mannequin regardé", 1200,
                McpToolsScenario::playAt);
        async(s, "un mannequin de chaque type, export des modèles lancé", 1800, McpToolsScenario::kinds);
        s.waitTicks(20).shot("mannequins de chaque type posés par MCP");
        async(s, "mannequin au repos puis retiré, copie d'un modèle, retour au défaut, suppression", 1200, () -> {
            ask("model_play");
            ask("model_despawn");
            if (error("model_play", "{}") == null) {
                return "état joué sans mannequin";
            }
            call("atelier_open", "{\"id\":\"" + ID + "\"}");
            JsonObject copy = ask("atelier_duplicate_model", "source", ID, "id", COPY, "name", "Copie MCP");
            if (!copy.get("id").getAsString().equals(COPY) || copy.get("cube_count").getAsInt() != cubes) {
                return "copie : " + copy.get("id") + " " + copy.get("cube_count");
            }
            ask("atelier_reset_default");
            ask("close_screen");
            ask("model_reset", "id", ID, "state", "salute");
            ask("model_reset", "id", ID);
            for (int i = 0; i < 40; i++) {
                String custom = ask("atelier_list").get("custom").toString();
                if (!custom.contains("\"" + ID + "\"") && !custom.contains(COPY)) {
                    return null;
                }
                Thread.sleep(250);
            }
            return "modèles encore listés : " + ask("atelier_list").get("custom");
        });
    }
}
