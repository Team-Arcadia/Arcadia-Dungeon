package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;

import java.util.List;

/**
 * Pistes d'un calque sur le fil JSON : un tableau de clés {@code {"t": tick, "v": valeur, "e": interpolation}}
 * ({@code e} facultatif, {@code linear} par défaut), temps strictement croissants entre 0 et la durée du calque,
 * {@value FxEffectLimits#MAX_KEYS} clés au plus. Une clé de couleur porte {@code "v": "#AARRGGBB"}.
 */
final class FxTracksJson {

    private record Key(int t, float v, FxEase e) {}

    private record ColorKey(int t, int v, FxEase e) {}

    private FxTracksJson() {}

    static FxTrack track(JsonFields f, FxProp prop, int span) {
        List<Key> keys = f.objects(prop.json(), k -> {
            int t = FxEffectJson.bounded(k, "t", -1, 0, span);
            float v = FxEffectJson.real(k, "v", Float.NaN, prop.min, prop.max);
            if (Float.isNaN(v)) {
                k.number("v");
            }
            return new Key(t, v, ease(k));
        });
        check(f, prop.json(), keys.size());
        float[] times = new float[keys.size()];
        float[] values = new float[keys.size()];
        FxEase[] eases = new FxEase[keys.size()];
        for (int i = 0; i < keys.size(); i++) {
            Key key = keys.get(i);
            if (i > 0 && key.t() <= times[i - 1]) {
                throw f.error(prop.json(), Problem.of("fx_keys_order"));
            }
            times[i] = key.t();
            values[i] = key.v();
            eases[i] = key.e();
        }
        return new FxTrack(times, values, eases);
    }

    static FxColorTrack colors(JsonFields f, int span) {
        List<ColorKey> keys = f.objects("color", k -> {
            int t = FxEffectJson.bounded(k, "t", -1, 0, span);
            String text = k.string("v");
            Integer argb = FxColorTrack.parse(text);
            if (argb == null) {
                throw k.error("v", Problem.of("fx_color", text));
            }
            return new ColorKey(t, argb, ease(k));
        });
        check(f, "color", keys.size());
        float[] times = new float[keys.size()];
        int[] colors = new int[keys.size()];
        FxEase[] eases = new FxEase[keys.size()];
        for (int i = 0; i < keys.size(); i++) {
            ColorKey key = keys.get(i);
            if (i > 0 && key.t() <= times[i - 1]) {
                throw f.error("color", Problem.of("fx_keys_order"));
            }
            times[i] = key.t();
            colors[i] = key.v();
            eases[i] = key.e();
        }
        return new FxColorTrack(times, colors, eases);
    }

    private static void check(JsonFields f, String name, int size) {
        if (size == 0 || size > FxEffectLimits.MAX_KEYS) {
            throw f.error(name, Problem.of("fx_keys_count", FxEffectLimits.MAX_KEYS));
        }
    }

    private static FxEase ease(JsonFields k) {
        if (!k.has("e")) {
            return FxEase.LINEAR;
        }
        String name = k.string("e");
        FxEase ease = FxEase.of(name);
        if (ease == null) {
            throw k.error("e", Problem.of("fx_choice", name, "step, linear, in, out, smooth, back"));
        }
        return ease;
    }
}
