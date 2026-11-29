package com.arcadia.dungeon.core.clazz;

import java.util.function.DoublePredicate;

/** Valeurs permises pour un paramètre de compétence ou de passif. */
enum ParamRule {
    POSITIVE("doit être positif, au plus 1024", v -> v > 0 && v <= 1024),
    /** Zéro permis (coût gratuit, aucun bonus). */
    NON_NEGATIVE("doit valoir de 0 à 1024", v -> v >= 0 && v <= 1024),
    /** Nombre de coups d'un enchaînement. */
    COMBO_HITS("doit être un entier de 2 à 4", v -> v >= 2 && v <= 4 && v == Math.rint(v)),
    /** Au moins un tick. */
    DURATION("doit valoir de 0,05 à 3600 secondes", v -> v >= 0.05 && v <= 3600),
    AMPLIFIER("doit être un entier de 0 à 255", v -> v >= 0 && v <= 255 && v == Math.rint(v)),
    FRACTION("doit être entre 0 (exclu) et 1", v -> v > 0 && v <= 1),
    REDUCTION("doit être entre 0 (exclu) et 0,9", v -> v > 0 && v <= 0.9),
    MULTIPLIER("doit être entre 1 (exclu) et 10", v -> v > 1 && v <= 10);

    final String expectation;
    private final DoublePredicate predicate;

    ParamRule(String expectation, DoublePredicate predicate) {
        this.expectation = expectation;
        this.predicate = predicate;
    }

    boolean accepts(double value) {
        return predicate.test(value);
    }
}
