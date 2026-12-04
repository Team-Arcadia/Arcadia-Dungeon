package com.arcadia.dungeon.core.fx;

import java.util.ArrayList;
import java.util.List;

/**
 * Retouches d'un effet, toutes pures : chaque appel rend un nouvel {@link FxEffect} (ou calque, ou piste) et laisse
 * l'original intact, ce qui fait l'annulation de l'éditeur d'effets (une pile d'états). Les valeurs sont remises dans
 * les bornes du format ({@link FxEffectJson}) : un effet retouché reste publiable, sauf budget dépassé.
 */
public final class FxEdit {

    /** Écart sous lequel une clé posée remplace la clé voisine, en ticks. */
    public static final float SAME_KEY = 0.5f;

    private FxEdit() {}

    // ---------------------------------------------------------------- effet

    public static FxEffect label(FxEffect e, String label) {
        String clean = label == null ? "" : label.strip();
        if (clean.length() > FxEffectLimits.MAX_LABEL) {
            clean = clean.substring(0, FxEffectLimits.MAX_LABEL);
        }
        return new FxEffect(clean, e.length(), e.loop(), e.life(), e.seed(), e.caster(), e.motifs(), e.layers(),
                e.fitTime());
    }

    /** Nouvelle durée ; les calques et leurs clés sont ramenés dans la ligne de temps. */
    public static FxEffect length(FxEffect e, int length) {
        int n = clamp(length, 1, FxEffectLimits.MAX_TICKS);
        List<FxLayer> layers = new ArrayList<>();
        for (FxLayer l : e.layers()) {
            layers.add(timing(l, n, l.start, l.end, l.repeat, l.every));
        }
        int life = e.loop() ? Math.max(n, e.life()) : n;
        return new FxEffect(e.label(), n, e.loop(), life, e.seed(), e.caster(), e.motifs(), layers, e.fitTime());
    }

    public static FxEffect loop(FxEffect e, boolean loop, int life) {
        int l = loop ? clamp(life, e.length(), FxEffectLimits.MAX_TICKS) : e.length();
        return new FxEffect(e.label(), e.length(), loop, l, e.seed(), e.caster(), e.motifs(), e.layers(), e.fitTime());
    }

    public static FxEffect seed(FxEffect e, int seed) {
        return new FxEffect(e.label(), e.length(), e.loop(), e.life(), seed, e.caster(), e.motifs(), e.layers(),
                e.fitTime());
    }

    public static FxEffect caster(FxEffect e, boolean caster) {
        return new FxEffect(e.label(), e.length(), e.loop(), e.life(), e.seed(), caster, e.motifs(), e.layers(),
                e.fitTime());
    }

    public static FxEffect motifs(FxEffect e, List<byte[]> motifs) {
        return new FxEffect(e.label(), e.length(), e.loop(), e.life(), e.seed(), e.caster(), motifs, e.layers(),
                e.fitTime());
    }

    /** Remplace (ou ajoute à la fin) le motif {@code index}. */
    public static FxEffect motif(FxEffect e, int index, byte[] png) {
        List<byte[]> motifs = new ArrayList<>(e.motifs());
        if (index >= motifs.size()) {
            motifs.add(png);
        } else {
            motifs.set(index, png);
        }
        return motifs(e, motifs);
    }

    public static FxEffect layers(FxEffect e, List<FxLayer> layers) {
        return new FxEffect(e.label(), e.length(), e.loop(), e.life(), e.seed(), e.caster(), e.motifs(), layers,
                e.fitTime());
    }

    public static FxEffect setLayer(FxEffect e, int index, FxLayer layer) {
        List<FxLayer> layers = new ArrayList<>(e.layers());
        layers.set(index, layer);
        return layers(e, layers);
    }

