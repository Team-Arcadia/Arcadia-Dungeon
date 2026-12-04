package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * Réglages d'un calque traînée (ruban lumineux tourné vers la caméra) : ce qu'il suit, sa durée, son dégradé.
 * {@code layer} : la position du calque lui-même au fil du temps (trajectoire et clés x, y, z) ; {@code bone} : un os
 * du modèle du porteur (épée, main), posé par l'animation dans l'aperçu d'Animer, au repos tourné avec le corps en
 * jeu. La largeur de tête est la propriété animable {@code width}. Immuable.
 *
 * @param source   ce que suit le ruban ({@link #SOURCES})
 * @param bone     os suivi (source {@code bone}), vide sinon
 * @param length   durée du ruban, en ticks (sa queue montre où était la tête il y a {@code length} ticks)
 * @param widthEnd largeur de la queue, en part de celle de la tête
 * @param fade     effacement vers la queue (1 : queue transparente)
 * @param colorEnd couleur ARGB de la queue, 0 : celle de la tête
 */
public record FxTrail(String source, String bone, int length, float widthEnd, float fade, int colorEnd) {

    public static final List<String> SOURCES = List.of("layer", "bone");
    public static final int MIN_LENGTH = 2;
    public static final int MAX_LENGTH = 40;
    /** Points du ruban au plus (un quad par segment). */
    public static final int MAX_SAMPLES = 32;

    public static final List<FxPresets.Param> NUMBERS = List.of(new FxPresets.Param("length", MIN_LENGTH, MAX_LENGTH,
            true), new FxPresets.Param("width_end", 0, 1, false), new FxPresets.Param("fade", 0, 1, false));

    public static final FxTrail DEFAULT = new FxTrail("layer", "", 10, 0.1f, 1, 0);

    public FxTrail {
        source = source == null || !SOURCES.contains(source) ? "layer" : source;
        bone = bone == null || !FxBindings.bone(bone) ? "" : bone;
        length = Math.max(MIN_LENGTH, Math.min(MAX_LENGTH, length));
        widthEnd = Float.isFinite(widthEnd) ? Math.max(0, Math.min(1, widthEnd)) : 0;
        fade = Float.isFinite(fade) ? Math.max(0, Math.min(1, fade)) : 1;
    }

    /** Segments dessinés : deux par tick de durée, {@value #MAX_SAMPLES} au plus. */
    public int segments() {
        return Math.min(MAX_SAMPLES, length * 2);
    }

    /** Vrai si le ruban suit un os nommé. */
    public boolean followsBone() {
        return source.equals("bone") && !bone.isEmpty();
    }

    public float number(String name) {
        return switch (name) {
            case "length" -> length;
            case "width_end" -> widthEnd;
            case "fade" -> fade;
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Réglage numérique changé (borné). */
    public FxTrail with(String name, float v) {
        return switch (name) {
            case "length" -> new FxTrail(source, bone, Math.round(v), widthEnd, fade, colorEnd);
            case "width_end" -> new FxTrail(source, bone, length, v, fade, colorEnd);
            case "fade" -> new FxTrail(source, bone, length, widthEnd, v, colorEnd);
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Choix changé : {@code source}, {@code bone}, {@code color_end} (#RRGGBB, #AARRGGBB, vide : aucune). */
    public FxTrail with(String name, String value) {
        return switch (name) {
            case "source" -> new FxTrail(value, bone, length, widthEnd, fade, colorEnd);
            case "bone" -> {
                String b = value == null ? "" : value.strip();
                if (!b.isEmpty() && !FxBindings.bone(b)) {
                    throw new IllegalArgumentException("bone");
                }
                yield new FxTrail(b.isEmpty() ? "layer" : "bone", b, length, widthEnd, fade, colorEnd);
            }
            case "color_end" -> {
                Integer argb = value == null || value.isBlank() ? Integer.valueOf(0) : FxColorTrack.parse(value);
                if (argb == null) {
                    throw new IllegalArgumentException("color_end");
                }
                yield new FxTrail(source, bone, length, widthEnd, fade, argb);
            }
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Lecture stricte de l'objet {@code trail}. */
    static FxTrail read(JsonFields f) {
        String source = DEFAULT.source;
        if (f.has("source")) {
            source = f.string("source");
            if (!SOURCES.contains(source)) {
                throw f.error("source", Problem.of("fx_choice", source, String.join(", ", SOURCES)));
            }
        }
        String bone = "";
        if (f.has("bone")) {
            bone = f.string("bone");
            if (!FxBindings.bone(bone)) {
                throw f.error("bone", Problem.of("fx_trail_bone", FxBindings.MAX_BONE));
            }
        }
        if (source.equals("bone") && bone.isEmpty()) {
            throw f.error("bone", Problem.of("fx_trail_bone", FxBindings.MAX_BONE));
        }
        int length = FxEffectJson.bounded(f, "length", DEFAULT.length, MIN_LENGTH, MAX_LENGTH);
        float widthEnd = FxEffectJson.real(f, "width_end", DEFAULT.widthEnd, 0, 1);
        float fade = FxEffectJson.real(f, "fade", DEFAULT.fade, 0, 1);
        int colorEnd = 0;
        if (f.has("color_end")) {
            Integer argb = FxColorTrack.parse(f.string("color_end"));
            if (argb == null) {
                throw f.error("color_end", Problem.of("fx_color", f.string("color_end")));
            }
            colorEnd = argb;
        }
        return new FxTrail(source, bone, length, widthEnd, fade, colorEnd);
    }

    /** Écriture : les valeurs par défaut sont omises. */
    JsonObject json() {
        JsonObject out = new JsonObject();
        if (!source.equals(DEFAULT.source)) {
            out.addProperty("source", source);
        }
        if (!bone.isEmpty()) {
            out.addProperty("bone", bone);
        }
        if (length != DEFAULT.length) {
            out.addProperty("length", length);
        }
        if (widthEnd != DEFAULT.widthEnd) {
            out.addProperty("width_end", widthEnd);
        }
        if (fade != DEFAULT.fade) {
            out.addProperty("fade", fade);
        }
        if (colorEnd != 0) {
            out.addProperty("color_end", FxColorTrack.format(colorEnd));
        }
        return out;
    }
}
