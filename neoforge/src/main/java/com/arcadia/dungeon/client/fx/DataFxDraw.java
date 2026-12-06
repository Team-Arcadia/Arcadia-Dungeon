package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxImage;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxProp;

/**
 * Dessin d'un calque d'effet en données à un instant donné, avec les primitives de {@link FxDraw} : anneaux, runes,
 * polygones et étoiles, glyphes d'un texte, motif peint ({@link FxMotifPass}), onde, faisceau, sphère, colonne, arc,
 * éclair, lueur. Position et repère du plan dans des champs de travail (thread de rendu seul) : rien n'est alloué.
 */
final class DataFxDraw {

    /** Position du calque (monde), calculée par {@link #place}. */
    static double px;
    static double py;
    static double pz;
    /**
     * Échelle liée au contexte du calque placé ({@link FxLayer#fit} : rayon ou portée de l'action, repli 1),
     * calculée par {@link #place} ; elle multiplie la taille et la trajectoire.
     */
    static float fit = 1;
    // Repère du plan : normale n, axes u et v (rotation comprise).
    private static float nx;
    private static float ny;
    private static float nz;
    static float ux;
    static float uy;
    static float uz;
    static float vx;
    static float vy;
    static float vz;
    private static final double[] ARC = new double[3 * 33];
    /** Cap du calque (regard du lanceur, ou tangente de sa trajectoire orientée), calculé par {@link #place}. */
    static float hx;
    static float hz = 1;

    private DataFxDraw() {}

    /**
     * Position du calque : origine de l'effet décalée à droite, en haut et devant le lanceur, puis le long de sa
     * trajectoire s'il en a une ({@link FxPaths}).
     */
    static void place(FxInstance fx, FxLayer layer, float t) {
        // Contexte du jeu : une trajectoire s'allonge jusqu'à la portée (la taille reste), sinon la taille suit.
        float scale = fit(fx, layer);
        fit = layer.path == null ? scale : 1;
        float right = layer.prop(FxProp.X, t);
        float front = layer.prop(FxProp.Z, t);
        // Droite du regard : (-dz, 0, dx) avec un regard (dx, 0, dz).
        px = fx.x - fx.dz * right + fx.dx * front;
        py = fx.y + layer.prop(FxProp.Y, t);
        pz = fx.z + fx.dx * right + fx.dz * front;
        hx = fx.dx;
        hz = fx.dz;
        if (layer.path != null) {
            FxPaths.offset(fx, layer, t);
            // Une courbe tirée jusqu'à la cible du jeu a déjà sa longueur : l'échelle du contexte ne s'y ajoute pas.
            float k = layer.path.target && fx.hasTarget ? 1 : scale;
            px += FxPaths.ox * k;
            py += FxPaths.oy * k;
            pz += FxPaths.oz * k;
            if (FxPaths.headed) {
                hx = FxPaths.hx;
                hz = FxPaths.hz;
            }
        }
    }

    /**
     * Échelle du contexte pour ce calque : rayon ou portée de l'action rapportés à la mesure posée du calque
     * ({@link FxLayer#fitScale}), 1 quand le jeu ne les a pas donnés.
     */
    static float fit(FxInstance fx, FxLayer layer) {
        return switch (layer.fit) {
            case "radius" -> layer.fitScale(fx.ctxRadius);
            case "range" -> layer.fitScale(fx.ctxRange);
            default -> 1;
        };
    }

