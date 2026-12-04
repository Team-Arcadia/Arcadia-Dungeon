package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Lecture stricte d'un effet en données ({@code schema_version} {@value FxEffectLimits#SCHEMA_VERSION}) : champs
 * typés, inconnus refusés, toutes les bornes vérifiées, puis le budget ({@link FxEffectLimits#budget}). Toute erreur
 * est une {@link DataException} au message codé ({@code chemin : code|args}). Écriture : {@link FxEffectWriter}.
 * Format détaillé : {@code docs/EFFETS.md}.
 */
public final class FxEffectJson {

    private FxEffectJson() {}

    public static FxEffect parse(byte[] utf8) {
        if (utf8 == null || utf8.length == 0 || utf8.length > FxEffectLimits.MAX_JSON_BYTES) {
            throw new DataException(Problem.of("fx_size", FxEffectLimits.MAX_JSON_BYTES / 1024));
        }
        return parse(new String(utf8, StandardCharsets.UTF_8));
    }

    /** Lit, borne et vérifie le budget. */
    public static FxEffect parse(String text) {
        FxEffect effect;
        try {
            effect = JsonFields.document(text, FxEffectLimits.SCHEMA_VERSION, FxEffectJson::effect);
        } catch (StackOverflowError e) {
            throw new DataException(Problem.of("json_unreadable_root"));
        }
        String budget = FxEffectLimits.budget(effect);
        if (!budget.isEmpty()) {
            throw new DataException(budget);
        }
        return effect;
    }

    /** Refus d'un JSON d'effet, ou chaîne vide s'il est bon. Sans état : peut tourner hors du thread serveur. */
    public static String check(byte[] utf8) {
        try {
            parse(utf8);
            return "";
        } catch (DataException e) {
            return e.getMessage() == null ? Problem.of("fx_invalid") : e.getMessage();
        }
    }

    private static FxEffect effect(JsonFields f) {
        String label = f.has("label") ? ModelLimits.cleanLabel(f.string("label")) : "";
        int length = bounded(f, "length", -1, 1, FxEffectLimits.MAX_TICKS);
        boolean loop = f.has("loop") && f.bool("loop");
        int life = loop ? bounded(f, "life", length, length, FxEffectLimits.MAX_TICKS) : length;
        if (!loop && f.has("life")) {
            throw f.error("life", Problem.of("fx_life_without_loop"));
        }
        int seed = f.has("seed") ? f.integer("seed") : 0;
        boolean caster = false;
        if (f.has("color")) {
            String mode = f.string("color");
            if (!mode.equals("fixed") && !mode.equals("caster")) {
                throw f.error("color", Problem.of("fx_choice", mode, "fixed, caster"));
            }
            caster = mode.equals("caster");
        }
        List<byte[]> motifs = new ArrayList<>();
        if (f.has("motifs")) {
            List<String> encoded = f.strings("motifs");
            if (encoded.size() > FxEffectLimits.MAX_MOTIFS) {
                throw f.error("motifs", Problem.of("fx_motifs_many", FxEffectLimits.MAX_MOTIFS));
            }
            for (int i = 0; i < encoded.size(); i++) {
                motifs.add(motif(f, i, encoded.get(i)));
            }
        }
        boolean fitTime = f.has("fit_time") && f.bool("fit_time");
        int motifCount = motifs.size();
        List<FxLayer> layers = f.objects("layers", l -> layer(l, length, motifCount));
        if (layers.isEmpty() || layers.size() > FxEffectLimits.MAX_LAYERS) {
            throw f.error("layers", Problem.of("fx_layers_count", FxEffectLimits.MAX_LAYERS));
        }
        return new FxEffect(label, length, loop, life, seed, caster, motifs, layers, fitTime);
    }

    private static byte[] motif(JsonFields f, int index, String base64) {
        byte[] png;
        try {
            png = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw f.error("motifs[" + index + "]", Problem.of("fx_motif_base64"));
        }
        if (png.length > FxEffectLimits.MAX_MOTIF_BYTES) {
            throw f.error("motifs[" + index + "]", Problem.of("fx_motif_bytes", FxEffectLimits.MAX_MOTIF_BYTES / 1024));
        }
        int[] size = ModelLimits.pngSize(png);
        if (size == null || size[0] != size[1] || size[0] < FxEffectLimits.MIN_MOTIF_SIDE
                || size[0] > FxEffectLimits.MAX_MOTIF_SIDE || Integer.bitCount(size[0]) != 1
                || !ModelLimits.pngSound(png)) {
            throw f.error("motifs[" + index + "]", Problem.of("fx_motif_png", FxEffectLimits.MIN_MOTIF_SIDE,
                    FxEffectLimits.MAX_MOTIF_SIDE));
        }
        return png;
    }

    private static FxLayer layer(JsonFields f, int length, int motifs) {
        String typeName = f.string("type");
        FxLayerType type = FxLayerType.of(typeName);
        if (type == null) {
            throw f.error("type", Problem.of("fx_choice", typeName, String.join(", ", FxLayerType.names())));
        }
        String name = f.has("name") ? ModelLimits.cleanLabel(f.string("name")) : "";
        int start = bounded(f, "start", 0, 0, length - 1);
        int end = bounded(f, "end", length, start + 1, length);
        int repeat = bounded(f, "repeat", 1, 1, FxEffectLimits.MAX_REPEAT);
        int every = repeat > 1 ? bounded(f, "every", -1, 1, length) : bounded(f, "every", 0, 0, length);
        if (start + (repeat - 1) * every >= length) {
            throw f.error("repeat", Problem.of("fx_repeat_outside", length));
        }
        int seed = f.has("seed") ? f.integer("seed") : 0;
        FxLayer.Plane plane = f.has("plane") ? choice(f, "plane", FxLayer.Plane.values()) : FxLayer.Plane.GROUND;
        FxLayer.Tint tint = f.has("tint") ? choice(f, "tint", FxLayer.Tint.values()) : FxLayer.Tint.INHERIT;
        FxParams params = params(f, type, motifs);
        FxTrack[] tracks = new FxTrack[FxProp.COUNT];
        FxColorTrack[] color = new FxColorTrack[1];
        if (f.has("keys")) {
            int span = end - start;
            f.object("keys", k -> {
                for (FxProp prop : FxProp.values()) {
                    if (k.has(prop.json())) {
                        tracks[prop.ordinal()] = FxTracksJson.track(k, prop, span);
                    }
                }
                if (k.has("color")) {
                    color[0] = FxTracksJson.colors(k, span);
                }
                return null;
            });
        }
        FxEmitter emitter = null;
        if (f.has("emitter")) {
            if (type != FxLayerType.PARTICLES) {
                throw f.error("emitter", Problem.of("fx_layer_field", "emitter", type.json()));
            }
            emitter = f.object("emitter", FxEmitter::read);
        }
        FxImage image = null;
        if (f.has("image")) {
            if (type != FxLayerType.PARTICLES && type != FxLayerType.IMAGE && type != FxLayerType.SHAPE) {
                throw f.error("image", Problem.of("fx_layer_field", "image", type.json()));
            }
            image = f.object("image", i -> FxImage.read(i, motifs));
        }
        FxPath path = null;
        if (f.has("path")) {
            if (type.kind == FxLayerType.Kind.SCREEN) {
                throw f.error("path", Problem.of("fx_layer_field", "path", type.json()));
            }
            path = f.object("path", FxPath::read);
        }
        FxTrail trail = null;
        if (f.has("trail")) {
            if (type != FxLayerType.TRAIL) {
                throw f.error("trail", Problem.of("fx_layer_field", "trail", type.json()));
            }
            trail = f.object("trail", FxTrail::read);
        }
        FxShape shape = null;
        boolean solid = type == FxLayerType.SHAPE || type == FxLayerType.MODEL;
        if (f.has("shape")) {
            if (!solid) {
                throw f.error("shape", Problem.of("fx_layer_field", "shape", type.json()));
            }
            shape = f.object("shape", s -> FxShape.read(s, type == FxLayerType.MODEL));
        } else if (type == FxLayerType.MODEL) {
            throw f.error("shape", Problem.of("fx_shape_model", ModelLimits.MAX_CUSTOM_ID));
        }
        String fit = "none";
        if (f.has("fit")) {
            if (type.kind == FxLayerType.Kind.SCREEN || type.kind == FxLayerType.Kind.AUDIO) {
                throw f.error("fit", Problem.of("fx_layer_field", "fit", type.json()));
            }
            fit = f.string("fit");
            if (!FxLayer.FITS.contains(fit)) {
                throw f.error("fit", Problem.of("fx_choice", fit, String.join(", ", FxLayer.FITS)));
            }
        }
        FxZone zone = null;
        if (f.has("zone")) {
            if (type != FxLayerType.ZONE) {
                throw f.error("zone", Problem.of("fx_layer_field", "zone", type.json()));
            }
            zone = f.object("zone", FxZone::read);
        }
        FxSpawn spawn = null;
        if (f.has("spawn")) {
            if (type != FxLayerType.EFFECT) {
                throw f.error("spawn", Problem.of("fx_layer_field", "spawn", type.json()));
            }
            spawn = f.object("spawn", FxSpawn::read);
        } else if (type == FxLayerType.EFFECT) {
            throw f.error("spawn", Problem.of("fx_spawn_id", FxEffectLimits.MAX_ID));
        }
        return new FxLayer(type, name, start, end, repeat, every, seed, plane, tint, params, tracks, color[0],
                emitter, image, path, trail, shape, fit, zone, spawn);
    }

    private static FxParams params(JsonFields f, FxLayerType type, int motifs) {
        FxParams d = FxParams.DEFAULT;
        int segments = bounded(f, "segments", type == FxLayerType.LIGHTNING ? 12 : type == FxLayerType.ARC ? 16
                : d.segments(), 3, type == FxLayerType.RING ? 128 : 32);
        int sides = bounded(f, "sides", d.sides(), 3, 24);
        int step = bounded(f, "step", d.step(), 1, 11);
        if (type == FxLayerType.POLYGON && step * 2 > sides) {
            throw f.error("step", Problem.of("fx_star_step", sides / 2));
        }
        int count = bounded(f, "count", d.count(), 1, 48);
        String text = f.has("text") ? f.string("text") : "";
        if (type == FxLayerType.GLYPHS && (text.isBlank() || text.length() > FxEffectLimits.MAX_TEXT
                || !text.chars().allMatch(c -> c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9'
                || c == ' ' || c == '.' || c == '-'))) {
            throw f.error("text", Problem.of("fx_text", FxEffectLimits.MAX_TEXT));
        }
        int motif = bounded(f, "motif", 0, 0, FxEffectLimits.MAX_MOTIFS - 1);
        if (type == FxLayerType.MOTIF && motif >= motifs) {
            throw f.error("motif", Problem.of("fx_motif_missing", motif));
        }
        String mode = f.has("mode") ? f.string("mode") : type.modes.isEmpty() ? "" : type.modes.get(0);
        if (!(type.modes.isEmpty() ? mode.isEmpty() : type.modes.contains(mode))) {
            throw f.error("mode", Problem.of("fx_choice", mode, String.join(", ", type.modes)));
        }
        String kind = f.has("kind") ? f.string("kind") : d.kind();
        if (!FxLayerType.PARTICLE_KINDS.contains(kind)) {
            throw f.error("kind", Problem.of("fx_choice", kind, String.join(", ", FxLayerType.PARTICLE_KINDS)));
        }
        String sound = f.has("sound") ? f.string("sound") : "";
        if (type == FxLayerType.SOUND ? !FxEffectLimits.sound(sound) : !sound.isEmpty()) {
            throw f.error("sound", Problem.of("event_sound_refused", "arcadia_dungeon", sound));
        }
        return new FxParams(segments, sides, step, count, text, motif, mode, kind, sound,
                real(f, "volume", d.volume(), 0, 2), real(f, "pitch", d.pitch(), 0.5f, 2),
                bounded(f, "rate", d.rate(), 0, 16), bounded(f, "life", d.life(), 1, 80),
                real(f, "speed", d.speed(), 0, 2), real(f, "gravity", d.gravity(), -0.2f, 0.2f),
                real(f, "dash", d.dash(), 0, 0.95f), real(f, "sweep", d.sweep(), 1, 360),
                bounded(f, "ticks", d.ticks(), 1, 40));
    }

    /** Entier facultatif ({@code fallback} < 0 : obligatoire) dans les bornes. */
    static int bounded(JsonFields f, String name, int fallback, int min, int max) {
        if (!f.has(name)) {
            if (fallback < 0) {
                f.integer(name);
            }
            return fallback;
        }
        int value = f.integer(name);
        if (value < min || value > max) {
            throw f.error(name, Problem.of("fx_range", value, min, max));
        }
        return value;
    }

    static float real(JsonFields f, String name, float fallback, float min, float max) {
        if (!f.has(name)) {
            return fallback;
        }
        double value = f.number(name);
        if (value < min || value > max) {
            throw f.error(name, Problem.of("fx_range", value, min, max));
        }
        return (float) value;
    }

    private static <E extends Enum<E>> E choice(JsonFields f, String name, E[] values) {
        String text = f.string(name);
        List<String> names = new ArrayList<>();
        for (E value : values) {
            String json = value.name().toLowerCase(java.util.Locale.ROOT);
            if (json.equals(text)) {
                return value;
            }
            names.add(json);
        }
        throw f.error(name, Problem.of("fx_choice", text, String.join(", ", names)));
    }
}