    /** Ajoute un calque au rang {@code index} (borné), sans dépasser {@link FxEffectLimits#MAX_LAYERS}. */
    public static FxEffect addLayer(FxEffect e, int index, FxLayer layer) {
        if (e.layers().size() >= FxEffectLimits.MAX_LAYERS) {
            return e;
        }
        List<FxLayer> layers = new ArrayList<>(e.layers());
        layers.add(clamp(index, 0, layers.size()), timing(layer, e.length(), layer.start, layer.end, layer.repeat,
                layer.every));
        return layers(e, layers);
    }

    /** Retire un calque ; le dernier reste (un effet a toujours au moins un calque). */
    public static FxEffect removeLayer(FxEffect e, int index) {
        if (e.layers().size() <= 1 || index < 0 || index >= e.layers().size()) {
            return e;
        }
        List<FxLayer> layers = new ArrayList<>(e.layers());
        layers.remove(index);
        return layers(e, layers);
    }

    public static FxEffect moveLayer(FxEffect e, int from, int to) {
        int n = e.layers().size();
        if (from < 0 || from >= n || to < 0 || to >= n || from == to) {
            return e;
        }
        List<FxLayer> layers = new ArrayList<>(e.layers());
        layers.add(to, layers.remove(from));
        return layers(e, layers);
    }

    public static FxEffect duplicateLayer(FxEffect e, int index) {
        if (index < 0 || index >= e.layers().size()) {
            return e;
        }
        return addLayer(e, index + 1, e.layers().get(index));
    }

    // ---------------------------------------------------------------- calque

    /** Copie d'un calque avec d'autres réglages (pistes gardées). */
    public static FxLayer with(FxLayer l, String name, FxLayer.Plane plane, FxLayer.Tint tint, FxParams params,
                               int seed) {
        return new FxLayer(l.type, name, l.start, l.end, l.repeat, l.every, seed, plane, tint, params, tracks(l),
                l.colorTrack(), l.emitter, l.image, l.path, l.trail, l.shape, l.fit, l.zone, l.spawn);
    }

    public static FxLayer name(FxLayer l, String name) {
        String clean = name == null ? "" : name.strip();
        return with(l, clean.length() > FxEffectLimits.MAX_LABEL ? clean.substring(0, FxEffectLimits.MAX_LABEL)
                : clean, l.plane, l.tint, l.params, l.seed);
    }

    public static FxLayer plane(FxLayer l, FxLayer.Plane plane) {
        return with(l, l.name, plane, l.tint, l.params, l.seed);
    }

    public static FxLayer tint(FxLayer l, FxLayer.Tint tint) {
        return with(l, l.name, l.plane, tint, l.params, l.seed);
    }

    public static FxLayer params(FxLayer l, FxParams params) {
        return with(l, l.name, l.plane, l.tint, params, l.seed);
    }

    /**
     * Début, fin et répétitions ramenés dans une ligne de temps de {@code length} ticks (format : début avant la
     * fin, copies dans la ligne de temps) ; les clés au-delà de la nouvelle durée sont retirées.
     */
    public static FxLayer timing(FxLayer l, int length, int start, int end, int repeat, int every) {
        int s = clamp(start, 0, length - 1);
        int en = clamp(end, s + 1, length);
        int r = clamp(repeat, 1, FxEffectLimits.MAX_REPEAT);
        int ev = r > 1 ? clamp(every, 1, length) : 0;
        while (r > 1 && s + (r - 1) * ev >= length) {
            r--;
        }
        if (r == 1) {
            ev = 0;
        }
        int span = en - s;
        FxTrack[] tracks = tracks(l);
        for (int i = 0; i < tracks.length; i++) {
            tracks[i] = cut(tracks[i], span);
        }
        return new FxLayer(l.type, l.name, s, en, r, ev, l.seed, l.plane, l.tint, l.params, tracks,
                cut(l.colorTrack(), span), l.emitter, l.image, l.path, l.trail, l.shape, l.fit, l.zone, l.spawn);
    }

