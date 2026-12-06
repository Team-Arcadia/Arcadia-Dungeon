package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.ServerReplies;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.core.mcp.McpToolException;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Function;

/**
 * Aides communes aux outils. Un outil s'exécute sur un thread du serveur HTTP : tout accès au jeu passe par
 * {@link #client} (file du thread client, délai borné) ; entre deux accès il peut patienter sans gêner le jeu.
 */
final class McpKit {

    /** Délai d'attente d'une action sur le thread client. */
    static final long TIMEOUT_MS = 10_000;
    /** Identifiant de modèle, d'os ou de cube : {@code [a-z0-9_]}. */
    static final String NAME = "[a-z0-9_]{1,48}";

    private McpKit() {}

    static Minecraft mc() {
        return Minecraft.getInstance();
    }

    static <T> T client(Callable<T> task) {
        return McpClient.queue().call(task, TIMEOUT_MS);
    }

    /** Outil dont tout le travail se fait sur le thread client. */
    static McpTool tool(String name, String description, McpSchema schema, boolean readOnly,
                        Function<JsonObject, McpResult> onClient) {
        return new McpTool(name, description, schema.build(), readOnly, args -> client(() -> onClient.apply(args)));
    }

    /** Refus codé ({@code code|arg}) rendu lisible : le texte dans la langue du jeu, suivi du code entre parenthèses. */
    static String readable(String problem) {
        if (problem == null || problem.isEmpty()) {
            return "";
        }
        String text = com.arcadia.dungeon.model.Problems.text(problem);
        return text.equals(problem) ? problem : text + " (" + problem + ")";
    }

    /** Clé de langue {@code prefix + code} rendue lisible, suivie du code ; le code seul si la clé n'existe pas. */
    static String readable(String prefix, String code, Object... args) {
        String key = prefix + code;
        return net.minecraft.client.resources.language.I18n.exists(key)
                ? net.minecraft.client.resources.language.I18n.get(key, args) + " (" + code + ")" : code;
    }

    static McpToolException fail(String message) {
        return new McpToolException(message);
    }

    static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw fail("interrupted");
        }
    }

    /** Attend qu'une condition lue sur le thread client devienne vraie ; faux si le délai passe. */
    static boolean await(long timeoutMs, Callable<Boolean> condition) {
        long end = System.currentTimeMillis() + timeoutMs;
        while (true) {
            if (client(condition)) {
                return true;
            }
            if (System.currentTimeMillis() >= end) {
                return false;
            }
            pause(50);
        }
    }

    /**
     * Comme {@link #await}, pour un paquet d'éditeur : si le serveur de jeu dit qu'il a ignoré un message
     * ({@code GuardNotice} reçu après le repère {@code mark} de {@link ServerReplies#mark}), l'attente s'arrête sur
     * une erreur qui en donne la raison au lieu de courir jusqu'au délai.
     */
    static boolean await(long timeoutMs, long mark, Callable<Boolean> condition) {
        long end = System.currentTimeMillis() + timeoutMs;
        while (true) {
            if (client(condition)) {
                return true;
            }
            List<ServerReplies.Guard> guards = ServerReplies.guardsSince(mark);
            if (!guards.isEmpty()) {
                throw fail(guardText(guards.get(guards.size() - 1)));
            }
            if (System.currentTimeMillis() >= end) {
                return false;
            }
            pause(50);
        }
    }

    /** Erreur d'outil pour un message d'éditeur ignoré par le serveur de jeu. */
    static String guardText(ServerReplies.Guard guard) {
        String why = switch (guard.code()) {
            case "too_soon" -> "it came too soon after the previous one; wait a second and call again";
            case "denied" -> "the player lacks the permission for it";
            case "too_big" -> "it is larger than the server accepts";
            case "invalid" -> "its content is not valid";
            default -> "reason '" + guard.code() + "'";
        };
        return "The game server ignored the editor message '" + guard.channel() + "' (guard notice code="
                + guard.code() + "): " + why + ". Nothing was changed by that message.";
    }

    static JsonObject json(ServerReplies.Guard guard) {
        JsonObject out = new JsonObject();
        out.addProperty("seq", guard.seq());
        out.addProperty("channel", guard.channel());
        out.addProperty("code", guard.code());
        out.addProperty("text", guard.text());
        return out;
    }

    static JsonObject json(ServerReplies.Command command) {
        JsonObject out = new JsonObject();
        out.addProperty("ok", command.ok());
        out.addProperty("code", command.code());
        out.add("args", array(command.args()));
        out.addProperty("text", command.text());
        return out;
    }

    /** Attend que {@code count} images soient rendues (au plus 1,5 s) : ce qui vient de changer est à l'écran. */
    static void frames(int count) {
        int start = McpClient.frames();
        long end = System.currentTimeMillis() + 1500;
        while (McpClient.frames() - start < count && System.currentTimeMillis() < end) {
            pause(10);
        }
    }

    // ---------------------------------------------------------------- Atelier

    /** L'éditeur ouvert (thread client) ; échec expliqué s'il ne l'est pas. */
    static AtelierScreen atelier() {
        if (mc().screen instanceof AtelierScreen screen) {
            return screen;
        }
        throw fail("The Atelier editor is not open. Call atelier_open (then atelier_new to create a model) first.");
    }

    static AtelierDoc.Sel sel(AtelierDoc doc, JsonObject args) {
        String bone = args.get("bone").getAsString();
        var found = doc.model().bone(bone);
        if (found == null) {
            throw fail("Unknown bone '" + bone + "'. Read atelier_tree for the bone names.");
        }
        int cube = integer(args, "cube", -1);
        if (cube >= found.cubes().size()) {
            throw fail("Bone '" + bone + "' has " + found.cubes().size() + " cubes; index " + cube + " is out of range.");
        }
        return new AtelierDoc.Sel(bone, cube);
    }

    // ---------------------------------------------------------------- arguments, JSON

    static String string(JsonObject args, String key, String fallback) {
        return args.has(key) ? args.get(key).getAsString() : fallback;
    }

    static int integer(JsonObject args, String key, int fallback) {
        return args.has(key) ? args.get(key).getAsInt() : fallback;
    }

    static double number(JsonObject args, String key, double fallback) {
        return args.has(key) ? args.get(key).getAsDouble() : fallback;
    }

    static boolean flag(JsonObject args, String key, boolean fallback) {
        return args.has(key) ? args.get(key).getAsBoolean() : fallback;
    }

    static Vec3 vec(JsonObject args, String key, Vec3 fallback) {
        if (!args.has(key)) {
            return fallback;
        }
        JsonArray a = args.getAsJsonArray(key);
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    /** Angles en degrés : toute valeur est ramenée dans (-180, 180] au lieu d'être refusée. */
    static Vec3 angles(JsonObject args, String key, Vec3 fallback) {
        return args.has(key) ? vec(args, key, fallback).wrapped() : fallback;
    }

    static JsonArray array(Vec3 v) {
        JsonArray out = new JsonArray();
        out.add(round(v.x()));
        out.add(round(v.y()));
        out.add(round(v.z()));
        return out;
    }

    static JsonArray array(List<String> values) {
        JsonArray out = new JsonArray();
        values.forEach(out::add);
        return out;
    }

    static double round(double value) {
        return Math.round(value * 1000) / 1000.0;
    }

    static McpResult ok(String key, Object value) {
        JsonObject out = new JsonObject();
        out.addProperty("ok", true);
        out.addProperty(key, String.valueOf(value));
        return McpResult.json(out);
    }
}
