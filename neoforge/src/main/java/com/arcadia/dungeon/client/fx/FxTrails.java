package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxBindings;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxTrail;
import net.minecraft.world.entity.Entity;

/**
 * Calque traînée : ruban lumineux tourné vers la caméra, de la tête (maintenant) à la queue ({@code length} ticks plus
 * tôt), qui s'amincit et passe à la couleur de fin. Source {@code layer} : positions passées du calque lui-même,
 * recalculées depuis la ligne de temps (trajectoire, clés). Source {@code bone} : os du porteur, relevé à chaque tick
 * en jeu ({@link #record}, os au repos tourné avec le corps), ou posé par l'animation dans l'aperçu d'Animer
 * ({@link #sampler}). Sans porteur ni aperçu, le ruban suit le calque. Champs de travail : rien n'est alloué.
 */
public final class FxTrails {

    /** Positions passées d'un os dans l'aperçu d'Animer (blocs, origine au pied du mannequin). */
    public interface BoneSampler {
        /** Pivot de l'os {@code bone} il y a {@code ago} ticks dans {@code out} ; faux s'il manque. */
        boolean point(String bone, float ago, double[] out);
    }

    /** Échantillonneur de l'aperçu d'Animer, posé le temps d'un dessin ({@link FxPreview#bones}). */
    static BoneSampler sampler;
    /** Fraction du tick en cours, posée par {@link DataFx#render}. */
    static float partial;
    /** Œil de l'aperçu de l'Atelier (l'origine de son lot n'est pas la caméra), posé le temps d'un dessin. */
    static boolean eye;
    static double eyeX;
    static double eyeY;
    static double eyeZ;
    private static final double[] P = new double[3 * (FxTrail.MAX_SAMPLES + 1)];
    private static final double[] Q = new double[3];
    private static final double[] R = new double[3];

    private FxTrails() {}

    /** Ruban du calque à l'instant {@code t} de son exemplaire ; {@code width} : largeur de tête. */
    static void draw(FxInstance fx, FxLayer layer, float t, float width, int argb, FxDraw draw) {
        FxTrail trail = layer.trail;
        int n = Math.max(4, Math.round(trail.segments() * Math.max(0.5f, fx.lod)));
        float step = trail.length() / (float) n;
        int bone = boneSource(fx, trail);
        if (bone > 0 && !bonePoint(fx, trail, 0, bone == 2)) {
            // Os absent du modèle : le ruban suit le calque.
            bone = 0;
        }
        int count = 0;
        for (int k = 0; k <= n; k++) {
            float ago = k * step;
            if (bone > 0) {
                if (!bonePoint(fx, trail, ago, bone == 2)) {
                    break;
                }
                P[k * 3] = Q[0];
                P[k * 3 + 1] = Q[1];
                P[k * 3 + 2] = Q[2];
            } else {
                DataFxDraw.place(fx, layer, Math.max(0, t - ago));
                P[k * 3] = DataFxDraw.px;
                P[k * 3 + 1] = DataFxDraw.py;
                P[k * 3 + 2] = DataFxDraw.pz;
            }
            count = k + 1;
            if (bone == 0 && t - ago <= 0) {
                break;
            }
        }
        ribbon(count, n, width, argb, trail, draw);
    }

    /** 0 : le calque ; 1 : l'os relevé en jeu ; 2 : l'os de l'aperçu d'Animer. */
    private static int boneSource(FxInstance fx, FxTrail trail) {
        if (!trail.followsBone()) {
            return 0;
        }
        if (sampler != null) {
            return 2;
        }
        return fx.trailCount > 0 ? 1 : 0;
    }

    /** Point de l'os il y a {@code ago} ticks dans {@link #Q} ; faux au-delà de ce qui est connu. */
    private static boolean bonePoint(FxInstance fx, FxTrail trail, float ago, boolean preview) {
        if (preview) {
            if (!sampler.point(trail.bone(), ago, Q)) {
                return false;
            }
            Q[1] += FxPreview.DEPTH;
            return true;
        }
        // Tête : l'os à l'instant de l'image ; puis l'historique, un relevé par tick.
        Entity owner = fx.trailOwner;
        float a = ago;
        if (owner != null && !owner.isRemoved()) {
            if (a <= partial) {
                FxAnchor.resolve(FxBindings.BONE + trail.bone(), owner, fx.x, fx.y, fx.z, partial);
                double k = partial <= 0 ? 0 : a / partial;
                history(fx, 0, R);
                Q[0] = FxAnchor.x + (R[0] - FxAnchor.x) * k;
                Q[1] = FxAnchor.y + (R[1] - FxAnchor.y) * k;
                Q[2] = FxAnchor.z + (R[2] - FxAnchor.z) * k;
                return true;
            }
            a -= partial;
        }
        int j = (int) a;
        if (j + 1 >= fx.trailCount) {
            if (j < fx.trailCount) {
                history(fx, j, Q);
                return true;
            }
            return false;
        }
        double f = a - j;
        history(fx, j, Q);
        history(fx, j + 1, R);
        Q[0] += (R[0] - Q[0]) * f;
        Q[1] += (R[1] - Q[1]) * f;
        Q[2] += (R[2] - Q[2]) * f;
        return true;
    }