    public static FxLayer track(FxLayer l, FxProp prop, FxTrack track) {
        FxTrack[] tracks = tracks(l);
        tracks[prop.ordinal()] = track;
        return new FxLayer(l.type, l.name, l.start, l.end, l.repeat, l.every, l.seed, l.plane, l.tint, l.params,
                tracks, l.colorTrack(), l.emitter, l.image, l.path, l.trail, l.shape, l.fit, l.zone, l.spawn);
    }

    public static FxLayer color(FxLayer l, FxColorTrack color) {
        return new FxLayer(l.type, l.name, l.start, l.end, l.repeat, l.every, l.seed, l.plane, l.tint, l.params,
                tracks(l), color, l.emitter, l.image, l.path, l.trail, l.shape, l.fit, l.zone, l.spawn);
    }

    /** Émetteur libre posé ({@code null} : jet d'origine) ; seules les particules en ont un. */
    public static FxLayer emitter(FxLayer l, FxEmitter emitter) {
        return new FxLayer(l.type, l.name, l.start, l.end, l.repeat, l.every, l.seed, l.plane, l.tint, l.params,
                tracks(l), l.colorTrack(), emitter, l.image, l.path, l.trail, l.shape, l.fit, l.zone, l.spawn);
    }

    /** Image posée (calque image, particules libres) ; {@code null} : aucune. */
    public static FxLayer image(FxLayer l, FxImage image) {
        return new FxLayer(l.type, l.name, l.start, l.end, l.repeat, l.every, l.seed, l.plane, l.tint, l.params,
                tracks(l), l.colorTrack(), l.emitter, image, l.path, l.trail, l.shape, l.fit, l.zone, l.spawn);
    }

    /** Trajectoire posée ({@code null} : aucune, le calque reste à son décalage). */
    public static FxLayer path(FxLayer l, FxPath path) {
        return new FxLayer(l.type, l.name, l.start, l.end, l.repeat, l.every, l.seed, l.plane, l.tint, l.params,
                tracks(l), l.colorTrack(), l.emitter, l.image, path, l.trail, l.shape, l.fit, l.zone, l.spawn);
    }

    /** Réglages de traînée (calque traînée seulement). */
    public static FxLayer trail(FxLayer l, FxTrail trail) {
        return new FxLayer(l.type, l.name, l.start, l.end, l.repeat, l.every, l.seed, l.plane, l.tint, l.params,
                tracks(l), l.colorTrack(), l.emitter, l.image, l.path, trail, l.shape, l.fit, l.zone, l.spawn);
    }

    /** Réglages de forme ou de modèle (calques forme et modèle seulement). */
    public static FxLayer shape(FxLayer l, FxShape shape) {
        return new FxLayer(l.type, l.name, l.start, l.end, l.repeat, l.every, l.seed, l.plane, l.tint, l.params,
                tracks(l), l.colorTrack(), l.emitter, l.image, l.path, l.trail, shape, l.fit, l.zone, l.spawn);
    }

    /** Ligne de temps étirée sur la durée de l'action fournie par le jeu ({@link FxEffect#stretch}). */
    public static FxEffect fitTime(FxEffect e, boolean on) {
        return new FxEffect(e.label(), e.length(), e.loop(), e.life(), e.seed(), e.caster(), e.motifs(), e.layers(),
                on);
    }

    /** Échelle liée au contexte, zone et effet lancé ({@code null} : réglage par défaut de la sorte). */
    public static FxLayer extras(FxLayer l, String fit, FxZone zone, FxSpawn spawn) {
        return new FxLayer(l.type, l.name, l.start, l.end, l.repeat, l.every, l.seed, l.plane, l.tint, l.params,
                tracks(l), l.colorTrack(), l.emitter, l.image, l.path, l.trail, l.shape, fit, zone, spawn);
    }

    /**
     * Règle une propriété à {@code t} (ticks du calque) : sans piste ou avec une seule clé, la valeur devient
     * constante ; sinon la clé à cet instant est posée ou remplacée.
     */
    public static FxLayer value(FxLayer l, FxProp prop, float t, float value) {
        FxTrack track = l.track(prop);
        float v = clamp(value, prop.min, prop.max);
        if (track == null || track.size() == 1) {
            return track(l, prop, FxTrack.constant(v));
        }
        return track(l, prop, setKey(track, prop, t, v, null));
    }

