package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxZone;

/**
 * Dessin d'un calque zone (annonce d'attaque) dans le plan du calque, autour du point placé par
 * {@link DataFxDraw#place} : fond pâle, part remplie, front de remplissage et liseré, aux dimensions exactes (le bord
 * extérieur tombe sur la taille, le liseré est en dedans). Cercle et cône par découpes en éventail, ligne en
 * rectangles. Teinte unie (centre de la case lumineuse de l'atlas) ; rien n'est alloué.
 */
final class FxZones {

    /** Hauteur au-dessus du sol, contre le scintillement avec les blocs. */
    private static final double LIFT = 0.04;
    /** Épaisseur du front de remplissage, en blocs. */
    private static final float FRONT = 0.1f;
    // Opacités relatives : fond (multiplié par base), rempli, front et liseré.
    private static final float FILL = 0.5f;
    private static final float CORE = 0.25f;

    private FxZones() {}

    static void draw(FxZone zone, float lod, float size, float width, float progress, int argb, FxDraw draw) {
        if (size <= 0.01f || (argb >>> 24) == 0) {
            return;
        }
        float p = Math.max(0, Math.min(1, progress));
        int base = FxColors.withAlpha(argb, zone.base() * 0.6f);
        int fill = FxColors.withAlpha(argb, FILL);
        if (zone.form().equals("line")) {
            line(size, Math.max(0.05f, width), zone.edge(), p, argb, base, fill, draw);
            return;
        }
        boolean cone = zone.form().equals("cone");
        float half = cone ? (float) Math.toRadians(zone.angle() / 2) : (float) Math.PI;
        int n = Math.max(cone ? 4 : 12, Math.round(zone.segments() * Math.max(0.35f, lod)));
        float r0 = zone.inner() * size;
        float edge = Math.min(zone.edge(), size - r0);
        float rf = r0 + (size - r0) * p;
        float front = Math.min(FRONT, rf - r0);
        for (int i = 0; i < n; i++) {
            float a0 = -half + 2 * half * i / n;
            float a1 = -half + 2 * half * (i + 1) / n;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            if (p < 1) {
                band(c0, s0, c1, s1, rf, size, base, 0, draw);
            }
            if (p > 0) {
                band(c0, s0, c1, s1, r0, rf, fill, 0, draw);
                if (p < 1 && front > 0) {
                    band(c0, s0, c1, s1, rf - front, rf, argb, CORE, draw);
                }
            }
            if (edge > 0) {
                band(c0, s0, c1, s1, size - edge, size, argb, CORE, draw);
            }
        }
        if (cone && edge > 0 && zone.angle() < 360) {
            side(-half, r0, size, edge, 1, argb, draw);
            side(half, r0, size, edge, -1, argb, draw);
        }
    }

    /** Morceau d'anneau entre deux rayons, sur une découpe (angles par leurs cosinus et sinus). */
    private static void band(float c0, float s0, float c1, float s1, float r0, float r1, int argb, float core,
                             FxDraw draw) {
        if (r1 - r0 <= 1e-3f) {
            return;
        }
        draw.quad(x(c0, s0, r0), y(c0, s0, r0), z(c0, s0, r0), x(c0, s0, r1), y(c0, s0, r1), z(c0, s0, r1),
                x(c1, s1, r1), y(c1, s1, r1), z(c1, s1, r1), x(c1, s1, r0), y(c1, s1, r0), z(c1, s1, r0),
                FxAtlas.HALO, 0.5f, 0.5f, 0.5f, 0.5f, argb, core);
    }

    /** Côté droit d'un cône, liseré tourné vers l'intérieur ({@code inward} : sens des angles vers le dedans). */
    private static void side(float a, float r0, float r1, float edge, int inward, int argb, FxDraw draw) {
        float c = (float) Math.cos(a);
        float s = (float) Math.sin(a);
        // Pas vers l'intérieur, perpendiculaire au côté, dans le plan (axes u, v).
        float oc = -s * inward * edge;
        float os = c * inward * edge;
        draw.quad(x(c, s, r0), y(c, s, r0), z(c, s, r0), x(c, s, r1), y(c, s, r1), z(c, s, r1),
                x(c, s, r1) + DataFxDraw.ux * oc + DataFxDraw.vx * os,
                y(c, s, r1) + DataFxDraw.uy * oc + DataFxDraw.vy * os,
                z(c, s, r1) + DataFxDraw.uz * oc + DataFxDraw.vz * os,
                x(c, s, r0) + DataFxDraw.ux * oc + DataFxDraw.vx * os,
                y(c, s, r0) + DataFxDraw.uy * oc + DataFxDraw.vy * os,
                z(c, s, r0) + DataFxDraw.uz * oc + DataFxDraw.vz * os,
                FxAtlas.HALO, 0.5f, 0.5f, 0.5f, 0.5f, argb, CORE);
    }

    /** Ligne vers l'avant (axe u), large de {@code width} (axe v) : fond, rempli, front, quatre liserés. */
    private static void line(float length, float width, float edgeSize, float p, int argb, int base, int fill,
                             FxDraw draw) {
        float hw = width / 2;
        float edge = Math.min(edgeSize, Math.min(hw, length / 2));
        float lf = length * p;
        if (p < 1) {
            rect(lf, length, -hw, hw, base, 0, draw);
        }
        if (p > 0) {
            rect(0, lf, -hw, hw, fill, 0, draw);
            if (p < 1) {
                rect(Math.max(0, lf - FRONT), lf, -hw, hw, argb, CORE, draw);
            }
        }
        if (edge > 0) {
            rect(0, length, -hw, -hw + edge, argb, CORE, draw);
            rect(0, length, hw - edge, hw, argb, CORE, draw);
            rect(length - edge, length, -hw + edge, hw - edge, argb, CORE, draw);
            rect(0, edge, -hw + edge, hw - edge, argb, CORE, draw);
        }
    }

    /** Rectangle de {@code f0} à {@code f1} vers l'avant, de {@code l0} à {@code l1} sur le côté. */
    private static void rect(float f0, float f1, float l0, float l1, int argb, float core, FxDraw draw) {
        if (f1 - f0 <= 1e-3f || l1 - l0 <= 1e-3f) {
            return;
        }
        draw.quad(px(f0, l0), py(f0, l0), pz(f0, l0), px(f1, l0), py(f1, l0), pz(f1, l0), px(f1, l1), py(f1, l1),
                pz(f1, l1), px(f0, l1), py(f0, l1), pz(f0, l1), FxAtlas.HALO, 0.5f, 0.5f, 0.5f, 0.5f, argb, core);
    }

    private static double px(float f, float l) {
        return DataFxDraw.px + DataFxDraw.ux * f + DataFxDraw.vx * l;
    }

    private static double py(float f, float l) {
        return DataFxDraw.py + LIFT + DataFxDraw.uy * f + DataFxDraw.vy * l;
    }

    private static double pz(float f, float l) {
        return DataFxDraw.pz + DataFxDraw.uz * f + DataFxDraw.vz * l;
    }

    private static double x(float c, float s, float r) {
        return DataFxDraw.px + (DataFxDraw.ux * c + DataFxDraw.vx * s) * r;
    }

    private static double y(float c, float s, float r) {
        return DataFxDraw.py + LIFT + (DataFxDraw.uy * c + DataFxDraw.vy * s) * r;
    }

    private static double z(float c, float s, float r) {
        return DataFxDraw.pz + (DataFxDraw.uz * c + DataFxDraw.vz * s) * r;
    }
}
