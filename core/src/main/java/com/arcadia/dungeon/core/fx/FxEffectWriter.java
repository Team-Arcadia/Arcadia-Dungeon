package com.arcadia.dungeon.core.fx;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Écriture d'un effet au format lu par {@link FxEffectJson} : relu, il redonne le même effet. Les paramètres égaux à
 * leur valeur par défaut sont omis.
 */
public final class FxEffectWriter {

    private FxEffectWriter() {}

    public static byte[] bytes(FxEffect effect) {
        return write(effect).getBytes(StandardCharsets.UTF_8);
    }

    public static String write(FxEffect effect) {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", FxEffectLimits.SCHEMA_VERSION);
        if (!effect.label().isEmpty()) {
            root.addProperty("label", effect.label());
        }
        root.addProperty("length", effect.length());
        if (effect.loop()) {
            root.addProperty("loop", true);
            root.addProperty("life", effect.life());
        }
        if (effect.seed() != 0) {
            root.addProperty("seed", effect.seed());
        }
        if (effect.caster()) {
            root.addProperty("color", "caster");
        }
        if (effect.fitTime()) {
            root.addProperty("fit_time", true);
        }
        if (!effect.motifs().isEmpty()) {
            JsonArray motifs = new JsonArray();
            for (byte[] png : effect.motifs()) {
                motifs.add(Base64.getEncoder().encodeToString(png));
            }
            root.add("motifs", motifs);
        }
        JsonArray layers = new JsonArray();
        for (FxLayer layer : effect.layers()) {
            layers.add(layer(layer, effect.length()));
        }
        root.add("layers", layers);
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root);
    }

    private static JsonObject layer(FxLayer layer, int length) {
        JsonObject out = new JsonObject();
        out.addProperty("type", layer.type.json());
        if (!layer.name.isEmpty()) {
            out.addProperty("name", layer.name);
        }
        if (layer.start != 0) {
            out.addProperty("start", layer.start);
        }
        if (layer.end != length) {
            out.addProperty("end", layer.end);
        }
        if (layer.repeat > 1) {
            out.addProperty("repeat", layer.repeat);
            out.addProperty("every", layer.every);
        }
        if (layer.seed != 0) {
            out.addProperty("seed", layer.seed);
        }
        if (layer.plane != FxLayer.Plane.GROUND) {
            out.addProperty("plane", layer.plane.json());
        }
        if (layer.tint != FxLayer.Tint.INHERIT) {
            out.addProperty("tint", layer.tint.json());
        }
        params(out, layer);
        if (layer.path != null) {
            out.add("path", layer.path.json());
        }
        if (layer.trail != null && !layer.trail.equals(FxTrail.DEFAULT)) {
            out.add("trail", layer.trail.json());
        }
        if (layer.emitter != null) {
            out.add("emitter", layer.emitter.json());
        }
        if (layer.image != null && (layer.type != FxLayerType.IMAGE || !layer.image.equals(FxImage.DEFAULT))) {
            out.add("image", layer.image.json());
        }
        // Un calque modèle écrit toujours son id ; une forme omet ses réglages par défaut.
        if (layer.shape != null && (layer.type == FxLayerType.MODEL || !layer.shape.equals(FxShape.DEFAULT))) {
            out.add("shape", layer.shape.json());
        }
        if (!layer.fit.equals("none")) {
            out.addProperty("fit", layer.fit);
        }
        if (layer.zone != null && !layer.zone.equals(FxZone.DEFAULT)) {
            out.add("zone", layer.zone.json());
        }
        if (layer.spawn != null) {
            out.add("spawn", layer.spawn.json());
        }
        JsonObject keys = new JsonObject();
        for (FxProp prop : FxProp.values()) {
            FxTrack track = layer.track(prop);
            if (track != null) {
                JsonArray array = new JsonArray();
                for (int i = 0; i < track.size(); i++) {
                    JsonObject key = new JsonObject();
                    key.addProperty("t", Math.round(track.time(i)));
                    key.addProperty("v", track.value(i));
                    if (track.ease(i) != FxEase.LINEAR) {
                        key.addProperty("e", track.ease(i).json());
                    }
                    array.add(key);
                }
                keys.add(prop.json(), array);
            }
        }
        FxColorTrack color = layer.colorTrack();
        if (color != null) {
            JsonArray array = new JsonArray();
            for (int i = 0; i < color.size(); i++) {
                JsonObject key = new JsonObject();
                key.addProperty("t", Math.round(color.time(i)));
                key.addProperty("v", FxColorTrack.format(color.color(i)));
                if (color.ease(i) != FxEase.LINEAR) {
                    key.addProperty("e", color.ease(i).json());
                }
                array.add(key);
            }
            keys.add("color", array);
        }
        if (!keys.isEmpty()) {
            out.add("keys", keys);
        }
        return out;
    }

    private static void params(JsonObject out, FxLayer layer) {
        FxParams p = layer.params;
        FxParams d = FxParams.DEFAULT;
        int segments = layer.type == FxLayerType.LIGHTNING ? 12 : layer.type == FxLayerType.ARC ? 16 : d.segments();
        put(out, "segments", p.segments(), segments);
        put(out, "sides", p.sides(), d.sides());
        put(out, "step", p.step(), d.step());
        put(out, "count", p.count(), d.count());
        if (!p.text().isEmpty()) {
            out.addProperty("text", p.text());
        }
        put(out, "motif", p.motif(), d.motif());
        if (!p.mode().isEmpty() && !p.mode().equals(layer.type.modes.get(0))) {
            out.addProperty("mode", p.mode());
        }
        if (!p.kind().equals(d.kind())) {
            out.addProperty("kind", p.kind());
        }
        if (!p.sound().isEmpty()) {
            out.addProperty("sound", p.sound());
        }
        put(out, "volume", p.volume(), d.volume());
        put(out, "pitch", p.pitch(), d.pitch());
        put(out, "rate", p.rate(), d.rate());
        put(out, "life", p.life(), d.life());
        put(out, "speed", p.speed(), d.speed());
        put(out, "gravity", p.gravity(), d.gravity());
        put(out, "dash", p.dash(), d.dash());
        put(out, "sweep", p.sweep(), d.sweep());
        put(out, "ticks", p.ticks(), d.ticks());
    }

    private static void put(JsonObject out, String name, int value, int fallback) {
        if (value != fallback) {
            out.addProperty(name, value);
        }
    }

    private static void put(JsonObject out, String name, float value, float fallback) {
        if (value != fallback) {
            out.addProperty(name, value);
        }
    }
}
