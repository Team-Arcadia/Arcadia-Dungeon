package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.ServerReplies;
import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.model.ModelClient;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.net.ModelHistoryAsk;
import com.arcadia.dungeon.net.ModelHistoryList;
import com.arcadia.dungeon.net.ModelResult;
import com.google.gson.JsonObject;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.client;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.readable;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.mc;

/**
 * Outils de l'Atelier sur l'historique des versions d'un modèle publié : liste et restauration.
 */
final class AtelierHistoryTools {

    private AtelierHistoryTools() {}

    // ---------------------------------------------------------------- historique

    /** Heure du dernier message d'historique envoyé par un outil. */
    static volatile long historyAskedAt;

    /**
     * Le serveur de jeu ignore sans réponse un message d'historique trop proche du précédent (10 ticks) : l'outil
     * attend ici, sur son propre fil, que l'écart soit passé.
     */
    static void paceHistory() {
        long wait = historyAskedAt + 800 - System.currentTimeMillis();
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        historyAskedAt = System.currentTimeMillis();
    }

    static McpResult history(JsonObject args) {
        paceHistory();
        long mark = ServerReplies.mark();
        String id = client(() -> {
            String open = atelier().doc().id;
            AtelierClient.forgetHistory();
            PacketDistributor.sendToServer(new ModelHistoryAsk(open, ""));
            return open;
        });
        boolean answered = McpKit.await(4000, mark, () -> {
            ModelHistoryList list = AtelierClient.history();
            return list != null && list.id().equals(id);
        });
        if (!answered) {
            throw fail("The game server did not answer: the player lacks the models permission, or the request was"
                    + " rate limited (retry in a second).");
        }
        return client(() -> {
            JsonObject out = new JsonObject();
            out.addProperty("id", id);
            out.add("versions", McpKit.array(AtelierClient.history().stamps()));
            out.addProperty("published", ModelLibrary.overridden(id));
            AtelierClient.forgetHistory();
            return McpResult.json(out);
        });
    }

    static McpResult restore(JsonObject args) {
        String version = args.get("version").getAsString();
        client(() -> {
            if (atelier().doc().dirty && !flag(args, "discard_changes", false)) {
                throw fail("The open model has unpublished changes that the restoration would replace. Publish"
                        + " them, or call again with discard_changes=true.");
            }
            return 0;
        });
        paceHistory();
        long mark = ServerReplies.mark();
        ModelResult before = client(ModelClient::lastResult);
        client(() -> {
            AtelierScreen screen = atelier();
            if (screen.doc().dirty && !flag(args, "discard_changes", false)) {
                throw fail("The open model has unpublished changes that the restoration would replace. Publish"
                        + " them, or call again with discard_changes=true.");
            }
            if (ModelClient.sending()) {
                throw fail("A publication is still being sent; call again in a moment.");
            }
            screen.restoreVersion(version);
            return 0;
        });
        if (!McpKit.await(8000, mark, () -> ModelClient.lastResult() != before)) {
            throw fail("No answer from the game server within 8 s (it ignores history requests sent less than"
                    + " half a second apart, or by a player who may not edit models). Read atelier_history again"
                    + " before retrying.");
        }
        ModelResult result = client(ModelClient::lastResult);
        if (!result.ok()) {
            throw fail("The game server refused the restoration: " + readable(result.problem()));
        }
        // La version restaurée arrive ensuite par la synchronisation : l'éditeur se recharge dessus.
        boolean reloaded = McpKit.await(8000, () -> mc().screen instanceof AtelierScreen s && !s.doc().dirty
                && ModelLibrary.fingerprint(s.doc().id) == result.current() && s.doc().base == result.current());
        return client(() -> {
            JsonObject out = AtelierTools.tree(atelier());
            out.addProperty("restored", version);
            out.addProperty("reloaded", reloaded);
            return McpResult.json(out);
        });
    }
}
