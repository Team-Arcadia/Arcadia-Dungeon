package com.arcadia.dungeon.core.fx;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * Aperçu d'un effet en chiffres (outil MCP {@code atelier_fx_preview}) : à un instant de la ligne de temps, les
 * exemplaires de calques en cours et la valeur de chaque propriété animée. Java pur, sans rendu.
 */
public final class FxMcpSample {

    private FxMcpSample() {}

    /** Échantillon à {@code age} ticks de vie de l'effet (boucle comprise). */
    public static JsonObject at(FxEffect effect, float age) {
        float t = effect.length() <= 0 ? 0 : effect.timeAt(Math.max(0, age));
        JsonObject out = new JsonObject();
        out.addProperty("age", round(age));
        out.addProperty("time", round(t));
        out.addProperty("length", effect.length());
        out.addProperty("life", effect.life());
        out.addProperty("ended", !effect.loop() && age >= effect.length());
        JsonArray active = new JsonArray();
        for (int i = 0; i < effect.layers().size(); i++) {
            FxLayer layer = effect.layers().get(i);
            for (int copy = 0; copy < layer.repeat; copy++) {
                float local = t - layer.startOf(copy);
                if (local < 0 || local >= layer.span()) {
                    continue;
                }
                JsonObject row = new JsonObject();
                row.addProperty("layer", i);
                row.addProperty("type", layer.type.json());
                row.addProperty("name", layer.name);
                row.addProperty("copy", copy);
                row.addProperty("local", round(local));
                row.addProperty("progress", round(layer.span() <= 0 ? 0 : local / layer.span()));
                JsonObject props = new JsonObject();
                for (FxProp prop : FxProp.values()) {
                    if (layer.track(prop) != null) {
                        props.addProperty(prop.json(), round(layer.prop(prop, local)));
                    }
                }
                row.add("props", props);
                row.addProperty("color", String.format("#%08X", layer.color(local)));
                active.add(row);
            }
        }
        out.add("active", active);
        out.addProperty("active_count", active.size());
        return out;
    }

    private static float round(float v) {
        return Math.round(v * 1000f) / 1000f;
    }
}