    /** Relevé {@code back} ticks avant le dernier. */
    private static void history(FxInstance fx, int back, double[] out) {
        int slots = fx.trailHistory.length / 3;
        int i = Math.floorMod(fx.trailHead - back, slots) * 3;
        out[0] = fx.trailHistory[i];
        out[1] = fx.trailHistory[i + 1];
        out[2] = fx.trailHistory[i + 2];
    }

    /**
     * Un tick de jeu : relève l'os de la première traînée d'os de l'effet sur son porteur (suivi, sinon le lanceur).
     * Sans porteur, rien n'est relevé et le ruban suit le calque.
     */
    static void record(FxInstance fx, FxLayer layer) {
        if (layer.type != FxLayerType.TRAIL || !layer.trail.followsBone()) {
            return;
        }
        if (fx.trailOwner == null) {
            fx.trailOwner = fx.follow != null ? fx.follow : fx.casterId == null ? null : FxBinds.entity(fx.casterId);
            if (fx.trailOwner == null) {
                return;
            }
        }
        if (fx.trailOwner.isRemoved()) {
            return;
        }
        FxAnchor.resolve(FxBindings.BONE + layer.trail.bone(), fx.trailOwner, fx.x, fx.y, fx.z, 1);
        int slots = fx.trailHistory.length / 3;
        fx.trailHead = (fx.trailHead + 1) % slots;
        int i = fx.trailHead * 3;
        fx.trailHistory[i] = FxAnchor.x;
        fx.trailHistory[i + 1] = FxAnchor.y;
        fx.trailHistory[i + 2] = FxAnchor.z;
        fx.trailCount = Math.min(slots, fx.trailCount + 1);
    }

    /** Ruban par {@code count} points de {@link #P} : côtés tournés vers la caméra, largeur et couleur dégradées. */
    private static void ribbon(int count, int n, float width, int argb, FxTrail trail, FxDraw draw) {
        if (count < 2 || width <= 0) {
            return;
        }
        int end = trail.colorEnd() == 0 ? argb : trail.colorEnd();
        double sx0 = 0, sy0 = 0, sz0 = 0;
        for (int k = 0; k < count; k++) {
            int a = Math.max(0, k - 1) * 3;
            int b = Math.min(count - 1, k + 1) * 3;
            double dx = P[b] - P[a];
            double dy = P[b + 1] - P[a + 1];
            double dz = P[b + 2] - P[a + 2];
            double cx = (eye ? eyeX : draw.cameraX()) - P[k * 3];
            double cy = (eye ? eyeY : draw.cameraY()) - P[k * 3 + 1];
            double cz = (eye ? eyeZ : draw.cameraZ()) - P[k * 3 + 2];
            // Côté : direction du ruban × direction de la caméra.
            double sx = dy * cz - dz * cy;
            double sy = dz * cx - dx * cz;
            double sz = dx * cy - dy * cx;
            double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
            float along = k / (float) n;
            double half = width * (1 + (trail.widthEnd() - 1) * along) / 2;
            if (len < 1e-6) {
                sx = sx0;
                sy = sy0;
                sz = sz0;
            } else {
                sx = sx / len * half;
                sy = sy / len * half;
                sz = sz / len * half;
            }
            if (k > 0) {
                int p = (k - 1) * 3;
                int q = k * 3;
                float mid = (k - 0.5f) / n;
                int color = FxColors.withAlpha(lerp(argb, end, mid), 1 - trail.fade() * mid);
                draw.quad(P[p] - sx0, P[p + 1] - sy0, P[p + 2] - sz0, P[p] + sx0, P[p + 1] + sy0, P[p + 2] + sz0,
                        P[q] + sx, P[q + 1] + sy, P[q + 2] + sz, P[q] - sx, P[q + 1] - sy, P[q + 2] - sz,
                        FxAtlas.HALO, 0, 1, 0.5f, 0.5f, color, 0.6f);
            }
            sx0 = sx;
            sy0 = sy;
            sz0 = sz;
        }
    }

    /** Mélange de deux couleurs ARGB. */
    private static int lerp(int a, int b, float k) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int ca = a >>> shift & 0xFF;
            int cb = b >>> shift & 0xFF;
            out |= Math.round(ca + (cb - ca) * k) << shift;
        }
        return out;
    }
}
