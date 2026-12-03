package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.json.DataException;

import java.util.Map;
import java.util.TreeMap;

/** Import Bedrock : cuisson en clés d'un canal dont une valeur est une expression {@link Molang} du temps. */
final class BedrockSampler {

    private BedrockSampler() {}

    /** Une clé avant évaluation : une expression par axe. */
    record Raw(Molang.Expr[] pre, Molang.Expr[] post, boolean curved) {
        boolean timed() {
            for (int axis = 0; axis < 3; axis++) {
                if (pre[axis].timed() || post[axis].timed()) {
                    return true;
                }
            }
            return false;
        }

        static double[] at(Molang.Expr[] e, double seconds) {
            return new double[] {e[0].at(seconds), e[1].at(seconds), e[2].at(seconds)};
        }
    }

    /**
     * Canal dont une valeur dépend du temps : la valeur jouée (chaque clé évaluée au temps courant, interpolation
     * linéaire entre deux clés) est échantillonnée à chaque tick sur la durée, puis réduite aux clés nécessaires.
     * {@code keysLeft} : clés que le clip peut encore recevoir ; le refus tombe avant de poser les clés d'un axe.
     */
    static int sampled(AnimClip clip, String bone, int group, TreeMap<Integer, Raw> raws, int given,
                       int[] keysLeft) {
        int length = Math.max(given, raws.lastKey());
        if (length < 1) {
            Raw first = raws.firstEntry().getValue();
            String source = "";
            for (int axis = 0; axis < 3; axis++) {
                source = first.post()[axis].timed() ? first.post()[axis].source() : source;
            }
            throw new DataException(Problem.of("bedrock_length_required",
                    Molang.show(source, Molang.SHOWN)));
        }
        double[][] values = new double[length + 1][];
        for (int tick = 0; tick <= length; tick++) {
            double time = tick / 20.0;
            Map.Entry<Integer, Raw> a = raws.floorEntry(tick);
            Map.Entry<Integer, Raw> b = raws.higherEntry(tick);
            if (a == null) {
                values[tick] = Raw.at(b.getValue().pre(), time);
            } else if (b == null || a.getKey() == tick) {
                values[tick] = Raw.at(a.getValue().post(), time);
            } else {
                double[] from = Raw.at(a.getValue().post(), time);
                double[] to = Raw.at(b.getValue().pre(), time);
                double u = (double) (tick - a.getKey()) / (b.getKey() - a.getKey());
                values[tick] = new double[] {from[0] + (to[0] - from[0]) * u, from[1] + (to[1] - from[1]) * u,
                        from[2] + (to[2] - from[2]) * u};
            }
        }
        for (int axis = 0; axis < 3; axis++) {
            int ch = group * 3 + axis;
            // Réduction axe par axe : un axe constant ne garde que ses deux extrémités.
            double[][] own = new double[length + 1][];
            for (int tick = 0; tick <= length; tick++) {
                own[tick] = new double[] {values[tick][axis]};
            }
            boolean[] keep = BezierBake.pick(own, BezierBake.tolerance(group, BezierBake.DEFAULT_TOLERANCE),
                    AnimJson.MAX_LENGTH);
            int kept = 0;
            for (int tick = 0; tick <= length; tick++) {
                kept += keep[tick] ? 1 : 0;
            }
            BedrockAnim.spend(keysLeft, kept);
            AnimCurve curve = clip.base().curve(bone, ch, true);
            for (int tick = 0; tick <= length; tick++) {
                if (keep[tick]) {
                    AnimCurve.Key k = curve.set(tick, BbAnim.sign(ch, false) * values[tick][axis]);
                    k.interp = AnimCurve.LINEAR;
                    k.handle = AnimCurve.AUTO;
                }
            }
            curve.recalc();
        }
        return length;
    }
}
