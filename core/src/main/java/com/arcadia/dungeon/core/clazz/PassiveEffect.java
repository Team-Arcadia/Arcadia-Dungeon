package com.arcadia.dungeon.core.clazz;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Les passifs que le mod sait appliquer, et les paramètres que chacun exige. */
public enum PassiveEffect {
    /** Armure et résistance au recul. */
    STURDY(Map.of("armor", ParamRule.POSITIVE, "knockback_resistance", ParamRule.FRACTION)),
    /** Énergie régénérée plus vite. */
    FOCUS(Map.of("regen_multiplier", ParamRule.MULTIPLIER)),
    /** Recharges réduites. */
    TINKER(Map.of("cooldown_reduction", ParamRule.REDUCTION));

    public static final String ARMOR = "armor";
    public static final String KNOCKBACK_RESISTANCE = "knockback_resistance";
    public static final String REGEN_MULTIPLIER = "regen_multiplier";
    public static final String COOLDOWN_REDUCTION = "cooldown_reduction";

    private final Map<String, ParamRule> params;

    PassiveEffect(Map<String, ParamRule> params) {
        this.params = params;
    }

    /** Identifiant utilisé dans les fichiers de données. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    Map<String, ParamRule> params() {
        return params;
    }

    public static Optional<PassiveEffect> byId(String id) {
        for (PassiveEffect effect : values()) {
            if (effect.id().equals(id)) {
                return Optional.of(effect);
            }
        }
        return Optional.empty();
    }
}
