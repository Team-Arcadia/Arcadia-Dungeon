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
            "amplifier", ParamRule.AMPLIFIER)),
    /** Coup au sol autour du lanceur : dégâts, recul et ralentissement (Gardien, débloqué par talent). */
    SLAM(Map.of("damage", ParamRule.POSITIVE, "radius", ParamRule.POSITIVE, "knockback", ParamRule.POSITIVE,
            "duration_seconds", ParamRule.DURATION, "amplifier", ParamRule.AMPLIFIER)),
    /** Astre qui tombe au point visé après un court délai : dégâts en zone (Mage, débloqué par talent). */
    METEOR(Map.of("damage", ParamRule.POSITIVE, "radius", ParamRule.POSITIVE, "range", ParamRule.POSITIVE)),
    /** Surrégime : vitesse, énergie et recharges accélérées un temps (Ingénieur, débloqué par talent). */
    OVERCLOCK(Map.of("duration_seconds", ParamRule.DURATION, "regen_multiplier", ParamRule.MULTIPLIER,
            "amplifier", ParamRule.AMPLIFIER)),
    /** Pluie de flèches au point visé : dégâts en zone et ralentissement (Chasseur). */
    VOLLEY(Map.of("damage", ParamRule.POSITIVE, "radius", ParamRule.POSITIVE, "range", ParamRule.POSITIVE,
            "duration_seconds", ParamRule.DURATION, "amplifier", ParamRule.AMPLIFIER)),
    /** Le familier bondit sur la cible visée : dégâts et entrave (Chasseur, familier vivant exigé). */
    POUNCE(Map.of("damage", ParamRule.POSITIVE, "range", ParamRule.POSITIVE,
            "duration_seconds", ParamRule.DURATION, "amplifier", ParamRule.AMPLIFIER)),
    /** Marque la cible visée : elle prend plus de dégâts du groupe, le familier la traque (Chasseur, talent). */
    MARK(Map.of("range", ParamRule.POSITIVE, "duration_seconds", ParamRule.DURATION,
            "damage_multiplier", ParamRule.MULTIPLIER));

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

    /** Vrai si l'effet attend ce paramètre. */
    public boolean hasParam(String name) {
        return params.containsKey(name);
    }

    /** Vrai si la valeur est permise pour ce paramètre. */
    public boolean accepts(String name, double value) {
        ParamRule rule = params.get(name);
        return rule != null && rule.accepts(value);
    }

    /** Paramètre qu'un talent peut augmenter d'un pourcentage (ni entier, ni fraction, ni multiplicateur). */
    public boolean scalable(String name) {
        ParamRule rule = params.get(name);
        return rule == ParamRule.POSITIVE || rule == ParamRule.NON_NEGATIVE || rule == ParamRule.DURATION;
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
