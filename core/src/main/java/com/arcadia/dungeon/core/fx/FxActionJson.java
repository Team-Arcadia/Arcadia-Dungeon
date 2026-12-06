package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Lecture, vérification et écriture d'une {@link FxAction} ({@code schema_version} 1). Toutes les bornes sont
 * vérifiées à la lecture : le serveur relit tout ce qu'un client publie, le client relit ce qu'il reçoit. Champs
 * inconnus refusés. Sans état : peut tourner hors du thread serveur.
 */
public final class FxActionJson {

    private FxActionJson() {}

    public static FxAction parse(byte[] utf8) {
        if (utf8 == null || utf8.length == 0 || utf8.length > FxEffectLimits.MAX_JSON_BYTES) {
            throw new DataException(Problem.of("fx_size", FxEffectLimits.MAX_JSON_BYTES / 1024));
        }
        try {
            return JsonFields.document(new String(utf8, StandardCharsets.UTF_8), FxAction.SCHEMA_VERSION,
                    FxActionJson::read);
        } catch (StackOverflowError e) {
            throw new DataException(Problem.of("json_unreadable_root"));
        }
    }

    /** Refus d'une action, ou chaîne vide. */
    public static String check(byte[] utf8) {
        try {
            parse(utf8);
            return "";
        } catch (DataException e) {
            return e.getMessage() == null ? Problem.of("fx_invalid") : e.getMessage();
        }
    }

    /** Effets en données nommés par l'action (effets et annonces), sans doublon, dans l'ordre. */
    public static Set<String> effects(FxAction action) {
        Set<String> out = new LinkedHashSet<>();
        for (FxAction.Cue cue : action.effects()) {
            out.add(cue.fx());
        }
        for (FxAction.Cue cue : action.announces()) {
            out.add(cue.fx());
        }
        return out;
    }

    // ---------------------------------------------------------------- lecture

    private static FxAction read(JsonFields f) {
        String label = f.has("label") ? f.string("label") : "";
        if (label.length() > FxEffectLimits.MAX_LABEL) {
            throw f.error("label", Problem.of("fx_action_text", FxEffectLimits.MAX_LABEL));
        }
        int length = f.integer("length");
        if (length < 1 || length > FxAction.MAX_LENGTH) {
            throw f.error("length", Problem.of("fx_action_bounds", "length", 1, FxAction.MAX_LENGTH));
        }
        List<FxAction.Hit> hits = list(f, "hits", FxAction.MAX_HITS, g -> hit(g, length));
        List<FxAction.Anim> anims = list(f, "anims", FxAction.MAX_CUES, g -> anim(g, length));
        List<FxAction.Cue> effects = list(f, "effects", FxAction.MAX_CUES, g -> cue(g, length, hits.size()));
        List<FxAction.Sound> sounds = list(f, "sounds", FxAction.MAX_CUES, g -> sound(g, length));
        List<FxAction.Cue> announces = list(f, "announces", FxAction.MAX_CUES, g -> cue(g, length, hits.size()));
        List<FxAction.Bind> binds = list(f, "binds", FxAction.MAX_BINDS, FxActionJson::bind);
        Set<String> hooks = new HashSet<>();
        for (FxAction.Bind bind : binds) {
            if (!hooks.add(bind.hook())) {
                throw f.error("binds", Problem.of("fx_action_hook_twice", bind.hook()));
            }
        }
        return new FxAction(label, length, anims, effects, sounds, announces, hits, binds);
    }

    private static <T> List<T> list(JsonFields f, String name, int max, java.util.function.Function<JsonFields, T> r) {
        if (!f.has(name)) {
            return List.of();
        }
        List<T> out = f.objects(name, r);
        if (out.size() > max) {
            throw f.error(name, Problem.of("fx_action_many", name, max));
        }
        return out;
    }

    private static int tick(JsonFields f, int length) {
        int t = f.integer("t");
        if (t < 0 || t >= length) {
            throw f.error("t", Problem.of("fx_action_bounds", "t", 0, length - 1));
        }
        return t;
    }

    private static float bounded(JsonFields f, String name, float fallback, float min, float max) {
        if (!f.has(name)) {
            return fallback;
        }
        double v = f.number(name);
        if (!(v >= min && v <= max)) {
            throw f.error(name, Problem.of("fx_action_bounds", name, min, max));
        }
        return (float) v;
    }

    private static FxAction.Anim anim(JsonFields f, int length) {
        int t = tick(f, length);
        String state = f.string("state");
        if (state.length() > FxAction.MAX_STATE || !FxAction.word(state, false)) {
            throw f.error("state", Problem.of("fx_action_state", FxAction.MAX_STATE));
        }
        return new FxAction.Anim(t, state);
    }

    private static FxAction.Cue cue(JsonFields f, int length, int hits) {
        int t = tick(f, length);
        String fx = f.string("fx");
        if (!FxEffectLimits.validId(fx)) {
            throw f.error("fx", Problem.of("fx_id", FxEffectLimits.MAX_ID));
        }
        String at = f.has("at") ? f.string("at") : FxAction.AT_CASTER;
        if (!FxAction.ATS.contains(at)) {
            throw f.error("at", Problem.of("fx_action_at", String.join(", ", FxAction.ATS)));
        }
        int hit = f.has("hit") ? f.integer("hit") : -1;
        if (hit < -1 || hit >= hits || at.equals(FxAction.AT_HIT) && hit < 0) {
            throw f.error("hit", Problem.of("fx_action_hit", hits));
        }
        return new FxAction.Cue(t, fx, at, hit);
    }

