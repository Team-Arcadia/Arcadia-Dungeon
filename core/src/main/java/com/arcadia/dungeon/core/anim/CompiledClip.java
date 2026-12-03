package com.arcadia.dungeon.core.anim;

import java.util.ArrayList;
import java.util.List;

/**
 * Clip compilé pour un modèle : noms d'os résolus en indices, canaux sans clé éliminés, chaque courbe échantillonnée
 * une fois par tick. À l'image : deux lectures de tableau et une interpolation linéaire par canal clé, sans
 * allocation ni recherche de nom. Les os « plus court chemin » sont échantillonnés en quaternions puis ramenés en
 * angles déroulés, pour que l'interpolation entre deux ticks reste juste.
 *
 * <p>Une piste = (os, canal, couche) ; les pistes sont rangées dans l'ordre des couches. Valeurs dans les unités du
 * clip (degrés, pixels, échelle), en écart par rapport au repos.
 */
public final class CompiledClip {

    /** Reçoit les événements franchis ; {@code index} est le rang dans {@link #event(int)}. */
    @FunctionalInterface
    public interface EventSink {
        void fire(int index);
    }

    public final int length;
    public final int end;
    public final int loopFrom;
    public final boolean replace;
    public final int fadeIn;
    public final int fadeOut;
    /** Tick du repère d'impact ({@code strike}), 0 s'il n'y en a pas. */
    public final int strike;
    private final int[] bone;
    private final byte[] channel;
    private final boolean[] additive;
    private final float[] weight;
    /** Échantillons des pistes, bout à bout : {@code stride} par piste, un seul pour une piste constante. */
    private final float[] samples;
    /** Début des échantillons de chaque piste dans {@link #samples}. */
    private final int[] offset;
    /** Piste constante (une clé, ou des clés de même valeur) : un seul échantillon. */
    private final boolean[] flat;
    private final int stride;
    private final AnimClip.Event[] events;
    private final List<String> missing = new ArrayList<>();

    private CompiledClip(AnimClip clip, String[] boneNames) {
        this.length = clip.length;
        this.end = clip.end;
        this.loopFrom = clip.loopFrom;
        this.replace = clip.replace;
        this.fadeIn = clip.fadeIn;
        this.fadeOut = clip.fadeOut;
        this.strike = clip.markers.getOrDefault("strike", 0);
        this.stride = clip.length + 1;
        this.events = clip.events.toArray(new AnimClip.Event[0]);
        List<int[]> tracks = new ArrayList<>();
        List<float[]> data = new ArrayList<>();
        List<Float> weights = new ArrayList<>();
        for (AnimClip.Layer layer : clip.layers) {
            if (!clip.active(layer) || layer.weight <= 0) {
                continue;
            }
            for (var entry : layer.bones.entrySet()) {
                String name = entry.getKey();
                if (!layer.mask.isEmpty() && !layer.mask.contains(name)) {
                    continue;
                }
                int index = indexOf(boneNames, name);
                if (index < 0) {
                    if (!missing.contains(name)) {
                        missing.add(name);
                    }
                    continue;
                }
                AnimCurve[] curves = entry.getValue();
                float[][] sampled = new float[AnimClip.CHANNEL_COUNT][];
                for (int ch = 0; ch < AnimClip.CHANNEL_COUNT; ch++) {
                    if (curves[ch] == null || curves[ch].isEmpty()) {
                        continue;
                    }
                    sampled[ch] = new float[stride];
                    for (int t = 0; t < stride; t++) {
                        sampled[ch][t] = (float) curves[ch].eval(t);
                    }
                }
                if (clip.shortest.contains(name) && (sampled[0] != null || sampled[1] != null || sampled[2] != null)) {
                    shortest(curves, sampled, stride);
                }
                for (int ch = 0; ch < AnimClip.CHANNEL_COUNT; ch++) {
                    if (sampled[ch] != null) {
                        tracks.add(new int[] {index, ch, layer.additive ? 1 : 0});
                        data.add(constant(sampled[ch]) ? new float[] {sampled[ch][0]} : sampled[ch]);
                        weights.add((float) Math.min(1, layer.weight));
                    }
                }
            }
        }
        int n = tracks.size();
        this.bone = new int[n];
        this.channel = new byte[n];
        this.additive = new boolean[n];
        this.weight = new float[n];
        this.offset = new int[n];
        this.flat = new boolean[n];
        int total = 0;
        for (int i = 0; i < n; i++) {
            offset[i] = total;
            flat[i] = data.get(i).length < stride;
            total += data.get(i).length;
        }
        this.samples = new float[total];
        for (int i = 0; i < n; i++) {
            bone[i] = tracks.get(i)[0];
            channel[i] = (byte) tracks.get(i)[1];
            additive[i] = tracks.get(i)[2] == 1;
            weight[i] = weights.get(i);
            System.arraycopy(data.get(i), 0, samples, offset[i], data.get(i).length);
        }
    }

