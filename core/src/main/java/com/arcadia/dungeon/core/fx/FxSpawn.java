package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * Réglages d'un calque effet : il lance un autre effet en données, à l'endroit et dans le cap du calque (décalage,
 * trajectoire comprise). {@code start} : au début de chaque exemplaire du calque ; {@code end} : à sa fin, donc à
 * l'arrivée au bout de sa trajectoire. L'effet lancé reçoit la même cible et le même contexte (rayon, portée,
 * durée). Cycles, profondeur et budget total : {@link FxCompose}. Immuable.
 *
 * @param fx identifiant de l'effet lancé ({@link FxEffectLimits#validId})
 * @param at moment du lancement ({@link #ATS})
 */
public record FxSpawn(String fx, String at) {

    public static final List<String> ATS = List.of("start", "end");

    /** Calque effet neuf : un effet livré, connu de tout client. */
    public static final FxSpawn DEFAULT = new FxSpawn("rune_burst", "start");

    public FxSpawn {
        fx = fx == null || !FxEffectLimits.validId(fx) ? "" : fx;
        at = at == null || !ATS.contains(at) ? "start" : at;
    }

    /** Vrai si l'effet part à la fin de l'exemplaire (arrivée de la trajectoire). */
    public boolean atEnd() {
        return at.equals("end");
    }

    /** Choix changé : {@code fx} (identifiant d'effet valide) ou {@code at}. */
    public FxSpawn with(String name, String value) {
        String v = value == null ? "" : value.strip();
        return switch (name) {
            case "fx" -> {
                if (!FxEffectLimits.validId(v)) {
                    throw new IllegalArgumentException("fx");
                }
                yield new FxSpawn(v, at);
            }
            case "at" -> {
                if (!ATS.contains(v)) {
                    throw new IllegalArgumentException("at");
                }
                yield new FxSpawn(fx, v);
            }
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Lecture stricte de l'objet {@code spawn} : l'identifiant est obligatoire. */
    static FxSpawn read(JsonFields f) {
        String fx = f.string("fx");
        if (!FxEffectLimits.validId(fx)) {
            throw f.error("fx", Problem.of("fx_spawn_id", FxEffectLimits.MAX_ID));
        }
        String at = DEFAULT.at;
        if (f.has("at")) {
            at = f.string("at");
            if (!ATS.contains(at)) {
                throw f.error("at", Problem.of("fx_choice", at, String.join(", ", ATS)));
            }
        }
        return new FxSpawn(fx, at);
    }

    JsonObject json() {
        JsonObject out = new JsonObject();
        out.addProperty("fx", fx);
        if (!at.equals(DEFAULT.at)) {
            out.addProperty("at", at);
        }
        return out;
    }
}