    /** Repère du plan du calque, tourné de {@code degrees} dans ce plan. */
    private static void basis(FxInstance fx, FxLayer layer, float degrees, FxDraw draw) {
        double r = Math.toRadians(degrees);
        float cos = (float) Math.cos(r);
        float sin = (float) Math.sin(r);
        float ax;
        float ay;
        float az;
        float bx;
        float by;
        float bz;
        switch (layer.plane) {
            case WALL -> {
                nx = hx;
                ny = 0;
                nz = hz;
                ax = -hz;
                ay = 0;
                az = hx;
                bx = 0;
                by = 1;
                bz = 0;
            }
            case CAMERA -> {
                float cx = (float) (draw.cameraX() - px);
                float cy = (float) (draw.cameraY() - py);
                float cz = (float) (draw.cameraZ() - pz);
                float len = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                nx = len > 1e-4f ? cx / len : 0;
                ny = len > 1e-4f ? cy / len : 1;
                nz = len > 1e-4f ? cz / len : 0;
                ax = draw.left().x;
                ay = draw.left().y;
                az = draw.left().z;
                bx = draw.up().x;
                by = draw.up().y;
                bz = draw.up().z;
            }
            default -> {
                nx = 0;
                ny = 1;
                nz = 0;
                // Au sol, l'axe de départ suit le regard du lanceur.
                ax = hx;
                ay = 0;
                az = hz;
                bx = -hz;
                by = 0;
                bz = hx;
            }
        }
        ux = ax * cos + bx * sin;
        uy = ay * cos + by * sin;
        uz = az * cos + bz * sin;
        vx = bx * cos - ax * sin;
        vy = by * cos - ay * sin;
        vz = bz * cos - az * sin;
    }

    /** Alpha de halo encore permis à cette instance pour l'image en cours (remis à zéro par {@code DataFx.render}). */
    static float lightLeft = FxEffectLimits.MAX_LIGHT_ALPHA;

    /**
     * Halo de lumière : taille bornée, somme d'alpha bornée par instance, atténué quand la caméra est dans le halo
     * (sinon le quad face caméra couvrirait tout le champ).
     */
    private static void light(float size, float alpha, int argb, FxDraw draw) {
        size = FxEffectLimits.lightSize(size);
        double dx = px - draw.cameraX();
        double dy = py - draw.cameraY();
        double dz = pz - draw.cameraZ();
        alpha *= FxEffectLimits.lightFade((float) Math.sqrt(dx * dx + dy * dy + dz * dz), size);
        alpha = Math.min(alpha, lightLeft);
        if (alpha <= 0.002f) {
            return;
        }
        lightLeft -= alpha;
        draw.halo(px, py, pz, size, FxColors.withAlpha(argb, alpha));
    }

