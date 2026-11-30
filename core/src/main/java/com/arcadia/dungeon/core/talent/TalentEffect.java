package com.arcadia.dungeon.core.talent;

import java.util.Locale;
import java.util.Optional;

/**
 * Ce que donne un rang de talent. Les bonus de statistique valent par rang ({@code value}) ; les modifications de
 * compétence visent une compétence de la classe ou débloquée ({@code skill}) ; {@link #UNLOCK_SKILL} rend une
 * compétence de l'arbre utilisable dans les emplacements actifs.
 */
public enum TalentEffect {
    /** Points de vie en plus. */
    HEALTH(false, false, 20),
    /** Énergie maximale en plus. */
    ENERGY(false, false, 50),
    /** Énergie rendue plus vite, pour cent. */
    ENERGY_REGEN(false, false, 50),
    /** Dégâts infligés en plus, pour cent (attaques, compétences, tourelles). */
    DAMAGE(false, false, 25),
    /** Chance de coup critique, pour cent. */
    CRIT(false, false, 20),
    /** Recharge de toutes les compétences réduite, pour cent. */
    COOLDOWN(false, false, 20),
    /** Un paramètre d'une compétence ({@code param}) augmenté, pour cent. */
    SKILL_PARAM(true, true, 50),
    /** Coût en énergie d'une compétence réduit, pour cent. */
    SKILL_COST(true, false, 30),
    /** Recharge d'une compétence réduite, pour cent. */
    SKILL_COOLDOWN(true, false, 30),
    /** Débloque une compétence de l'arbre. */
    UNLOCK_SKILL(true, false, 0),
    /** Points de vie du familier en plus, pour cent. */
    FAMILIAR_HEALTH(false, false, 50),
    /** Dégâts du familier en plus, pour cent. */
    FAMILIAR_DAMAGE(false, false, 50),
    /** Délai de retour du familier réduit, pour cent. */
    FAMILIAR_RESPAWN(false, false, 30);

    private final boolean skill;
    private final boolean param;
    private final double maxValue;

    TalentEffect(boolean skill, boolean param, double maxValue) {
        this.skill = skill;
        this.param = param;
        this.maxValue = maxValue;
    }

    /** Identifiant des fichiers de données. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Le nœud nomme une compétence. */
    public boolean needsSkill() {
        return skill;
    }

    /** Le nœud nomme un paramètre de compétence. */
    public boolean needsParam() {
        return param;
    }

    /** Valeur par rang permise, au plus ; 0 pour un déblocage (aucune valeur). */
    public double maxValue() {
        return maxValue;
    }

    /** Clé de traduction de la description (arguments : valeur par rang, total, compétence, paramètre). */
    public String descriptionKey() {
        return "arcadia_dungeon.talent.effect." + id();
    }

    public static Optional<TalentEffect> byId(String id) {
        for (TalentEffect effect : values()) {
            if (effect.id().equals(id)) {
                return Optional.of(effect);
            }
        }
        return Optional.empty();
    }

    public static TalentEffect byOrdinal(int ordinal) {
        TalentEffect[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
    }
}
