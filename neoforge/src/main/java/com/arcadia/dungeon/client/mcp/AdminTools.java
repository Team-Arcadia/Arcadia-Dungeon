package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.ServerReplies;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.net.ArchiveAction;
import com.arcadia.dungeon.net.ArchiveState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.client;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.mc;

/**
 * Sections Export et Historique du menu d'administration, par leur propre paquet ({@link ArchiveAction}) : page de
 * l'historique d'administration (modèles, allures de personnages, contenu), annulation d'une entrée, import d'un
 * pack de données. Le serveur de jeu juge permission et fréquence ; son refus revient en erreur d'outil.
 */
final class AdminTools {

    private static final String[] ANSWERS = {"none", "done", "started", "refused", "limited", "busy", "failed"};

    private AdminTools() {}

    static List<McpTool> all() {
        return List.of(
                new McpTool("admin_history", "Admin only. The server's admin history (every change made through the"
                        + " hub, the Atelier and the model commands: models, character looks of kind 'npc',"
                        + " enemies, dungeons, loot…), newest first, " + ArchiveState.PER_PAGE + " entries per page."
                        + " 'list' reads a page, optionally filtered by kind and author; 'undo' reverts one entry"
                        + " by id (destructive: it changes the live content again; refused without confirm=true"
                        + " and for entries marked undoable=false).", McpSchema.object()
                        .req("op", McpSchema.choice("Operation.", "list", "undo"))
                        .opt("page", McpSchema.integer("list: page, 0 is the newest.", 0, ArchiveAction.MAX_PAGE))
                        .opt("kind", McpSchema.pattern("list: only this kind (see 'kinds' in the answer).", 32,
                                "[a-z0-9_]{1,32}"))
                        .opt("author", McpSchema.string("list: only this author (player name).", 64))
                        .opt("entry", McpSchema.integer("undo: entry id from 'list'.", 0, Long.MAX_VALUE / 2))
                        .opt("confirm", McpSchema.bool("undo: must be true.")).build(), false, true,
                        AdminTools::history),
                new McpTool("content_import", "Admin only. Without 'name': lists the datapacks the game server can"
                        + " import (packs written by content_export: folders of the world's datapacks and zip"
                        + " files of its exports). With 'name' and confirm=true:"
                        + " imports that pack (destructive: its enemies, dungeons, loot, models and character"
                        + " looks replace the world's, each change undoable through admin_history). The import runs"
                        + " in the background: the answer is 'started'; read admin_history afterwards.",
                        McpSchema.object()
                                .opt("name", McpSchema.pattern("Pack name from the list.", 48,
                                        "[A-Za-z0-9_-]{1,48}"))
                                .opt("confirm", McpSchema.bool("Required with 'name'.")).build(), false, true,
                        AdminTools::importPack));
    }

    /**
     * Un échange à la fois avec l'historique d'administration : deux appels concurrents liraient chacun la réponse
     * de l'autre (l'état reçu ne porte pas de numéro de demande).
     */
    private static final Object EXCHANGES = new Object();

    private static ArchiveState exchange(ArchiveAction action) {
        synchronized (EXCHANGES) {
            return exchangeAlone(action);
        }
    }

    private static ArchiveState exchangeAlone(ArchiveAction action) {
        long mark = ServerReplies.mark();
        ArchiveState before = client(() -> {
            if (mc().player == null || mc().player.connection == null) {
                throw fail("The player is not in a world.");
            }
            ArchiveState known = ClientState.INSTANCE.archive();
            PacketDistributor.sendToServer(action);
            return known;
        });
        if (!McpKit.await(4000, mark, () -> ClientState.INSTANCE.archive() != before)) {
            throw fail("The game server did not answer: the player lacks the admin permission, or the request was"
                    + " rate limited (retry in a second).");
        }
        ArchiveState state = client(() -> ClientState.INSTANCE.archive());
        if (state.answer() == ArchiveState.REFUSED || state.answer() == ArchiveState.LIMITED
                || state.answer() == ArchiveState.FAILED || state.answer() == ArchiveState.BUSY) {
            throw fail("The game server refused (" + answer(state) + "): " + state.message());
        }
        return state;
    }

    private static String answer(ArchiveState state) {
        return state.answer() >= 0 && state.answer() < ANSWERS.length ? ANSWERS[state.answer()]
                : String.valueOf(state.answer());
    }

    private static McpResult history(JsonObject args) {
        if (args.get("op").getAsString().equals("undo")) {
            if (!args.has("entry")) {
                throw fail("'entry' is required for op 'undo'.");
            }
            if (!McpKit.flag(args, "confirm", false)) {
                throw fail("Undoing an admin history entry changes the live content: call again with confirm=true.");
            }
            return McpResult.json(json(exchange(new ArchiveAction(ArchiveAction.UNDO, "", "", 0, "", "", 0,
                    args.get("entry").getAsLong()))));
        }
        return McpResult.json(json(exchange(new ArchiveAction(ArchiveAction.PAGE, "", "", 0,
                McpKit.string(args, "kind", ""), McpKit.string(args, "author", ""), McpKit.integer(args, "page", 0),
                0))));
    }

    private static McpResult importPack(JsonObject args) {
        if (!args.has("name")) {
            JsonObject out = json(exchange(new ArchiveAction(ArchiveAction.STATE, "", "", 0, "", "", 0, 0)));
            out.remove("entries");
            return McpResult.json(out);
        }
        if (!McpKit.flag(args, "confirm", false)) {
            throw fail("Importing a pack replaces world content: call again with confirm=true.");
        }
        JsonObject out = json(exchange(new ArchiveAction(ArchiveAction.IMPORT, args.get("name").getAsString(), "",
                0, "", "", 0, 0)));
        out.remove("entries");
        return McpResult.json(out);
    }

    private static JsonObject json(ArchiveState state) {
        JsonObject out = new JsonObject();
        out.addProperty("answer", answer(state));
        out.addProperty("message", state.message());
        out.addProperty("busy", state.busy());
        out.add("packs", McpKit.array(state.packs()));
        out.addProperty("page", state.page());
        out.addProperty("pages", state.pages());
        out.addProperty("total", state.total());
        out.add("kinds", McpKit.array(state.kinds()));
        out.add("authors", McpKit.array(state.authors()));
        out.addProperty("kind", state.kind());
        out.addProperty("author", state.author());
        JsonArray rows = new JsonArray();
        for (ArchiveState.Row row : state.rows()) {
            JsonObject r = new JsonObject();
            r.addProperty("id", row.id());
            r.addProperty("time", row.time());
            r.addProperty("author", row.author());
            r.addProperty("kind", row.kind());
            r.addProperty("target", row.target());
            r.addProperty("action", row.action());
            r.addProperty("before", row.before());
            r.addProperty("after", row.after());
            r.addProperty("undoable", row.undoable());
            rows.add(r);
        }
        out.add("entries", rows);
        return out;
    }
}
