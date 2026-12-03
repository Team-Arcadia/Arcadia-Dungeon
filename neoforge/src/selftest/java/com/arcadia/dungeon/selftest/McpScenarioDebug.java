package com.arcadia.dungeon.selftest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;


import static com.arcadia.dungeon.selftest.McpScenario.*;

/** Étapes du scénario {@code mcp} : débogage du donjon par le client HTTP. */
final class McpScenarioDebug {

    /**
     * Débogage du donjon par le client HTTP : refus tant que l'option du serveur est éteinte, puis partie des Cimes,
     * acte dans {@code game_state}, salle du capitaine, ennemis, phase 2 et mort du boss (victoire normale).
     */
    static void debugging(Scenario s) {
        s.act("Atelier fermé, option de débogage du serveur éteinte", () -> {
            Scenarios.mc().setScreen(null);
            debugOption(false);
        }).until("commandes de débogage absentes", 100, () -> !debugVisible());
        async(s, "débogage éteint : le serveur refuse, l'outil dit quoi activer", () -> {
            String refused = error("dungeon_teleport_room", "{\"room\":\"boss\"}");
            String kill = error("boss_control", "{\"action\":\"kill\"}");
            return refused != null && refused.contains("debugCommands") && refused.contains("arcadia_dungeon.debug")
                    && kill != null && kill.contains("debugCommands") ? null : "réponses : " + refused + " / " + kill;
        });
        s.act("option du serveur allumée en cours de session, liste des commandes non renvoyée par le test", () ->
                Scenarios.server(server -> {
                    com.arcadia.dungeon.server.ServerSettings.testDebugCommands(true);
                    return null;
                })).until("le serveur renvoie de lui-même l'arbre de commandes, sans reconnexion", 100,
                McpScenario::debugVisible);
        async(s, "option prise en compte sans reconnexion : refus structuré du serveur hors partie", () -> {
            // Hors partie : le serveur exécute la commande et la refuse pour cette raison, plus comme inconnue ;
            // le refus vient du résultat structuré (« result: »), pas de la couleur du chat.
            String refused = error("dungeon_debug_state", "{}");
            return refused != null && !refused.contains("debugCommands") && refused.contains("refused")
                    && refused.contains("result:") && !refused.contains("chat fallback") ? null
                    : "réponse : " + refused;
        });
        s.act("difficulté normale, classe choisie, liste des commandes renvoyée", () -> {
            net.minecraft.world.Difficulty before = Scenarios.server(server -> {
                net.minecraft.world.Difficulty was = server.getWorldData().getDifficulty();
                server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                server.getPlayerList().getPlayers().forEach(player ->
                        com.arcadia.dungeon.ArcadiaDungeon.runs().selectClass(player, "arcadia_dungeon:guardian"));
                return was;
            });
            if (difficulty == null) {
                difficulty = before;
            }
            debugOption(true);
        }).until("commandes de débogage reçues par le client", 100, McpScenario::debugVisible);
        async(s, "hors partie : refus du serveur rendu en erreur d'outil", () -> {
            String refused = error("dungeon_debug_state", "{}");
            return refused == null ? "état rendu hors partie" : refused.contains("{\\\"dungeon") ? refused : null;
        });
        async(s, "partie des Cimes lancée, acte lu dans game_state", 3600, () -> {
            call("dungeon_lobby_create", "{\"dungeon\":\"arcadia_dungeon:peaks\",\"seed\":\"42\"}");
            call("dungeon_lobby_start", "{}");
            for (int i = 0; i < 300; i++) {
                JsonObject run = runState();
                if (run.get("active").getAsBoolean() && run.has("act") && !run.get("act").getAsString().isEmpty()) {
                    act = run.get("act").getAsString();
                    JsonObject state = debugState();
                    return state.get("dungeon").getAsString().equals("arcadia_dungeon:peaks")
                            && state.get("act").getAsString().equals(act) ? null : "état : " + state + ", acte " + act;
                }
                Thread.sleep(500);
            }
            return "pas d'acte dans game_state : " + runState();
        });
        async(s, "téléporté dans la salle du capitaine, acte suivi par game_state", 1200, () -> {
            JsonObject sent = json(call("dungeon_teleport_room", "{\"room\":\"captain_hall\"}"));
            JsonObject state = debugState();
            if (!state.get("room_id").getAsString().equals("captain_hall")) {
                return "salle : " + state + " après " + sent;
            }
            String wanted = state.get("act").getAsString();
            for (int i = 0; i < 20; i++) {
                if (runState().get("act").getAsString().equals(wanted)) {
                    return wanted.isEmpty() || wanted.equals(act) ? "acte inchangé : " + wanted : null;
                }
                Thread.sleep(250);
            }
            return "game_state garde l'acte " + runState().get("act") + " au lieu de " + wanted;
        });
        async(s, "ennemis apparus près du joueur, comptés par la partie", 1200, () -> {
            int before = debugState().get("enemies").getAsInt();
            if (error("dungeon_spawn_enemy", "{\"enemy\":\"minecraft:zombie\",\"count\":1}") == null) {
                return "ennemi hors catalogue accepté, ou refus du serveur pas rendu en erreur d'outil";
            }
            try {
                JsonObject params = new JsonObject();
                params.addProperty("name", "dungeon_spawn_enemy");
                params.add("arguments", JsonParser.parseString(
                        "{\"enemy\":\"arcadia_dungeon:peaks_squire\",\"count\":9}"));
                JsonObject result = rpc("tools/call", params);
                if (!result.get("isError").getAsBoolean()) {
                    return "9 ennemis acceptés par le schéma";
                }
            } catch (IllegalStateException expected) {
                // attendu : hors bornes
            }
            if (debugState().get("enemies").getAsInt() != before) {
                return "ennemis apparus par un refus";
            }
            call("dungeon_spawn_enemy", "{\"enemy\":\"arcadia_dungeon:peaks_squire\",\"count\":3}");
            enemies = debugState().get("enemies").getAsInt() - before;
            return enemies == 3 ? null : "ennemis apparus : " + enemies;
        });
        s.waitTicks(30).shot("ennemis apparus par MCP dans la salle du capitaine");
        async(s, "boss : salle, phase 2 forcée, mort déclenchée", 2400, () -> {
            call("dungeon_teleport_room", "{\"room\":\"boss\"}");
            JsonObject state = debugState();
            for (int i = 0; i < 120 && state.get("boss_phase").getAsInt() == 0; i++) {
                Thread.sleep(500);
                state = debugState();
            }
            if (state.get("boss_phase").getAsInt() != 1 || state.get("boss_phases").getAsInt() != 3) {
                return "boss : " + state;
            }
            call("boss_control", "{\"action\":\"phase\",\"phase\":2}");
            state = debugState();
            if (state.get("boss_phase").getAsInt() != 2 || !runState().get("boss_active").getAsBoolean()) {
                return "phase 2 : " + state + " " + runState();
            }
            JsonObject kill = json(call("boss_control", "{\"action\":\"kill\"}"));
            for (int i = 0; i < 120; i++) {
                if (!runState().get("active").getAsBoolean()) {
                    return null;
                }
                Thread.sleep(500);
            }
            return "partie encore active après la mort du boss : " + kill;
        });
        s.until("partie finie côté serveur", 600, () -> Scenarios.server(server -> server.getPlayerList().getPlayers()
                        .stream().allMatch(p -> com.arcadia.dungeon.ArcadiaDungeon.runs().runOf(p.getUUID()).isEmpty())))
                .waitTicks(40).shot("victoire après la mort du boss déclenchée par MCP");
        s.act("écran de résultat fermé", () -> Scenarios.mc().setScreen(null));
    }
}