    public static FxLayer colorValue(FxLayer l, float t, int argb) {
        FxColorTrack track = l.colorTrack();
        if (track == null || track.size() == 1) {
            return color(l, FxColorTrack.constant(argb));
        }
        return color(l, setColorKey(track, t, argb, null));
    }

    // ---------------------------------------------------------------- clés

    /**
     * Pose une clé à {@code t} (arrondi au tick, borné à 0) ; une clé à moins de {@link #SAME_KEY} est remplacée.
     * {@code ease} nul : celle de la clé remplacée, sinon linéaire. Au plus {@link FxEffectLimits#MAX_KEYS} clés.
     */
    public static FxTrack setKey(FxTrack track, FxProp prop, float t, float value, FxEase ease) {
        float time = Math.max(0, Math.round(t));
        float v = clamp(value, prop.min, prop.max);
        List<float[]> keys = new ArrayList<>();
        List<FxEase> eases = new ArrayList<>();
        boolean placed = false;
        int n = track == null ? 0 : track.size();
        for (int i = 0; i < n; i++) {
            float at = track.time(i);
            if (!placed && Math.abs(at - time) < SAME_KEY) {
                keys.add(new float[] {time, v});
                eases.add(ease == null ? track.ease(i) : ease);
                placed = true;
            } else {
                if (!placed && at > time) {
                    keys.add(new float[] {time, v});
                    eases.add(ease == null ? FxEase.LINEAR : ease);
                    placed = true;
                }
                keys.add(new float[] {at, track.value(i)});
                eases.add(track.ease(i));
            }
        }
        if (!placed) {
            keys.add(new float[] {time, v});
            eases.add(ease == null ? FxEase.LINEAR : ease);
        }
        if (keys.size() > FxEffectLimits.MAX_KEYS) {
            return track;
        }
        float[] times = new float[keys.size()];
        float[] values = new float[keys.size()];
        for (int i = 0; i < keys.size(); i++) {
            times[i] = keys.get(i)[0];
            values[i] = keys.get(i)[1];
        }
        return new FxTrack(times, values, eases.toArray(new FxEase[0]));
    }

    /** Retire la clé {@code index} ; {@code null} s'il n'en reste aucune (la propriété revient à sa valeur). */
    public static FxTrack removeKey(FxTrack track, int index) {
        if (track == null || index < 0 || index >= track.size()) {
            return track;
        }
        int n = track.size() - 1;
        if (n == 0) {
            return null;
        }
        float[] times = new float[n];
        float[] values = new float[n];
        FxEase[] eases = new FxEase[n];
        for (int i = 0, j = 0; i < track.size(); i++) {
            if (i != index) {
                times[j] = track.time(i);
                values[j] = track.value(i);
                eases[j++] = track.ease(i);
            }
        }
        return new FxTrack(times, values, eases);
    }

    /** Déplace une clé à {@code t} (bornée entre ses voisines, au tick près). */
    public static FxTrack moveKey(FxTrack track, int index, float t, float span) {
        if (track == null || index < 0 || index >= track.size()) {
            return track;
        }
        float lo = index == 0 ? 0 : track.time(index - 1) + 1;
        float hi = index == track.size() - 1 ? span : track.time(index + 1) - 1;
        float at = clamp(Math.round(t), lo, Math.max(lo, hi));
        float[] times = new float[track.size()];
        float[] values = new float[track.size()];
        FxEase[] eases = new FxEase[track.size()];
        for (int i = 0; i < track.size(); i++) {
            times[i] = i == index ? at : track.time(i);
            values[i] = track.value(i);
            eases[i] = track.ease(i);
        }
        return new FxTrack(times, values, eases);
    }