    /** Vrai si tous les échantillons d'une piste de plus d'un tick sont égaux. */
    private static boolean constant(float[] values) {
        for (int i = 1; i < values.length; i++) {
            if (values[i] != values[0]) {
                return false;
            }
        }
        return values.length > 1;
    }

    /** Nombre d'échantillons gardés (une piste constante n'en garde qu'un). */
    public int sampleCount() {
        return samples.length;
    }

    /** Lie un clip aux os d'un modèle (dans l'ordre de ses pièces). Un os inconnu est ignoré et noté dans {@link #missing()}. */
    public static CompiledClip bind(AnimClip clip, String[] boneNames) {
        return new CompiledClip(clip, boneNames);
    }

    private static int indexOf(String[] names, String name) {
        for (int i = 0; i < names.length; i++) {
            if (name.equals(names[i])) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Rotations d'un os « plus court chemin » : entre deux instants de clé (union des clés des trois canaux), les
     * deux triplets sont interpolés en quaternions (allure adoucie en S, ou palier / linéaire selon la clé d'avant),
     * puis ramenés en angles au plus près de l'échantillon précédent.
     */
    private static void shortest(AnimCurve[] curves, float[][] sampled, int stride) {
        boolean[] instant = new boolean[stride];
        int interp = AnimCurve.BEZIER;
        int[] interpAt = new int[stride];
        for (int ch = 0; ch < 3; ch++) {
            if (curves[ch] != null) {
                for (AnimCurve.Key k : curves[ch].keys()) {
                    if (k.tick < stride) {
                        instant[k.tick] = true;
                        interpAt[k.tick] = k.interp;
                    }
                }
            }
            if (sampled[ch] == null) {
                // Canal sans courbe, ou courbe sans clé : rotation nulle sur cet axe.
                sampled[ch] = new float[stride];
            }
        }
        double[] qa = new double[4], qb = new double[4], q = new double[4], m = new double[9], prev = new double[3];
        double[] out = new double[3];
        int a = -1;
        for (int t = 0; t < stride; t++) {
            if (!instant[t]) {
                continue;
            }
            if (a >= 0) {
                interp = interpAt[a];
                AnimMath.quat(sampled[0][a] * AnimMath.DEG, sampled[1][a] * AnimMath.DEG, sampled[2][a] * AnimMath.DEG, qa);
                AnimMath.quat(sampled[0][t] * AnimMath.DEG, sampled[1][t] * AnimMath.DEG, sampled[2][t] * AnimMath.DEG, qb);
                for (int ch = 0; ch < 3; ch++) {
                    prev[ch] = sampled[ch][a] * AnimMath.DEG;
                }
                for (int s = a + 1; s <= t; s++) {
                    double u = (double) (s - a) / (t - a);
                    u = s == t ? 1 : interp == AnimCurve.STEP ? 0 : interp == AnimCurve.LINEAR ? u : u * u * (3 - 2 * u);
                    AnimMath.slerp(qa, qb, u, q);
                    AnimMath.matrix(q, m);
                    AnimMath.nearestEuler(m, prev, out);
                    for (int ch = 0; ch < 3; ch++) {
                        prev[ch] = out[ch];
                        // L'instant d'arrivée aussi est déroulé : même rotation, sans saut depuis le tick d'avant.
                        sampled[ch][s] = (float) (out[ch] / AnimMath.DEG);
                    }
                }
            }
            a = t;
        }
        // Après la dernière clé, la valeur déroulée est tenue.
        for (int t = Math.max(0, a) + 1; a >= 0 && t < stride; t++) {
            for (int ch = 0; ch < 3; ch++) {
                sampled[ch][t] = sampled[ch][a];
            }
        }
    }

    public List<String> missing() {
        return missing;
    }

    public int tracks() {
        return bone.length;
    }

    public int bone(int track) {
        return bone[track];
    }

    public int channel(int track) {
        return channel[track];
    }

    public boolean additive(int track) {
        return additive[track];
    }

    public float weight(int track) {
        return weight[track];
    }

    /** Valeur d'une piste au temps du clip (0 à {@link #length}) : interpolation linéaire entre deux ticks voisins. */
    public float value(int track, float time) {
        int at = offset[track];
        if (time <= 0 || flat[track]) {
            return samples[at];
        }
        if (time >= length) {
            return samples[at + length];
        }
        int t = (int) time;
        float a = samples[at + t];
        return a + (samples[at + t + 1] - a) * (time - t);
    }

    /** Temps du clip pour un âge depuis son départ (fin : une fois, boucle, tenue). */
    public float time(float age) {
        return AnimClip.time(age, length, end, loopFrom);
    }

    /** Le clip joue-t-il encore à cet âge ? (un clip « une fois » s'arrête à sa durée, fondu de sortie compris). */
    public boolean playing(float age) {
        return end != AnimClip.ONCE || age <= length;
    }

    /** Poids global à cet âge : fondu d'entrée, et fondu de sortie pour un clip joué une fois. */
    public float fade(float age) {
        float w = fadeIn > 0 ? Math.min(1, age / fadeIn) : 1;
        if (end == AnimClip.ONCE && fadeOut > 0) {
            w = Math.min(w, Math.max(0, (length - age) / fadeOut));
        }
        return Math.max(0, w);
    }

    /**
     * Applique le clip à une pose rangée par os ({@code os × 9 + canal}, écarts au repos) avec un poids global : une
     * piste « remplace » tire la valeur vers la sienne, une piste « ajoute » s'additionne (échelles multipliées).
     * Les canaux sans piste ne sont pas touchés.
     */
    public void apply(float time, float globalWeight, float[] pose) {
        for (int i = 0; i < bone.length; i++) {
            int at = bone[i] * AnimClip.CHANNEL_COUNT + channel[i];
            float v = value(i, time);
            float w = weight[i] * globalWeight;
            if (!additive[i]) {
                pose[at] += (v - pose[at]) * w;
            } else if (channel[i] >= 6) {
                pose[at] *= 1 + (v - 1) * w;
            } else {
                pose[at] += v * w;
            }
        }
    }

    public int eventCount() {
        return events.length;
    }

    public AnimClip.Event event(int index) {
        return events[index];
    }

    /**
     * Événements franchis entre deux images : ceux de l'intervalle ]précédent, courant]. Au passage du bouclage
     * (temps qui recule dans un clip en boucle) : la fin du tour puis le début du suivant. Pas de rattrapage en
     * rafale : un saut de plus de {@code maxJump} ticks, un retour en arrière hors boucle ou une première image
     * ({@code previous} négatif, entité qui entre en vue) ne déclenchent rien.
     */
    public void events(float previous, float current, float maxJump, EventSink sink) {
        if (events.length == 0 || previous < 0 || current == previous) {
            return;
        }
        if (current > previous) {
            if (current - previous <= maxJump) {
                fire(previous, current, sink);
            }
        } else if (end == AnimClip.LOOP && (length - previous) + (current - loopFrom) <= maxJump) {
            fire(previous, length, sink);
            fire(loopFrom - 0.5F, current, sink);
        }
    }

    private void fire(float after, float upTo, EventSink sink) {
        for (int i = 0; i < events.length; i++) {
            int at = events[i].at();
            if (at > after && at <= upTo) {
                sink.fire(i);
            }
        }
    }
}
