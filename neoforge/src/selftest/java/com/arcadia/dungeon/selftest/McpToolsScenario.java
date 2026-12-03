package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.mcp.McpClient;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.arcadia.dungeon.selftest.McpScenario.async;
import static com.arcadia.dungeon.selftest.McpScenario.call;
import static com.arcadia.dungeon.selftest.McpScenario.error;
import static com.arcadia.dungeon.selftest.McpScenario.json;

import static com.arcadia.dungeon.selftest.McpToolsScenarioAtelier.*;

/**
 * Suite de {@link McpScenario} : chaque outil du serveur de pilotage est appelé au moins une fois par le client
 * HTTP du test, sur le modèle {@code sf_mcp} créé plus haut (édition, UV par face, états libres, couches,
 * événements, courbes, captures de la vue 3D, import et export, publication, historique, configurateur,
 * mannequin, suppression), puis sur des parties de donjon. Un client MCP écrit en Python, sans lien avec le mod,
 * est lancé contre le même serveur. La dernière étape compare les outils appelés à {@code tools/list}.
 */
final class McpToolsScenario {

    static final String ID = "sf_mcp";
    static final String COPY = "sf_mcp_copy";
    static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";
    static volatile String npc = "";
    static volatile String probe = "";
    static volatile int cubes;

    private McpToolsScenario() {}

    /** Retire les brouillons de clips des modèles d'essai (gardés par modèle sur le disque du client). */
    static void wipeClips() {
        for (String id : List.of(McpScenario.ID, COPY)) {
            Path folder = com.arcadia.dungeon.client.atelier.AtelierClient.dir("anim").resolve(id);
            try (java.util.stream.Stream<Path> files = Files.list(folder)) {
                for (Path file : files.toList()) {
                    Files.deleteIfExists(file);
                }
                Files.deleteIfExists(folder);
            } catch (java.io.IOException | RuntimeException e) {
                // Pas de brouillon de clip : rien à retirer.
            }
        }
    }

    /** Rend au soldat et au personnage leur allure d'origine (restes d'un essai, nettoyage). */
    static void undress() {
        try {
            String role = npc;
            Scenarios.server(server -> {
                com.google.gson.JsonObject base = com.arcadia.dungeon.core.enemy.EnemyWriter.json(
                        com.arcadia.dungeon.ArcadiaDungeon.enemies().base(SOLDIER).orElseThrow());
                com.arcadia.dungeon.ArcadiaDungeon.content().saveEnemy(server, SOLDIER, base.toString(), "selftest");
                if (!role.isEmpty()) {
                    com.arcadia.dungeon.sanctuary.NpcLooks.restore(role, "selftest");
                }
                return null;
            });
        } catch (RuntimeException e) {
            SelfTest.note("mcp : allure d'origine non rendue (" + e + ")");
        }
    }

    static JsonObject args(Object... pairs) {
        JsonObject out = new JsonObject();
        for (int i = 0; i < pairs.length; i += 2) {
            Object value = pairs[i + 1];
            if (value instanceof JsonElement element) {
                out.add((String) pairs[i], element);
            } else if (value instanceof Number number) {
                out.addProperty((String) pairs[i], number);
            } else if (value instanceof Boolean flag) {
                out.addProperty((String) pairs[i], flag);
            } else {
                out.addProperty((String) pairs[i], String.valueOf(value));
            }
        }
        return out;
    }

    static JsonObject ask(String tool, Object... pairs) throws Exception {
        return json(call(tool, args(pairs).toString()));
    }

    static Path shots() {
        return Scenarios.mc().gameDirectory.toPath().resolve("selftest-shots");
    }

    /** Écrit l'image rendue par un outil dans le dossier des captures ; rend sa taille en octets. */
    static int save(JsonArray content, String name) throws Exception {
        JsonObject image = content.get(0).getAsJsonObject();
        byte[] png = Base64.getDecoder().decode(image.get("data").getAsString());
        if (png.length < 8 || (png[0] & 255) != 0x89 || png[1] != 'P' || !image.get("mimeType").getAsString()
                .equals("image/png")) {
            throw new IllegalStateException(name + " : pas une image PNG");
        }
        Files.createDirectories(shots());
        Files.write(shots().resolve(name), png);
        return png.length;
    }

    static List<String> names(JsonArray array, String key) {
        List<String> out = new ArrayList<>();
        array.forEach(e -> out.add(e.getAsJsonObject().get(key).getAsString()));
        return out;
    }

