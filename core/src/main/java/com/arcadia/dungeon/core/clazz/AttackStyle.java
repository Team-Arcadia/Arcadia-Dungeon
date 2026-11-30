package com.arcadia.dungeon.core.clazz;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Les attaques de base qu'une arme de classe sait faire, et les paramètres que chacune exige. */
public enum AttackStyle {
    /**
     * Enchaînement de corps à corps : les dégâts restent ceux de l'attaque vanilla ; le dernier coup d'une série
     * de {@code hits} coups pleins, chacun à moins de {@code window_seconds} du précédent, ajoute
     * {@code finisher_bonus}.
     */
    MELEE_COMBO(Map.of("hits", ParamRule.COMBO_HITS, "window_seconds", ParamRule.DURATION,
            "finisher_bonus", ParamRule.NON_NEGATIVE)),
    /**
     * Missile lancé par l'objet (clic droit) : {@code damage} plus {@code damage_per_level} par niveau au-delà
     * du premier, {@code cost} d'énergie, recharge, portée en blocs. Tir chargé (clic droit maintenu
     * {@code SkillTimelines.MISSILE_CHARGE} ticks) : dégâts multipliés par {@code charge_multiplier},
     * {@code charge_cost} d'énergie, éclat de {@code charge_radius} blocs autour de l'impact (0 : aucun).
     */
    MISSILE(Map.of("damage", ParamRule.POSITIVE, "damage_per_level", ParamRule.NON_NEGATIVE,
            "cost", ParamRule.NON_NEGATIVE, "cooldown_seconds", ParamRule.DURATION, "range", ParamRule.POSITIVE,
            "charge_multiplier", ParamRule.MULTIPLIER, "charge_cost", ParamRule.NON_NEGATIVE,
            "charge_radius", ParamRule.NON_NEGATIVE));

    private final Map<String, ParamRule> params;

    AttackStyle(Map<String, ParamRule> params) {
        this.params = params;
    }

    /** Identifiant utilisé dans les fichiers de données. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    Map<String, ParamRule> params() {
        return params;
    }

    public static Optional<AttackStyle> byId(String id) {
        for (AttackStyle style : values()) {
            if (style.id().equals(id)) {
                return Optional.of(style);
            }
        }
        return Optional.empty();
    }
}