    static void layer(FxInstance fx, FxLibrary.Compiled compiled, FxLayer layer, int copy, float t, int argb,
                      FxDraw draw) {
        if ((argb >>> 24) == 0) {
            return;
        }
        place(fx, layer, t);
        float size = layer.prop(FxProp.SIZE, t) * fit;
        float width = layer.prop(FxProp.WIDTH, t);
        float progress = layer.prop(FxProp.PROGRESS, t);
        float height = layer.prop(FxProp.HEIGHT, t);
        long seed = fx.seed ^ (long) compiled.effect.seed() * 0x9E3779B9L ^ (long) layer.seed * 31 + copy;
        basis(fx, layer, layer.prop(FxProp.ROTATION, t), draw);
        switch (layer.type) {
            case RING -> ring(layer, fx.lod, size, width, progress, argb, draw);
            case RUNES -> runes(layer.params.count(), null, size, width, progress, seed, argb, draw);
            case GLYPHS -> runes(layer.params.text().length(), layer.params.text(), size, width, progress, seed,
                    argb, draw);
            case POLYGON -> polygon(layer.params.sides(), layer.params.step(), size, width, progress, argb, draw);
            case MOTIF -> FxMotifPass.add(compiled.motif(layer.params.motif()), (float) (px - draw.cameraX()),
                    (float) (py + (layer.plane == FxLayer.Plane.GROUND ? 0.03 : 0) - draw.cameraY()),
                    (float) (pz - draw.cameraZ()), ux * size, uy * size, uz * size, vx * size, vy * size,
                    vz * size, argb);
            case WAVE -> draw.shockRing(px, py, pz, size, argb, seed);
            case BEAM -> draw.beam(px, py, pz, px + dirX() * height, py + dirY() * height, pz + dirZ() * height,
                    width, argb);
            case SPHERE -> sphere(layer.params.mode(), size, progress, seed, argb, draw);
            case COLUMN -> draw.column(px, py, pz, width, height, switch (layer.params.mode()) {
                case "beam" -> FxDraw.BEAM;
                case "electric" -> FxDraw.ELECTRIC;
                default -> FxDraw.FLAME;
            }, seed, argb);
            case ARC -> arc(layer.params.segments(), layer.params.sweep(), size, width, progress, seed, argb, draw);
            case LIGHTNING -> draw.lightning(px, py, pz, px + dirX() * height, py + dirY() * height,
                    pz + dirZ() * height, seed ^ (long) (t / 2), layer.params.segments(),
                    Math.abs(height) / layer.params.segments() * 0.8f, width, argb, 2);
            case LIGHT -> light(size, Math.min(1, layer.prop(FxProp.INTENSITY, t)), argb, draw);
            case IMAGE -> image(compiled, layer, t, size, argb, draw);
            case TRAIL -> FxTrails.draw(fx, layer, t, width, argb, draw);
            case SHAPE -> FxShapes.draw(fx, compiled, layer, t, px, py, pz, hx, hz, argb, draw);
            case MODEL -> FxModelPass.add(layer, t, px, py, pz, hx, hz, argb, draw);
            case ZONE -> FxZones.draw(layer.zone, fx.lod, size, width, progress, argb, draw);
            case DISTORT -> {
                // Aucun quad : une source pour la passe d'écran (onde : rayon x progression ; chaleur : disque).
                boolean heat = "heat".equals(layer.params.mode());
                FxDistort.add((float) (px - draw.cameraX()), (float) (py - draw.cameraY()),
                        (float) (pz - draw.cameraZ()), heat ? size : size * progress, width * fit,
                        Math.min(1, layer.prop(FxProp.INTENSITY, t)) * (argb >>> 24) / 255f, heat,
                        layer.plane == FxLayer.Plane.GROUND);
                if (FxDistort.hint) {
                    ring(layer, 1, heat ? size : size * progress, 0.035f, 1, 0x60A8D8FF, draw);
                }
            }
            default -> { }
        }
    }

    /**
     * Image d'un calque image : case de l'atlas ou motif peint, image de la planche à cet instant (à {@code fps}, ou
     * étalée sur la durée du calque), dans le plan du calque, à l'endroit.
     */
    private static void image(FxLibrary.Compiled compiled, FxLayer layer, float t, float size, int argb,
                              FxDraw draw) {
        FxImage img = layer.image;
        net.minecraft.resources.ResourceLocation texture;
        float u0;
        float v0;
        float du;
        float dv;
        if (img.motif() >= 0) {
            texture = compiled.motif(img.motif());
            int f = img.frame(t, t / Math.max(1, layer.span()), 0);
            du = 1f / img.cols();
            dv = 1f / img.rows();
            u0 = (f % img.cols()) * du;
            v0 = (f / img.cols()) * dv;
        } else {
            texture = FxAtlas.TEXTURE;
            int cell = img.cell();
            u0 = FxAtlas.u0(cell);
            v0 = FxAtlas.v0(cell);
            du = FxAtlas.u1(cell) - u0;
            dv = FxAtlas.v1(cell) - v0;
        }
        // Axes u (droite de l'image) et v (bas de l'image) : à l'endroit face à la caméra ou au mur.
        float sign = layer.plane == FxLayer.Plane.GROUND ? 1 : -1;
        FxMotifPass.add(texture, img.additive(), (float) (px - draw.cameraX()),
                (float) (py + (layer.plane == FxLayer.Plane.GROUND ? 0.03 : 0) - draw.cameraY()),
                (float) (pz - draw.cameraZ()), sign * ux * size, sign * uy * size, sign * uz * size,
                sign * vx * size, sign * vy * size, sign * vz * size, u0, v0, u0 + du, v0 + dv, argb);
    }

