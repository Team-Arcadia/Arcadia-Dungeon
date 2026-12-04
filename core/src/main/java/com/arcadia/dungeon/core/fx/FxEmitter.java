package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;

import java.util.List;

/**
 * Émetteur libre d'un calque de particules : forme d'où partent les particules (sa taille est la propriété animable
 * {@code size}, la hauteur d'une boîte {@code height}), direction (inclinaison et cap autour du lanceur) et
 * dispersion, variations de vitesse et de vie, frottement, rotation, taille, opacité et couleur sur la vie, rafale au
 * début de chaque exemplaire, orientation (face caméra, étirée selon la vitesse, à plat au sol). La vitesse, la vie,
 * la gravité et le débit restent ceux du calque ({@link FxParams}). Immuable.
 *
 * @param shape    forme de l'émetteur ({@link #SHAPES})
 * @param pitch    inclinaison de la direction, degrés (90 : vers le haut, 0 : à l'horizontale)
 * @param yaw      cap de la direction autour du lanceur, degrés (0 : devant, 90 : à droite)
 * @param spread   demi-angle de dispersion, degrés (180 : toutes directions) ; bord exact pour le cône
 * @param outward  part de la vitesse tournée vers l'extérieur de la forme (0 : direction seule)
 * @param speedVar variation de vitesse (0 à 1)
 * @param lifeVar  variation de vie (0 à 1)
 * @param drag     frottement : part de vitesse perdue par tick
 * @param spin     rotation, degrés par tick
 * @param spinVar  variation de la rotation (0 à 1 ; au-delà de 0, l'angle de départ est tiré)
 * @param sizeVar  variation de taille (0 à 1)
 * @param sizeEnd  taille en fin de vie, en part de la taille de départ
 * @param fadeIn   part de la vie pour apparaître
 * @param fadeOut  part de la vie pour s'effacer
 * @param colorEnd couleur ARGB en fin de vie, 0 : celle du départ
 * @param burst    particules lancées d'un coup au début de chaque exemplaire
 * @param facing   orientation ({@link #FACINGS})
 * @param stretch  allongement selon la vitesse (orientation {@code velocity})
 */