    static AnimClip clip() {
        return Scenarios.mc().screen instanceof AtelierScreen a ? a.anim().clip() : null;
    }

    /**
     * Message d'éditeur ignoré par le serveur de jeu : l'outil rend une erreur qui le dit, et {@code game_state}
     * expose le dernier dans {@code last_guard_notice}. Le serveur n'envoie qu'un avis toutes les deux secondes.
     */
    static String guardNotice() throws Exception {
        if (!ask("game_state").has("last_guard_notice")) {
            return "game_state sans last_guard_notice";
        }
        String refused = null;
        for (int attempt = 0; attempt < 3 && refused == null; attempt++) {
            Thread.sleep(2200);
            // Une demande partie juste avant celle de l'outil : la garde du serveur ignore la seconde.
            Scenarios.mc().submit(() -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                    com.arcadia.dungeon.net.ContentAction.of(com.arcadia.dungeon.net.ContentAction.REQUEST))).get();
            String error = error("content_list", "{}");
            refused = error != null && error.contains("guard notice code=too_soon") ? error : null;
        }
        if (refused == null) {
            // L'outil a répondu chaque fois avant l'avis : deux demandes dans le même tick, lues par game_state.
            Thread.sleep(2200);
            Scenarios.mc().submit(() -> {
                for (int i = 0; i < 2; i++) {
                    net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                            com.arcadia.dungeon.net.ContentAction.of(com.arcadia.dungeon.net.ContentAction.REQUEST));
                }
            }).get();
            Thread.sleep(500);
        }
        JsonElement last = ask("game_state").get("last_guard_notice");
        SelfTest.note("mcp : avis de garde " + last + (refused == null ? " (lu par game_state seulement)"
                : " (rendu aussi en erreur par content_list)"));
        return last != null && last.isJsonObject() && last.getAsJsonObject().get("code").getAsString()
                .equals("too_soon") && !last.getAsJsonObject().get("channel").getAsString().isEmpty() ? null
                : "last_guard_notice : " + last;
    }

    /** {@code model_detach} sur le modèle porté par le soldat : liste seule, puis détachement, puis plus personne. */
    static String detach() throws Exception {
        JsonObject listed = ask("model_detach", "id", ID);
        JsonObject who = listed.getAsJsonObject("result");
        if (who == null || !who.get("ok").getAsBoolean() || !who.get("code").getAsString().equals(
                "arcadia_dungeon.model.detach.confirm") || !who.getAsJsonArray("args").get(0).getAsString()
                .equals(ID)) {
            return "model_detach sans confirm : " + listed;
        }
        String still = error("model_reset", "{\"id\":\"" + ID + "\"}");
        if (still == null || !still.contains("arcadia_dungeon.model.in_use")) {
            return "modèle détaché sans confirm : " + still;
        }
        JsonObject done = ask("model_detach", "id", ID, "confirm", true).getAsJsonObject("result");
        if (done == null || !done.get("ok").getAsBoolean() || !done.get("code").getAsString().equals(
                "arcadia_dungeon.model.detach.done")) {
            return "model_detach avec confirm : " + done;
        }
        String none = error("model_detach", "{\"id\":\"" + ID + "\",\"confirm\":true}");
        String unknown = error("model_detach", "{\"id\":\"sf_absent\"}");
        SelfTest.note("mcp : model_detach → porteurs " + who.get("args") + ", détachés " + done.get("args"));
        return none != null && none.contains("arcadia_dungeon.model.detach.none") && unknown != null
                && unknown.contains("arcadia_dungeon.model.") ? null : "refus de model_detach : " + none + " / "
                + unknown;
    }

    /** Vrai si l'appel est refusé avant d'atteindre le jeu (argument hors schéma : erreur de protocole). */
    static boolean rejected(String tool, String arguments) throws Exception {
        try {
            error(tool, arguments);
            return false;
        } catch (IllegalStateException e) {
            return e.getMessage().contains("Invalid arguments");
        }
    }

    /** Tourne le regard du joueur (thread client) et laisse le serveur le recevoir. */
    static void look(net.minecraft.world.phys.Vec3 at) throws Exception {
        Scenarios.mc().submit(() -> {
            var player = Scenarios.mc().player;
            if (at == null) {
                player.setXRot(-90);
            } else {
                player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at);
            }
        }).get();
        Thread.sleep(400);
    }

    static String playAt() throws Exception {
        look(null);
        String none = error("model_play_at", "{\"state\":\"salute\"}");
        if (none == null || !none.contains("arcadia_dungeon.model.playat.none")) {
            return "model_play_at sans cible : " + none;
        }
        if (!rejected("model_play_at", "{\"state\":\"Salute!\"}")) {
            return "état hors motif accepté";
        }
        // Le mannequin posé à l'étape précédente : l'entité la plus proche du joueur.
        net.minecraft.world.phys.Vec3 target = Scenarios.mc().submit(() -> {
            var player = Scenarios.mc().player;
            net.minecraft.world.entity.Entity nearest = null;
            for (net.minecraft.world.entity.Entity entity : Scenarios.mc().level.entitiesForRendering()) {
                if (entity != player && entity instanceof net.minecraft.world.entity.LivingEntity
                        && entity.distanceTo(player) < 12 && (nearest == null
                        || entity.distanceTo(player) < nearest.distanceTo(player))) {
                    nearest = entity;
                }
            }
            return nearest == null ? null : nearest.getBoundingBox().getCenter();
        }).get();
        if (target == null) {
            return "aucun mannequin près du joueur";
        }
        look(target);
        JsonObject played = ask("model_play_at", "state", "salute").getAsJsonObject("result");
        if (played == null || !played.get("code").getAsString().equals("arcadia_dungeon.model.playat.done")) {
            return "model_play_at sur le mannequin : " + played;
        }
        JsonObject rest = ask("model_play_at").getAsJsonObject("result");
        return rest != null && rest.get("ok").getAsBoolean() ? null : "retour au repos : " + rest;
    }

    /** Un mannequin par type de la commande (quatre au plus à la fois), puis l'export de la catégorie modèles. */
    static String kinds() throws Exception {
        String[][] dummies = {{"enemy", "sanctum_soldier"}, {"npc", "merchant"}, {"familiar", "hunter_familiar"},
                {"turret", "engineer_turret"}, {"trap", "trap_pendulum"}, {"chest", "chest_common"}};
        ask("model_despawn");
        StringBuilder seen = new StringBuilder();
        for (int i = 0; i < dummies.length; i++) {
            if (i == 3) {
                Thread.sleep(600);
                ask("model_despawn");
            }
            JsonObject reply = ask("model_spawn", "id", dummies[i][1], "kind", dummies[i][0]);
            JsonObject result = reply.getAsJsonObject("result");
            if (result == null || !result.get("ok").getAsBoolean() || !result.get("code").getAsString().equals(
                    "arcadia_dungeon.model.spawn.done") || !reply.get("sent").getAsString().endsWith(
                    "model spawn " + dummies[i][1] + " - " + dummies[i][0])) {
                return "mannequin " + dummies[i][0] + " : " + reply;
            }
            seen.append(dummies[i][0]).append(' ');
        }
        if (!rejected("model_spawn", "{\"id\":\"sanctum_soldier\",\"kind\":\"boat\"}")) {
            return "type hors énumération accepté";
        }
        JsonObject export = ask("content_export", "name", "selftest_mcp", "category", "models");
        if (!export.get("sent").getAsString().endsWith("export selftest_mcp modeles")) {
            return "export : " + export;
        }
        SelfTest.note("mcp : mannequins posés " + seen.toString().trim() + " ; export → structuré "
                + export.get("structured") + ", " + export.get("messages"));
        Thread.sleep(600);
        ask("model_despawn");
        // Le mannequin de l'étape suivante : le modèle d'essai, dans son état libre.
        ask("model_spawn", "id", ID, "state", "salute");
        return null;
    }

    static void key(String bone, String channel, int tick, double value) throws Exception {
        ask("atelier_key", "op", "set", "bone", bone, "channel", channel, "tick", tick, "value", value);
    }

    static JsonArray array(Number... values) {
        JsonArray out = new JsonArray();
        for (Number value : values) {
            out.add(value);
        }
        return out;
    }

    static JsonArray strings(String... values) {
        JsonArray out = new JsonArray();
        for (String value : values) {
            out.add(value);
        }
        return out;
    }

    static JsonArray sel(String bone, int cube) {
        JsonObject one = new JsonObject();
        one.addProperty("bone", bone);
        if (cube >= 0) {
            one.addProperty("cube", cube);
        }
        JsonArray out = new JsonArray();
        out.add(one);
        return out;
    }

    // ---------------------------------------------------------------- client indépendant

    /** Lance le script Python de {@code tools/mcp} contre ce serveur ; sa sortie va dans {@code mcp-probe.log}. */
    static String probe() throws Exception {
        Path game = Scenarios.mc().gameDirectory.toPath().toAbsolutePath();
        Path script = null;
        for (Path dir = game; dir != null && script == null; dir = dir.getParent()) {
            Path candidate = dir.resolve("tools").resolve("mcp").resolve("mcp_probe.py");
            script = Files.isRegularFile(candidate) ? candidate : null;
        }
        if (script == null) {
            return "tools/mcp/mcp_probe.py introuvable depuis " + game;
        }
        Path log = game.resolve("mcp-probe.log");
        Process process = null;
        for (String python : List.of("python", "python3", "py")) {
            try {
                ProcessBuilder builder = new ProcessBuilder(python, script.toString(), "--url",
                        "http://127.0.0.1:" + McpClient.port() + "/mcp", "--token-file",
                        McpClient.tokenFile().toAbsolutePath().toString(), "--out", shots().toString());
                builder.environment().put("PYTHONIOENCODING", "utf-8");
                builder.redirectErrorStream(true).redirectOutput(log.toFile());
                process = builder.start();
                break;
            } catch (java.io.IOException e) {
                // Interpréteur absent sous ce nom : on essaie le suivant.
            }
        }
        if (process == null) {
            return "aucun interpréteur Python trouvé (python, python3, py)";
        }
        if (!process.waitFor(60, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            return "le script n'a pas fini en 60 s";
        }
        probe = Files.readString(log, StandardCharsets.UTF_8);
        return process.exitValue() == 0 && probe.contains("tous les contrôles passent") ? null
                : "sortie " + process.exitValue() + " : " + probe;
    }

    // ---------------------------------------------------------------- parties

    /** Outils de partie que le débogage n'a pas touchés : sortie du lobby, arrêt d'une partie, génération par seed. */
    static void runs(Scenario s) {
        async(s, "lobby créé puis quitté", () -> {
            ask("dungeon_lobby_create", "dungeon", "arcadia_dungeon:sanctum", "seed", "7");
            JsonObject left = ask("dungeon_leave");
            return left.get("sent").getAsString().endsWith("leave") ? null : "sortie : " + left;
        });
        async(s, "partie lancée puis arrêtée par l'outil d'administration", 3600, () -> {
            ask("dungeon_lobby_create", "dungeon", "arcadia_dungeon:sanctum", "seed", "7");
            ask("dungeon_lobby_start");
            boolean active = false;
            for (int i = 0; i < 300 && !active; i++) {
                Thread.sleep(500);
                active = McpScenario.runState().get("active").getAsBoolean();
            }
            if (!active) {
                return "partie jamais active";
            }
            ask("dungeon_stop");
            for (int i = 0; i < 60; i++) {
                if (!McpScenario.runState().get("active").getAsBoolean()) {
                    return null;
                }
                Thread.sleep(500);
            }
            return "partie encore active après dungeon_stop";
        });
        s.act("écran de fin fermé", () -> Scenarios.mc().setScreen(null)).waitTicks(40);
        async(s, "donjon généré par seed", 3600, () -> {
            JsonObject generated = ask("dungeon_generate", "seed", "11");
            Thread.sleep(3000);
            String left = error("dungeon_leave", "{}");
            SelfTest.note("mcp : dungeon_generate → " + generated.get("messages") + ", puis dungeon_leave → "
                    + (left == null ? "accepté" : left));
            return null;
        });
        s.act("écran fermé après la génération", () -> Scenarios.mc().setScreen(null)).waitTicks(40);
    }

    // ---------------------------------------------------------------- couverture

    static void coverage(Scenario s) {
        async(s, "couverture : chaque outil de tools/list a été appelé par le scénario", () -> {
            List<String> names = names(McpScenario.rpc("tools/list", null).getAsJsonArray("tools"), "name");
            List<String> missing = new ArrayList<>(names);
            missing.removeAll(McpScenario.CALLED.keySet());
            StringBuilder table = new StringBuilder();
            for (String name : names) {
                table.append(name).append(" → ").append(McpScenario.CALLED.getOrDefault(name, "JAMAIS APPELÉ"))
                        .append('\n');
            }
            Files.writeString(Scenarios.mc().gameDirectory.toPath().resolve("mcp-coverage.txt"), table.toString(),
                    StandardCharsets.UTF_8);
            SelfTest.note("mcp : " + (names.size() - missing.size()) + "/" + names.size() + " outils appelés ; client"
                    + " Python : " + (probe.isEmpty() ? "non lancé" : probe.lines().filter(l -> l.startsWith("ok"))
                    .count() + " contrôles passés"));
            return missing.isEmpty() ? null : "outils jamais appelés : " + missing;
        });
    }
}