    /** Direction d'un faisceau ou d'un éclair : vers le haut, ou devant le lanceur pour un calque debout. */
    private static float dirX() {
        return ny > 0.5f ? 0 : nx;
    }

    private static float dirY() {
        return ny > 0.5f ? 1 : 0;
    }

    private static float dirZ() {
        return ny > 0.5f ? 0 : nz;
    }

    private static void ring(FxLayer layer, float lod, float radius, float width, float progress, int argb,
                             FxDraw draw) {
        int n = Math.max(12, Math.round(layer.params.segments() * lod));
        float drawn = n * progress;
        float keep = 1 - layer.params.dash();
        float half = width / 2;
        for (int i = 0; i < n && i < drawn; i++) {
            double a0 = Math.PI * 2 * i / n;
            double a1 = a0 + Math.PI * 2 / n * keep * Math.min(1, drawn - i);
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            float r0 = radius - half;
            float r1 = radius + half;
            draw.quad(x(c0, s0, r0), y(c0, s0, r0), z(c0, s0, r0), x(c0, s0, r1), y(c0, s0, r1), z(c0, s0, r1),
                    x(c1, s1, r1), y(c1, s1, r1), z(c1, s1, r1), x(c1, s1, r0), y(c1, s1, r0), z(c1, s1, r0),
                    FxAtlas.HALO, 0, 1, 0.5f, 0.5f, argb, 0.55f);
        }
    }

    private static double x(float c, float s, float r) {
        return px + (ux * c + vx * s) * r;
    }

    private static double y(float c, float s, float r) {
        return py + (uy * c + vy * s) * r;
    }

    private static double z(float c, float s, float r) {
        return pz + (uz * c + vz * s) * r;
    }

    /** Étoile {n/step} (polygone simple si {@code step} vaut 1), tracée arête par arête. */
    private static void polygon(int sides, int step, float radius, float width, float progress, int argb,
                                FxDraw draw) {
        float drawn = sides * progress;
        for (int i = 0; i < sides && i < drawn; i++) {
            double a0 = Math.PI * 2 * i / sides;
            double a1 = Math.PI * 2 * ((i + step) % sides) / sides;
            double x0 = x((float) Math.cos(a0), (float) Math.sin(a0), radius);
            double y0 = y((float) Math.cos(a0), (float) Math.sin(a0), radius);
            double z0 = z((float) Math.cos(a0), (float) Math.sin(a0), radius);
            double x1 = x((float) Math.cos(a1), (float) Math.sin(a1), radius);
            double y1 = y((float) Math.cos(a1), (float) Math.sin(a1), radius);
            double z1 = z((float) Math.cos(a1), (float) Math.sin(a1), radius);
            float part = Math.min(1, drawn - i);
            x1 = x0 + (x1 - x0) * part;
            y1 = y0 + (y1 - y0) * part;
            z1 = z0 + (z1 - z0) * part;
            line(x0, y0, z0, x1, y1, z1, width, argb, draw);
        }
    }

    /** Trait plat dans le plan du calque, de profil lumineux en travers. */
    private static void line(double x0, double y0, double z0, double x1, double y1, double z1, float width, int argb,
                             FxDraw draw) {
        float dx = (float) (x1 - x0);
        float dy = (float) (y1 - y0);
        float dz = (float) (z1 - z0);
        float cx = ny * dz - nz * dy;
        float cy = nz * dx - nx * dz;
        float cz = nx * dy - ny * dx;
        float len = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
        if (len < 1e-5f) {
            return;
        }
        float k = width / 2 / len;
        cx *= k;
        cy *= k;
        cz *= k;
        draw.quad(x0 - cx, y0 - cy, z0 - cz, x0 + cx, y0 + cy, z0 + cz, x1 + cx, y1 + cy, z1 + cz, x1 - cx,
                y1 - cy, z1 - cz, FxAtlas.HALO, 0, 1, 0.5f, 0.5f, argb, 0.55f);
    }

