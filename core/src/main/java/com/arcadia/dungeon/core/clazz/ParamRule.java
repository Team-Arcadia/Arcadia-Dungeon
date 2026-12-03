package com.arcadia.dungeon.core.clazz;

import java.util.function.DoublePredicate;

/** Valeurs permises pour un paramètre de compétence ou de passif. */
enum ParamRule {
    POSITIVE("class_param_positive", v -> v > 0 && v <= 1024),
    /** Zéro permis (coût gratuit, aucun bonus). */
    NON_NEGATIVE("class_param_non_negative", v -> v >= 0 && v <= 1024),
    /** Nombre de coups d'un enchaînement. */
    COMBO_HITS("class_param_combo_hits", v -> v >= 2 && v <= 4 && v == Math.rint(v)),
    /** Au moins un tick. */
    DURATION("class_param_duration", v -> v >= 0.05 && v <= 3600),
    AMPLIFIER("class_param_amplifier", v -> v >= 0 && v <= 255 && v == Math.rint(v)),
    FRACTION("class_param_fraction", v -> v > 0 && v <= 1),
    REDUCTION("class_param_reduction", v -> v > 0 && v <= 0.9),
    MULTIPLIER("class_param_multiplier", v -> v > 1 && v <= 10);

    /** Code du refus ; son argument est le nom du paramètre. */
    final String code;
    private final DoublePredicate predicate;

    ParamRule(String code, DoublePredicate predicate) {
        this.code = code;
        this.predicate = predicate;
    }

    boolean accepts(double value) {
        return predicate.test(value);
    }
}
