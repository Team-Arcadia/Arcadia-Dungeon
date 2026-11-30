package com.arcadia.dungeon.core.dialogue;

import java.util.Locale;

/** Expression du portrait pendant une réplique. */
public enum Expression {
    NEUTRAL, HAPPY, SERIOUS, ANGRY;

    private static final Expression[] VALUES = values();

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Expression byId(String id) {
        for (Expression expression : VALUES) {
            if (expression.id().equals(id)) {
                return expression;
            }
        }
        return null;
    }

    /** Expression d'un numéro reçu ; neutre s'il est inconnu. */
    public static Expression byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : NEUTRAL;
    }
}