public record FxEmitter(String shape, float pitch, float yaw, float spread, float outward, float speedVar,
                        float lifeVar, float drag, float spin, float spinVar, float sizeVar, float sizeEnd,
                        float fadeIn, float fadeOut, int colorEnd, int burst, String facing, float stretch) {

    public static final List<String> SHAPES = List.of("point", "line", "circle", "disc", "sphere", "cone", "box");
    public static final List<String> FACINGS = List.of("camera", "velocity", "ground");
    public static final int MAX_BURST = 128;

    /** Réglages numériques (nom JSON, bornes, entier), dans l'ordre de l'éditeur. */
    public static final List<FxPresets.Param> NUMBERS = List.of(new FxPresets.Param("pitch", -90, 90, false),
            new FxPresets.Param("yaw", -180, 180, false), new FxPresets.Param("spread", 0, 180, false),
            new FxPresets.Param("outward", 0, 1, false), new FxPresets.Param("speed_var", 0, 1, false),
            new FxPresets.Param("life_var", 0, 1, false), new FxPresets.Param("drag", 0, 0.5f, false),
            new FxPresets.Param("spin", -45, 45, false), new FxPresets.Param("spin_var", 0, 1, false),
            new FxPresets.Param("size_var", 0, 1, false), new FxPresets.Param("size_end", 0, 4, false),
            new FxPresets.Param("fade_in", 0, 0.5f, false), new FxPresets.Param("fade_out", 0, 1, false),
            new FxPresets.Param("burst", 0, MAX_BURST, true), new FxPresets.Param("stretch", 0, 8, false));

    public static final FxEmitter DEFAULT = new FxEmitter("point", 90, 0, 30, 0, 0.3f, 0.3f, 0.05f, 0, 0, 0.3f, 1,
            0.1f, 0.5f, 0, 0, "camera", 2);

    public FxEmitter {
        shape = shape == null || !SHAPES.contains(shape) ? "point" : shape;
        facing = facing == null || !FACINGS.contains(facing) ? "camera" : facing;
        pitch = bound(pitch, "pitch");
        yaw = bound(yaw, "yaw");
        spread = bound(spread, "spread");
        outward = bound(outward, "outward");
        speedVar = bound(speedVar, "speed_var");
        lifeVar = bound(lifeVar, "life_var");
        drag = bound(drag, "drag");
        spin = bound(spin, "spin");
        spinVar = bound(spinVar, "spin_var");
        sizeVar = bound(sizeVar, "size_var");
        sizeEnd = bound(sizeEnd, "size_end");
        fadeIn = bound(fadeIn, "fade_in");
        fadeOut = bound(fadeOut, "fade_out");
        burst = Math.max(0, Math.min(MAX_BURST, burst));
        stretch = bound(stretch, "stretch");
    }

    private static float bound(float v, String name) {
        for (FxPresets.Param p : NUMBERS) {
            if (p.name().equals(name)) {
                return Float.isFinite(v) ? Math.max(p.min(), Math.min(p.max(), v)) : p.min();
            }
        }
        return v;
    }

    /** Valeur d'un réglage numérique par son nom JSON. */
    public float number(String name) {
        return switch (name) {
            case "pitch" -> pitch;
            case "yaw" -> yaw;
            case "spread" -> spread;
            case "outward" -> outward;
            case "speed_var" -> speedVar;
            case "life_var" -> lifeVar;
            case "drag" -> drag;
            case "spin" -> spin;
            case "spin_var" -> spinVar;
            case "size_var" -> sizeVar;
            case "size_end" -> sizeEnd;
            case "fade_in" -> fadeIn;
            case "fade_out" -> fadeOut;
            case "burst" -> burst;
            case "stretch" -> stretch;
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Réglage numérique changé (borné par le constructeur). */
    public FxEmitter with(String name, float v) {
        float[] n = new float[NUMBERS.size()];
        for (int i = 0; i < n.length; i++) {
            String key = NUMBERS.get(i).name();
            n[i] = key.equals(name) ? v : number(key);
        }
        if (NUMBERS.stream().noneMatch(p -> p.name().equals(name))) {
            throw new IllegalArgumentException(name);
        }
        return new FxEmitter(shape, n[0], n[1], n[2], n[3], n[4], n[5], n[6], n[7], n[8], n[9], n[10], n[11],
                n[12], colorEnd, Math.round(n[13]), facing, n[14]);
    }

    /** Choix changé : {@code shape}, {@code facing} ou {@code color_end} (#RRGGBB, #AARRGGBB, vide : aucune). */
    public FxEmitter with(String name, String value) {
        return switch (name) {
            case "shape" -> new FxEmitter(value, pitch, yaw, spread, outward, speedVar, lifeVar, drag, spin, spinVar,
                    sizeVar, sizeEnd, fadeIn, fadeOut, colorEnd, burst, facing, stretch);
            case "facing" -> new FxEmitter(shape, pitch, yaw, spread, outward, speedVar, lifeVar, drag, spin,
                    spinVar, sizeVar, sizeEnd, fadeIn, fadeOut, colorEnd, burst, value, stretch);
            case "color_end" -> {
                Integer argb = value == null || value.isBlank() ? Integer.valueOf(0) : FxColorTrack.parse(value);
                yield new FxEmitter(shape, pitch, yaw, spread, outward, speedVar, lifeVar, drag, spin, spinVar,
                        sizeVar, sizeEnd, fadeIn, fadeOut, argb == null ? colorEnd : argb, burst, facing, stretch);
            }
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Lecture stricte de l'objet {@code emitter}. */
    static FxEmitter read(JsonFields f) {
        String shape = choice(f, "shape", SHAPES, DEFAULT.shape);
        String facing = choice(f, "facing", FACINGS, DEFAULT.facing);
        float[] n = new float[NUMBERS.size()];
        for (int i = 0; i < n.length; i++) {
            FxPresets.Param p = NUMBERS.get(i);
            float fallback = DEFAULT.number(p.name());
            n[i] = p.integer() ? FxEffectJson.bounded(f, p.name(), Math.round(fallback), (int) p.min(), (int) p.max())
                    : FxEffectJson.real(f, p.name(), fallback, p.min(), p.max());
        }
        int colorEnd = 0;
        if (f.has("color_end")) {
            Integer argb = FxColorTrack.parse(f.string("color_end"));
            if (argb == null) {
                throw f.error("color_end", Problem.of("fx_color", f.string("color_end")));
            }
            colorEnd = argb;
        }
        return new FxEmitter(shape, n[0], n[1], n[2], n[3], n[4], n[5], n[6], n[7], n[8], n[9], n[10], n[11],
                n[12], colorEnd, Math.round(n[13]), facing, n[14]);
    }

    private static String choice(JsonFields f, String name, List<String> values, String fallback) {
        if (!f.has(name)) {
            return fallback;
        }
        String v = f.string(name);
        if (!values.contains(v)) {
            throw f.error(name, Problem.of("fx_choice", v, String.join(", ", values)));
        }
        return v;
    }

    /** Écriture : les valeurs par défaut sont omises. */
    com.google.gson.JsonObject json() {
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        if (!shape.equals(DEFAULT.shape)) {
            out.addProperty("shape", shape);
        }
        for (FxPresets.Param p : NUMBERS) {
            float v = number(p.name());
            if (v != DEFAULT.number(p.name())) {
                if (p.integer()) {
                    out.addProperty(p.name(), Math.round(v));
                } else {
                    out.addProperty(p.name(), v);
                }
            }
        }
        if (colorEnd != 0) {
            out.addProperty("color_end", FxColorTrack.format(colorEnd));
        }
        if (!facing.equals(DEFAULT.facing)) {
            out.addProperty("facing", facing);
        }
        return out;
    }
}
