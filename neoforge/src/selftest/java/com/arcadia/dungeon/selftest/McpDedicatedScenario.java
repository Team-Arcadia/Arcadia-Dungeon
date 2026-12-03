package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.mcp.McpClient;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

import static com.arcadia.dungeon.selftest.McpScenario.async;
import static com.arcadia.dungeon.selftest.McpScenario.call;
import static com.arcadia.dungeon.selftest.McpScenario.debugState;
import static com.arcadia.dungeon.selftest.McpScenario.json;
import static com.arcadia.dungeon.selftest.McpScenario.runState;

/**
 * Essai du MCP contre un serveur dédié ({@code -Pselftest=mcp_dedicated -PmcpServer=127.0.0.1:25599}, lancé par
 * {@code tools/mcp/dedicated_trial.py}) : le client de l'auto-test se connecte au serveur au lieu d'ouvrir un monde
 * solo, vérifie qu'aucun serveur intégré ne tourne, allume le MCP, lance le client indépendant {@code mcp_probe.py}
 * puis déroule une partie avec les outils de débogage et un outil d'administration. Le serveur dédié doit avoir
 * {@code debugCommands = true} et le joueur doit être opérateur (le script s'en charge).
 */
final class McpDedicatedScenario {

    private McpDedicatedScenario() {}

    static String address() {
        return System.getProperty("arcadia_dungeon.selftest.server", "127.0.0.1:25599");
    }

    static Scenario build() {
        Scenario s = new Scenario("mcp_dedicated");
        s.act("connexion au serveur dédié " + address(), () -> {
            var mc = Scenarios.mc();
            ServerData data = new ServerData("mcp_dedicated", address(), ServerData.Type.OTHER);
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address()), data, false,
                    null);
        }).until("joueur dans le monde du serveur dédié", 2400, () -> Scenarios.mc().player != null
                        && Scenarios.mc().level != null && Scenarios.mc().getConnection() != null)
                .check("aucun serveur intégré : le monde vient du serveur dédié", () ->
                        Scenarios.mc().getSingleplayerServer() == null && !Scenarios.mc().isLocalServer() ? null
                                : "serveur intégré présent")
                .waitTicks(40)
                .act("classe choisie, MCP allumé", () -> {
                    Scenarios.cmd("arcadia_dungeon class arcadia_dungeon:guardian");
                    FxConfig.setMcpEnabled(true);
                }).until("serveur MCP actif", 200, McpClient::running).waitTicks(10)
                .shot("client connecté au serveur dédié, MCP actif");
        async(s, "lecture de l'état sans serveur intégré", () -> {
            JsonObject state = json(call("game_state", "{}"));
            json(call("help", "{\"topic\":\"limits\"}"));
            json(call("atelier_list", "{}"));
            return state.has("player") ? null : "game_state : " + state;
        });
        async(s, "client MCP indépendant : tools/mcp/mcp_probe.py", 1800, McpToolsScenario::probe);
        async(s, "partie lancée sur le serveur dédié", 3600, () -> {
            call("dungeon_lobby_create", "{\"dungeon\":\"arcadia_dungeon:sanctum\",\"seed\":\"7\"}");
            call("dungeon_lobby_start", "{}");
            for (int i = 0; i < 300; i++) {
                if (runState().get("active").getAsBoolean()) {
                    JsonObject state = debugState();
                    return state.get("dungeon").getAsString().equals("arcadia_dungeon:sanctum") ? null
                            : "état : " + state;
                }
                Thread.sleep(500);
            }
            return "partie jamais active : " + runState();
        });
        async(s, "outils de débogage : ennemis, salle du boss, intro, mort", 2400, () -> {
            int before = debugState().get("enemies").getAsInt();
            call("dungeon_spawn_enemy", "{\"enemy\":\"arcadia_dungeon:sanctum_soldier\",\"count\":2}");
            int spawned = debugState().get("enemies").getAsInt() - before;
            if (spawned != 2) {
                return "ennemis apparus : " + spawned;
            }
            call("dungeon_teleport_room", "{\"room\":\"boss\"}");
            JsonObject state = debugState();
            for (int i = 0; i < 120 && state.get("boss_phase").getAsInt() == 0; i++) {
                Thread.sleep(500);
                state = debugState();
            }
            if (state.get("boss_phase").getAsInt() < 1) {
                return "boss absent : " + state;
            }
            call("boss_control", "{\"action\":\"intro\"}");
            call("boss_control", "{\"action\":\"kill\"}");
            for (int i = 0; i < 120; i++) {
                if (!runState().get("active").getAsBoolean()) {
                    SelfTest.note("mcp_dedicated : partie finie par boss_control kill sur le serveur dédié ("
                            + spawned + " ennemis de débogage)");
                    return null;
                }
                Thread.sleep(500);
            }
            return "partie encore active après la mort du boss";
        });
        s.waitTicks(40).shot("victoire sur le serveur dédié");
        s.act("écran de résultat fermé", () -> Scenarios.mc().setScreen(null));
        async(s, "outil d'administration sur le serveur dédié", 600, () -> {
            Thread.sleep(1200);
            JsonObject history = json(call("admin_history", "{\"op\":\"list\"}"));
            return history.has("entries") ? null : "admin_history : " + history;
        });
        s.act("MCP éteint", () -> FxConfig.setMcpEnabled(false));
        return s;
    }
}
