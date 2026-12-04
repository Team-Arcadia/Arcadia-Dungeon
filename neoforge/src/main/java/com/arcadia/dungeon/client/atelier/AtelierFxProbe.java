package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.fx.FxPreview;

/**
 * Repères d'écran du mode Effets pour l'auto-test (dernière image) : poignées de trajectoire et cible d'aperçu, que
 * l'auto-test tire ensuite par de vrais événements souris.
 */
public final class AtelierFxProbe {

    private AtelierFxProbe() {}

    /** Poignée {@code i} de la trajectoire du calque choisi, {@code null} si elle n'est pas à l'écran. */
    public static int[] handle(AtelierScreen s, int i) {
        float[] p = s.fx.props.path.handleScreen(i);
        return p == null ? null : new int[] {Math.round(p[0]), Math.round(p[1])};
    }

    /** Milieu de la silhouette de la cible d'aperçu, {@code null} sans cible. */
    public static int[] target(AtelierScreen s) {
        if (!FxPreview.hasTarget()) {
            return null;
        }
        float[] p = s.camera.project((float) FxPreview.targetX() * 16, 0.9f * 16, (float) FxPreview.targetZ() * 16);
        return p == null ? null : new int[] {Math.round(p[0]), Math.round(p[1])};
    }

    /** Milieu du panneau {@code slot} du mode Effets (2 : Propriétés). */
    public static int[] panel(AtelierScreen s, int slot) {
        return new int[] {s.px[slot] + s.pw[slot] / 2, s.py[slot] + s.ph[slot] / 2};
    }

    /** Point de la vue où tomberait le sol à {@code (x, z)} blocs, {@code null} hors champ. */
    public static int[] ground(AtelierScreen s, double x, double z) {
        float[] p = s.camera.project((float) x * 16, 0, (float) z * 16);
        return p == null ? null : new int[] {Math.round(p[0]), Math.round(p[1])};
    }
}
