package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.fx.FxPreview;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Vector3f;

/**
 * Aperçu en situation du mode Effets : le modèle ouvert est le lanceur, une cible d'aperçu se pose au sol devant lui
 * et se tire à la souris dans la vue (projectiles et trajectoires « vers la cible », annonces liées à la portée).
 * La cible est un repère dessiné par-dessus la vue (anneau au sol, silhouette, trait depuis le lanceur) ; sa position
 * vit dans {@link FxPreview}, gardée d'un écran à l'autre.
 */
final class AtelierFxStage {

    private static final int PICK = 10;
    private static final int RING = 20;
    /** Position par défaut de la cible : six blocs devant le lanceur. */
    static final double DEFAULT_Z = 6;
    private final AtelierFx fx;
    private final AtelierScreen s;
    private final Vector3f origin = new Vector3f();
    private final Vector3f dir = new Vector3f();

    AtelierFxStage(AtelierFx fx) {
        this.fx = fx;
        this.s = fx.s;
    }

    /** Allume ou éteint la cible ; allumée sans position, elle revient devant le lanceur. */
    static void toggle(boolean on) {
        double x = FxPreview.targetX(), z = FxPreview.targetZ();
        if (on && x == 0 && z == 0) {
            z = DEFAULT_Z;
        }
        FxPreview.target(on, x, z);
    }

    /** Point de la vue en pixels de l'écran, {@code null} derrière la caméra (blocs → repère de l'Atelier). */
    private float[] project(double bx, double by, double bz) {
        return s.camera.project((float) bx * 16, (float) by * 16, (float) bz * 16);
    }

    /** Repère de la cible : anneau au sol, silhouette d'un bloc et demi, trait pointillé depuis le lanceur. */
    void overlay(GuiGraphics g) {
        if (!FxPreview.hasTarget()) {
            return;
        }
        double tx = FxPreview.targetX(), tz = FxPreview.targetZ();
        int ring = AtelierTheme.alpha(AtelierTheme.DANGER, 0.9f);
        float[] prev = null;
        for (int k = 0; k <= RING; k++) {
            double a = k * Math.PI * 2 / RING;
            float[] p = project(tx + Math.cos(a) * 0.55, 0.02, tz + Math.sin(a) * 0.55);
            if (p != null && prev != null) {
                AtelierFxUi.line(g, prev[0], prev[1], p[0], p[1], 1.4f, ring);
            }
            prev = p;
        }
        float[] foot = project(tx, 0, tz);
        float[] head = project(tx, 1.8, tz);
        float[] chest = project(tx, 1.2, tz);
        if (foot != null && head != null) {
            AtelierFxUi.line(g, foot[0], foot[1], head[0], head[1], 2.2f, ring);
            float r = Math.max(3, Math.abs(head[1] - foot[1]) * 0.12f);
            g.fill(Math.round(head[0] - r), Math.round(head[1] - r), Math.round(head[0] + r), Math.round(head[1] + r),
                    ring);
        }
        if (chest != null) {
            float[] arms = project(tx + 0.45, 1.2, tz);
            float[] arms2 = project(tx - 0.45, 1.2, tz);
            if (arms != null && arms2 != null) {
                AtelierFxUi.line(g, arms[0], arms[1], arms2[0], arms2[1], 1.6f, ring);
            }
            float[] from = project(0, 1.2, 0);
            if (from != null) {
                // Trait pointillé lanceur → cible.
                for (int k = 0; k < 16; k += 2) {
                    float a = k / 16f, b = (k + 1) / 16f;
                    AtelierFxUi.line(g, from[0] + (chest[0] - from[0]) * a, from[1] + (chest[1] - from[1]) * a,
                            from[0] + (chest[0] - from[0]) * b, from[1] + (chest[1] - from[1]) * b, 1,
                            AtelierTheme.alpha(AtelierTheme.AMBER, 0.5f));
                }
            }
            String label = s.t("fx.target.label") + "  " + AtelierBars.trim((float) Math.sqrt(tx * tx + tz * tz));
            // Au-dessus de la tête (la poignée) : ni sur les bras ni sur la poignée.
            int lx = Math.round(chest[0]) - s.font().width(label) / 2;
            int ly = head != null && foot != null ? Math.round(head[1] - Math.max(3, Math.abs(head[1] - foot[1]) * 0.12f))
                    - 11 : Math.round(chest[1]) - 4;
            g.drawString(s.font(), label, lx, ly, AtelierTheme.TEXT, true);
        }
    }

    /** Clic gauche dans la vue : prend la cible si elle est sous la souris et la tire au sol ; faux sinon. */
    boolean press(double mx, double my) {
        if (!FxPreview.hasTarget()) {
            return false;
        }
        double tx = FxPreview.targetX(), tz = FxPreview.targetZ();
        boolean hit = false;
        for (double y = 0; y <= 1.8 && !hit; y += 0.3) {
            float[] p = project(tx, y, tz);
            hit = p != null && (p[0] - mx) * (p[0] - mx) + (p[1] - my) * (p[1] - my) < PICK * PICK;
        }
        if (!hit) {
            return false;
        }
        fx.begin((x, y) -> {
            s.camera.ray(x, y, origin, dir);
            if (Math.abs(dir.y) < 1e-5f) {
                return;
            }
            float k = -origin.y / dir.y;
            if (k < 0) {
                return;
            }
            FxPreview.target(true, (origin.x + dir.x * k) / 16, (origin.z + dir.z * k) / 16);
        });
        return true;
    }
}