    public static FxTrack keyValue(FxTrack track, FxProp prop, int index, float value) {
        if (track == null || index < 0 || index >= track.size()) {
            return track;
        }
        return setKey(track, prop, track.time(index), value, track.ease(index));
    }

    public static FxTrack ease(FxTrack track, int index, FxEase ease) {
        if (track == null || index < 0 || index >= track.size()) {
            return track;
        }
        // Bornes larges de la rotation : la valeur de la clé est gardée telle quelle.
        return setKey(track, FxProp.ROTATION, track.time(index), track.value(index), ease);
    }

    public static FxColorTrack setColorKey(FxColorTrack track, float t, int argb, FxEase ease) {
        float time = Math.max(0, Math.round(t));
        List<Float> times = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        List<FxEase> eases = new ArrayList<>();
        boolean placed = false;
        int n = track == null ? 0 : track.size();
        for (int i = 0; i < n; i++) {
            float at = track.time(i);
            if (!placed && Math.abs(at - time) < SAME_KEY) {
                times.add(time);
                colors.add(argb);
                eases.add(ease == null ? track.ease(i) : ease);
                placed = true;
                continue;
            }
            if (!placed && at > time) {
                times.add(time);
                colors.add(argb);
                eases.add(ease == null ? FxEase.LINEAR : ease);
                placed = true;
            }
            times.add(at);
            colors.add(track.color(i));
            eases.add(track.ease(i));
        }
        if (!placed) {
            times.add(time);
            colors.add(argb);
            eases.add(ease == null ? FxEase.LINEAR : ease);
        }
        if (times.size() > FxEffectLimits.MAX_KEYS) {
            return track;
        }
        float[] t2 = new float[times.size()];
        int[] c2 = new int[times.size()];
        for (int i = 0; i < t2.length; i++) {
            t2[i] = times.get(i);
            c2[i] = colors.get(i);
        }
        return new FxColorTrack(t2, c2, eases.toArray(new FxEase[0]));
    }

    public static FxColorTrack removeColorKey(FxColorTrack track, int index) {
        if (track == null || index < 0 || index >= track.size()) {
            return track;
        }
        if (track.size() == 1) {
            return null;
        }
        FxColorTrack out = null;
        for (int i = 0; i < track.size(); i++) {
            if (i != index) {
                out = setColorKey(out, track.time(i), track.color(i), track.ease(i));
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- outils

    /** Pistes d'un calque, dans l'ordre de {@link FxProp} ({@code null} : valeur par défaut). */
    public static FxTrack[] tracks(FxLayer l) {
        FxTrack[] out = new FxTrack[FxProp.COUNT];
        for (FxProp prop : FxProp.values()) {
            out[prop.ordinal()] = l.track(prop);
        }
        return out;
    }

    private static FxTrack cut(FxTrack track, int span) {
        if (track == null || track.time(track.size() - 1) <= span) {
            return track;
        }
        List<Integer> kept = new ArrayList<>();
        for (int i = 0; i < track.size(); i++) {
            if (track.time(i) <= span) {
                kept.add(i);
            }
        }
        if (kept.isEmpty()) {
            return FxTrack.constant(track.value(0));
        }
        float[] times = new float[kept.size()];
        float[] values = new float[kept.size()];
        FxEase[] eases = new FxEase[kept.size()];
        for (int i = 0; i < kept.size(); i++) {
            times[i] = track.time(kept.get(i));
            values[i] = track.value(kept.get(i));
            eases[i] = track.ease(kept.get(i));
        }
        return new FxTrack(times, values, eases);
    }

    private static FxColorTrack cut(FxColorTrack track, int span) {
        if (track == null || track.time(track.size() - 1) <= span) {
            return track;
        }
        FxColorTrack out = null;
        for (int i = 0; i < track.size(); i++) {
            if (track.time(i) <= span) {
                out = setColorKey(out, track.time(i), track.color(i), track.ease(i));
            }
        }
        return out == null ? FxColorTrack.constant(track.color(0)) : out;
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static float clamp(float v, float lo, float hi) {
        return Float.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v));
    }
}