    private static FxAction.Sound sound(JsonFields f, int length) {
        int t = tick(f, length);
        String id = f.string("sound");
        if (!FxEffectLimits.sound(id)) {
            throw f.error("sound", Problem.of("fx_action_sound", id.length() > 40 ? id.substring(0, 40) : id));
        }
        return new FxAction.Sound(t, id, bounded(f, "volume", 1, 0, 2), bounded(f, "pitch", 1, 0.5f, 2));
    }

    private static FxAction.Hit hit(JsonFields f, int length) {
        int t = tick(f, length);
        FxAction.Form form = FxAction.Form.of(f.string("form"));
        if (form == null) {
            throw f.error("form", Problem.of("fx_action_form"));
        }
        float range = bounded(f, "range", 3, 0.5f, FxAction.MAX_RANGE);
        float width = bounded(f, "width", 1, 0.25f, FxAction.MAX_WIDTH);
        float angle = bounded(f, "angle", 60, FxAction.MIN_ANGLE, FxAction.MAX_ANGLE);
        float offset = bounded(f, "offset", 0, 0, FxAction.MAX_OFFSET);
        float amount = bounded(f, "amount", 4, 0, FxAction.MAX_AMOUNT);
        String scale = f.has("scale") ? f.string("scale") : "flat";
        if (!scale.equals("flat") && !scale.equals("attack")) {
            throw f.error("scale", Problem.of("fx_action_scale"));
        }
        float knock = bounded(f, "knock", 0, 0, FxAction.MAX_KNOCK);
        float speed = bounded(f, "speed", 1, FxAction.MIN_SPEED, FxAction.MAX_SPEED);
        float yaw = bounded(f, "yaw", 0, -FxAction.MAX_YAW, FxAction.MAX_YAW);
        boolean bothWays = f.has("both_ways") && f.bool("both_ways");
        FxAction.Hit hit = new FxAction.Hit(t, form, range, width, angle, offset, amount, scale.equals("attack"), knock,
                speed, yaw, bothWays);
        if (hit.flight() > FxAction.MAX_FLIGHT) {
            throw f.error("speed", Problem.of("fx_action_flight", FxAction.MAX_FLIGHT));
        }
        return hit;
    }

    private static FxAction.Bind bind(JsonFields f) {
        String hook = f.string("hook");
        if (!FxAction.validHook(hook)) {
            throw f.error("hook", Problem.of("fx_action_hook", hook.length() > 40 ? hook.substring(0, 40) : hook));
        }
        String mode = f.has("mode") ? f.string("mode") : "add";
        if (!mode.equals("add") && !mode.equals("replace")) {
            throw f.error("mode", Problem.of("fx_action_mode"));
        }
        return new FxAction.Bind(hook, mode.equals("replace"));
    }

    // ---------------------------------------------------------------- écriture

    public static byte[] write(FxAction a) {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", FxAction.SCHEMA_VERSION);
        if (!a.label().isEmpty()) {
            root.addProperty("label", a.label());
        }
        root.addProperty("length", a.length());
        JsonArray anims = new JsonArray();
        for (FxAction.Anim anim : a.anims()) {
            JsonObject o = new JsonObject();
            o.addProperty("t", anim.t());
            o.addProperty("state", anim.state());
            anims.add(o);
        }
        put(root, "anims", anims);
        put(root, "effects", cues(a.effects()));
        JsonArray sounds = new JsonArray();
        for (FxAction.Sound s : a.sounds()) {
            JsonObject o = new JsonObject();
            o.addProperty("t", s.t());
            o.addProperty("sound", s.sound());
            o.addProperty("volume", s.volume());
            o.addProperty("pitch", s.pitch());
            sounds.add(o);
        }
        put(root, "sounds", sounds);
        put(root, "announces", cues(a.announces()));
        JsonArray hits = new JsonArray();
        for (FxAction.Hit h : a.hits()) {
            JsonObject o = new JsonObject();
            o.addProperty("t", h.t());
            o.addProperty("form", h.form().json());
            o.addProperty("range", h.range());
            o.addProperty("width", h.width());
            o.addProperty("angle", h.angle());
            o.addProperty("offset", h.offset());
            o.addProperty("amount", h.amount());
            o.addProperty("scale", h.scaled() ? "attack" : "flat");
            o.addProperty("knock", h.knock());
            o.addProperty("speed", h.speed());
            if (h.yaw() != 0) {
                o.addProperty("yaw", h.yaw());
            }
            if (h.bothWays()) {
                o.addProperty("both_ways", true);
            }
            hits.add(o);
        }
        put(root, "hits", hits);
        JsonArray binds = new JsonArray();
        for (FxAction.Bind b : a.binds()) {
            JsonObject o = new JsonObject();
            o.addProperty("hook", b.hook());
            o.addProperty("mode", b.replace() ? "replace" : "add");
            binds.add(o);
        }
        put(root, "binds", binds);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private static JsonArray cues(List<FxAction.Cue> cues) {
        JsonArray out = new JsonArray();
        for (FxAction.Cue c : cues) {
            JsonObject o = new JsonObject();
            o.addProperty("t", c.t());
            o.addProperty("fx", c.fx());
            o.addProperty("at", c.at());
            if (c.hit() >= 0) {
                o.addProperty("hit", c.hit());
            }
            out.add(o);
        }
        return out;
    }

    private static void put(JsonObject root, String name, JsonArray array) {
        if (!array.isEmpty()) {
            root.add(name, array);
        }
    }

    /** Hooks liés par une liste d'actions (pour les tests et l'index du serveur). */
    public static List<String> hooks(FxAction action) {
        List<String> out = new ArrayList<>();
        for (FxAction.Bind b : action.binds()) {
            out.add(b.hook());
        }
        return out;
    }
}
