package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * Réglages d'un calque zone : annonce d'attaque au sol (cercle, cône, ligne) qui se remplit. Les dimensions sont
 * celles du calque, exactes en blocs : propriété {@code size} = rayon du cercle ou du cône, longueur de la ligne ;
 * {@code width} = largeur totale de la ligne ; {@code progress} = part remplie (0 : vide, 1 : pleine). Le bord
 * extérieur tombe exactement sur la dimension (le liseré est dessiné en dedans). Immuable.
 *
 * @param form     {@code circle}, {@code cone} ou {@code line} ({@link #FORMS})
 * @param angle    ouverture totale du cône, en degrés
 * @param base     opacité de la part non remplie (0 : invisible), en part de celle du calque
 * @param edge     épaisseur du liseré, en blocs (0 : aucun)
 * @param inner    trou au centre d'un cercle ou d'un cône, en part du rayon (anneau d'annonce)
 * @param segments découpes d'un cercle ou d'un cône (finesse de l'arc)
 */
public record FxZone(String form, float angle, float base, float edge, float inner, int segments) {

    public static final List<String> FORMS = List.of("circle", "cone", "line");
    public static final int MIN_SEGMENTS = 8;
    public static final int MAX_SEGMENTS = 64;
    /** Quads d'une ligne : fond, part remplie, front de remplissage, quatre liserés, une marge. */
    public static final int LINE_COST = 8;

    public static final List<FxPresets.Param> NUMBERS = List.of(new FxPresets.Param("angle", 10, 360, false),
            new FxPresets.Param("base", 0, 1, false), new FxPresets.Param("edge", 0, 1, false),
            new FxPresets.Param("inner", 0, 0.95f, false),
            new FxPresets.Param("segments", MIN_SEGMENTS, MAX_SEGMENTS, true));

    public static final FxZone DEFAULT = new FxZone("circle", 60, 0.3f, 0.1f, 0, 40);

    public FxZone {
        form = form == null || !FORMS.contains(form) ? "circle" : form;
        angle = clamp(angle, 10, 360, 60);
        base = clamp(base, 0, 1, 0.3f);
        edge = clamp(edge, 0, 1, 0.1f);
        inner = clamp(inner, 0, 0.95f, 0);
        segments = Math.max(MIN_SEGMENTS, Math.min(MAX_SEGMENTS, segments));
    }

    private static float clamp(float v, float lo, float hi, float fallback) {
        return Float.isFinite(v) ? Math.max(lo, Math.min(hi, v)) : fallback;
    }

    /** Quads dessinés par image : quatre par découpe d'un cercle ou d'un cône (fond, rempli, front, liseré). */
    public int cost() {
        return form.equals("line") ? LINE_COST : 4 * segments + (form.equals("cone") ? 2 : 0);
    }

    public float number(String name) {
        return switch (name) {
            case "angle" -> angle;
            case "base" -> base;
            case "edge" -> edge;
            case "inner" -> inner;
            case "segments" -> segments;
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Réglage numérique changé (borné). */
    public FxZone with(String name, float v) {
        return switch (name) {
            case "angle" -> new FxZone(form, v, base, edge, inner, segments);
            case "base" -> new FxZone(form, angle, v, edge, inner, segments);
            case "edge" -> new FxZone(form, angle, base, v, inner, segments);
            case "inner" -> new FxZone(form, angle, base, edge, v, segments);
            case "segments" -> new FxZone(form, angle, base, edge, inner, Math.round(v));
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Forme changée ({@link #FORMS}). */
    public FxZone with(String name, String value) {
        if (!name.equals("form") || !FORMS.contains(value)) {
            throw new IllegalArgumentException(name);
        }
        return new FxZone(value, angle, base, edge, inner, segments);
    }

    /** Lecture stricte de l'objet {@code zone}. */
    static FxZone read(JsonFields f) {
        String form = DEFAULT.form;
        if (f.has("form")) {
            form = f.string("form");
            if (!FORMS.contains(form)) {
                throw f.error("form", Problem.of("fx_choice", form, String.join(", ", FORMS)));
            }
        }
        return new FxZone(form, FxEffectJson.real(f, "angle", DEFAULT.angle, 10, 360),
                FxEffectJson.real(f, "base", DEFAULT.base, 0, 1), FxEffectJson.real(f, "edge", DEFAULT.edge, 0, 1),
                FxEffectJson.real(f, "inner", DEFAULT.inner, 0, 0.95f),
                FxEffectJson.bounded(f, "segments", DEFAULT.segments, MIN_SEGMENTS, MAX_SEGMENTS));
    }

    /** Écriture : les valeurs par défaut sont omises. */
    JsonObject json() {
        JsonObject out = new JsonObject();
        if (!form.equals(DEFAULT.form)) {
            out.addProperty("form", form);
        }
        if (angle != DEFAULT.angle) {
            out.addProperty("angle", angle);
        }
        if (base != DEFAULT.base) {
            out.addProperty("base", base);
        }
        if (edge != DEFAULT.edge) {
            out.addProperty("edge", edge);
        }
        if (inner != DEFAULT.inner) {
            out.addProperty("inner", inner);
        }
        if (segments != DEFAULT.segments) {
            out.addProperty("segments", segments);
        }
        return out;
    }
}
