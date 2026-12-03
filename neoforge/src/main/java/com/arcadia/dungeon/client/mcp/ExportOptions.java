package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.core.anim.BezierBake;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.google.gson.JsonObject;

/** Réglages facultatifs de l'outil {@code atelier_export}. */
final class ExportOptions {

    /** Tolérance de cuisson des courbes de Bézier en clés, pour l'export d'animations Bedrock. */
    static final String BEZIER = "bezier_tolerance";
    static final double BEZIER_MIN = 0.001;
    static final double BEZIER_MAX = 5.0;

    private ExportOptions() {}

    static McpSchema bezier() {
        return McpSchema.number("Only for 'bedrock_animation': largest gap allowed between a Bezier curve of the"
                + " clip and the baked keys that replace it, in degrees (rotation) or pixels (position); a scale is"
                + " judged " + (int) BezierBake.SCALE_DIVIDER + " times finer. Smaller: closer to the curve, more"
                + " keys. Default " + BezierBake.DEFAULT_TOLERANCE + ".", BEZIER_MIN, BEZIER_MAX);
    }

    /** Tolérance demandée, ramenée dans les bornes ; la constante du mod si elle n'est pas donnée. */
    static double bezier(JsonObject args) {
        double asked = McpKit.number(args, BEZIER, BezierBake.DEFAULT_TOLERANCE);
        return Double.isFinite(asked) ? Math.max(BEZIER_MIN, Math.min(BEZIER_MAX, asked))
                : BezierBake.DEFAULT_TOLERANCE;
    }
}
