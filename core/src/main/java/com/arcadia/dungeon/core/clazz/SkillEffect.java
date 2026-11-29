package com.arcadia.dungeon.core.clazz;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Les effets de compétence que le mod sait jouer, et les paramètres que chacun exige. */
public enum SkillEffect {
    /** Élan et dégâts. */
    CHARGE(Map.of("damage", ParamRule.POSITIVE, "speed", ParamRule.POSITIVE,
            "radius", ParamRule.POSITIVE, "duration_seconds", ParamRule.DURATION)),
    /** Résistance aux alliés proches. */
    WARD(Map.of("radius", ParamRule.POSITIVE, "duration_seconds", ParamRule.DURATION,
            "amplifier", ParamRule.AMPLIFIER)),
    /** Trait à distance. */
    BOLT(Map.of("damage", ParamRule.POSITIVE, "range", ParamRule.POSITIVE)),
    /** Soin des alliés proches. */
    HEALING_CIRCLE(Map.of("radius", ParamRule.POSITIVE, "heal", ParamRule.POSITIVE)),
    /** Tourelle temporaire qui tire. */
    TURRET(Map.of("duration_seconds", ParamRule.DURATION, "damage", ParamRule.POSITIVE,
            "range", ParamRule.POSITIVE, "interval_seconds", ParamRule.DURATION)),
    /** Dégâts et ralentissement en zone. */
    SLOW_BOMB(Map.of("damage", ParamRule.POSITIVE, "radius", ParamRule.POSITIVE,
            "range", ParamRule.POSITIVE, "duration_seconds", ParamRule.DURATION,
            "amplifier", ParamRule.AMPLIFIER));

    private final Map<String, ParamRule> params;

    SkillEffect(Map<String, ParamRule> params) {
        this.params = params;
    }

    /** Identifiant utilisé dans les fichiers de données. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    Map<String, ParamRule> params() {
        return params;
    }

    public static Optional<SkillEffect> byId(String id) {
        for (SkillEffect effect : values()) {
            if (effect.id().equals(id)) {
                return Optional.of(effect);
            }
        }
        return Optional.empty();
    }
}
