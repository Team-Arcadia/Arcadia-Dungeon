package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.ServerReplies;
import com.arcadia.dungeon.client.atelier.AtelierListScreen;
import com.arcadia.dungeon.client.atelier.AtelierNewScreen;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.model.ModelClient;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.net.ModelResult;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.client;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.readable;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.integer;
import static com.arcadia.dungeon.client.mcp.McpKit.mc;
import static com.arcadia.dungeon.client.mcp.McpKit.string;

/**
 * Outils de l'Atelier pour la session : ouverture d'un modèle, création par l'assistant, publication.
 */
final class AtelierSessionTools {

    private AtelierSessionTools() {}

    static McpResult open(JsonObject args) {
        synchronized (McpLog.COMMANDS) {
            return openAlone(args);
        }
    }

    private static McpResult openAlone(JsonObject args) {
        String id = string(args, "id", "");
        long mark = client(() -> {
            if (mc().player == null || mc().player.connection == null) {
                throw fail("The player is not in a world.");
            }
            if (!id.isEmpty() && !ModelLimits.usable(id)) {
                throw fail("'" + id + "' is not a model id. Call atelier_list.");
            }
            McpLog.clearChat();
            long before = ServerReplies.mark();
            mc().player.connection.sendCommand("arcadia_dungeon atelier" + (id.isEmpty() ? "" : " " + id));
            return before;
        });
        // Ouvert, ou refus structuré du serveur de jeu : inutile d'attendre le délai entier après un refus.
        McpKit.await(4000, mark, () -> opened(id) || refusal(mark) != null);
        if (!client(() -> opened(id))) {
            ServerReplies.Command refusal = refusal(mark);
            if (refusal != null) {
                throw fail("The game server refused to open the Atelier" + (id.isEmpty() ? "" : " on '" + id + "'")
                        + ": " + refusal.text() + " | result: " + McpKit.json(refusal));
            }
            JsonArray messages = McpLog.messages();
            throw fail("The Atelier did not open" + (id.isEmpty() ? "" : " on '" + id + "'") + ": the player lacks"
                    + " the models permission or the model does not exist. Server answer (chat, no structured"
                    + " result): " + messages);
        }
        return client(() -> McpResult.json(id.isEmpty() ? AtelierTools.list() : AtelierTools.tree(atelier())));
    }

    static boolean opened(String id) {
        return id.isEmpty() ? mc().screen instanceof AtelierListScreen
                : mc().screen instanceof AtelierScreen s && s.doc().id.equals(id);
    }

    /** Premier refus structuré du serveur de jeu reçu après le repère, ou {@code null}. */
    static ServerReplies.Command refusal(long mark) {
        for (ServerReplies.Command result : ServerReplies.commandsSince(mark)) {
            if (!result.ok()) {
                return result;
            }
        }
        return null;
    }

    /** Passe par l'assistant « Nouveau modèle » de l'éditeur : mêmes contrôles, mêmes refus. */
    static McpResult create(JsonObject args) {
        Screen from = mc().screen;
        if (!(from instanceof AtelierScreen) && !(from instanceof AtelierListScreen)) {
            throw fail("Open the Atelier first: call atelier_open without id.");
        }
        int texture = integer(args, "texture", 64);
        int size = -1;
        for (int i = 0; i < AtelierNewScreen.SIZES.length; i++) {
            if (AtelierNewScreen.SIZES[i] == texture) {
                size = i;
            }
        }
        if (size < 0) {
            throw fail("texture must be one of 16, 32, 64, 128, 256, 512.");
        }
        AtelierNewScreen wizard = new AtelierNewScreen(from instanceof AtelierScreen s ? s.doc().id : "");
        mc().setScreen(wizard);
        wizard.type(args.get("id").getAsString(), false);
        wizard.type(string(args, "name", ""), true);
        press(wizard, "start." + string(args, "template", "empty"));
        press(wizard, "size." + size);
        if (!flag(args, "fill", true)) {
            press(wizard, "fill");
        }
        String problem = wizard.problem();
        if (problem.isEmpty()) {
            wizard.create();
        }
        if (!(mc().screen instanceof AtelierScreen made)) {
            String failure = wizard.failure();
            mc().setScreen(from);
            throw fail("Model not created: " + (problem.isEmpty() ? readable(failure) : readable("arcadia_dungeon.atelier.new.", problem, args.get("id").getAsString())) + ".");
        }
        return McpResult.json(AtelierTools.tree(made));
    }

    static void press(AtelierNewScreen wizard, String what) {
        int[] r = wizard.rect(what);
        wizard.mouseClicked(r[0] + r[2] / 2.0, r[1] + r[3] / 2.0, 0);
    }

    static McpResult publish(JsonObject args) {
        boolean clip = string(args, "target", "model").equals("clip");
        boolean force = flag(args, "missing_bones_ok", false);
        long mark = ServerReplies.mark();
        ModelResult before = client(ModelClient::lastResult);
        client(() -> {
            AtelierScreen screen = atelier();
            if (ModelClient.sending() || screen.publishing()) {
                throw fail("A publication is still being sent; call again in a moment.");
            }
            if (clip) {
                screen.tab(2);
                screen.anim().publish();
            } else {
                List<String> missing = new ArrayList<>();
                for (String required : ModelLibrary.requiredBones(screen.doc().id)) {
                    if (screen.doc().model().bone(required) == null) {
                        missing.add(required);
                    }
                }
                if (!missing.isEmpty() && !force) {
                    throw fail("Bones required by the coded animations of '" + screen.doc().id + "' are missing: "
                            + missing + ". Add them, or call again with missing_bones_ok=true.");
                }
                screen.publish();
                if (!missing.isEmpty() && !ModelClient.sending() && !screen.publishing()) {
                    // Second appel : la confirmation que l'éditeur demande quand des os requis manquent.
                    screen.publish();
                }
            }
            if (!ModelClient.sending() && !screen.publishing()) {
                throw fail("Not published, the editor refused: " + screen.status());
            }
            return 0;
        });
        // L'envoi est découpé en paquets et le verdict du serveur arrive ensuite.
        boolean answered = McpKit.await(15_000, mark, () -> ModelClient.lastResult() != before && !ModelClient.sending());
        ModelResult result = client(ModelClient::lastResult);
        if (!answered || result == null) {
            throw fail("No answer from the game server within 15 s; read game_state for the editor status.");
        }
        if (!result.ok()) {
            throw fail("The game server refused the publication: " + readable(result.problem()));
        }
        McpKit.pause(100);
        return client(() -> {
            AtelierScreen screen = atelier();
            JsonObject out = new JsonObject();
            out.addProperty("status", screen.status());
            out.addProperty("unsaved_changes", screen.doc().dirty);
            out.addProperty("published", ModelLibrary.overridden(screen.doc().id));
            return McpResult.json(out);
        });
    }
}