    /**
     * Runes posées en anneau, haut tourné vers l'extérieur : tirées de la graine, ou une par lettre d'un texte (les
     * espaces laissent un blanc ; la lettre choisit la rune et son miroir).
     */
    private static void runes(int count, String text, float radius, float size, float progress, long seed, int argb,
                              FxDraw draw) {
        float shown = count * progress;
        float h = size / 2;
        for (int i = 0; i < count && i < shown; i++) {
            int glyph;
            boolean mirror;
            if (text != null) {
                char c = text.charAt(i);
                if (c == ' ') {
                    continue;
                }
                glyph = c & 3;
                mirror = (c >> 2 & 1) == 1;
            } else {
                glyph = (int) (FxDraw.unit(seed, i) * 4) & 3;
                mirror = FxDraw.unit(seed, i + 101) > 0.5f;
            }
            double a = Math.PI * 2 * i / count;
            float c = (float) Math.cos(a);
            float s = (float) Math.sin(a);
            double cx = x(c, s, radius);
            double cy = y(c, s, radius);
            double cz = z(c, s, radius);
            // Tangente t et rayon r de la rune.
            float tx = (vx * c - ux * s) * h;
            float ty = (vy * c - uy * s) * h;
            float tz = (vz * c - uz * s) * h;
            float rx = (ux * c + vx * s) * h;
            float ry = (uy * c + vy * s) * h;
            float rz = (uz * c + vz * s) * h;
            float u0 = FxAtlas.glyphU(glyph);
            float v0 = FxAtlas.glyphV(glyph);
            float fade = Math.min(1, shown - i);
            draw.quad(cx - tx + rx, cy - ty + ry, cz - tz + rz, cx + tx + rx, cy + ty + ry, cz + tz + rz,
                    cx + tx - rx, cy + ty - ry, cz + tz - rz, cx - tx - rx, cy - ty - ry, cz - tz - rz,
                    FxAtlas.GLYPHS, mirror ? u0 + 0.5f : u0, mirror ? u0 : u0 + 0.5f, v0, v0 + 0.5f,
                    FxColors.withAlpha(argb, fade), 0.5f);
        }
    }

    private static void sphere(String mode, float radius, float progress, long seed, int argb, FxDraw draw) {
        switch (mode) {
            case "shield" -> draw.shield(px, py, pz, radius, false, 1 - progress, argb);
            case "hex" -> draw.shield(px, py, pz, radius, true, 1 - progress, argb);
            case "shock" -> draw.shockSphere(px, py, pz, radius, argb, seed);
            default -> FxVolume.sphere(draw, px, py, pz, radius, argb, FxColors.withAlpha(argb, 0.25f));
        }
    }

    /** Traînée le long d'un arc : la tête avance avec {@code progress}, la queue s'efface. */
    private static void arc(int segments, float sweep, float radius, float width, float progress, long seed, int argb,
                            FxDraw draw) {
        int points = Math.min(segments, 32) + 1;
        double head = Math.toRadians(sweep) * progress;
        double length = Math.toRadians(sweep) * Math.min(progress, 0.6f);
        for (int i = 0; i < points; i++) {
            double a = head - length * i / (points - 1);
            float c = (float) Math.cos(a);
            float s = (float) Math.sin(a);
            ARC[i * 3] = x(c, s, radius);
            ARC[i * 3 + 1] = y(c, s, radius);
            ARC[i * 3 + 2] = z(c, s, radius);
        }
        if (length > 1e-4) {
            draw.ribbon(ARC, points, width, width * 0.25f, argb, FxColors.withAlpha(argb, 0), 0, seed);
        }
    }
}
