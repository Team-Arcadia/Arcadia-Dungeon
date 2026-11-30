package com.arcadia.dungeon.core.talent;

import java.util.Locale;

/** Réponse d'une demande sur les talents ; la clé de traduction suit le nom. */
public enum TalentAnswer {
    OK,
    /** Nœud ou compétence inconnus de l'arbre. */
    UNKNOWN,
    /** Rang maximal déjà atteint. */
    MAXED,
    /** Plus aucun point à dépenser. */
    NO_POINTS,
    /** Niveau de classe trop bas pour ce nœud. */
    LEVEL,
    /** Un nœud requis n'a pas encore de rang. */
    LOCKED,
    /** Emplacement actif hors bornes. */
    BAD_SLOT,
    /** Compétence pas encore débloquée. */
    NOT_UNLOCKED,
    /** En partie : les talents ne changent pas en donjon. */
    IN_RUN,
    /** Aucune classe choisie, ou classe sans arbre. */
    NO_CLASS;

    public boolean ok() {
        return this == OK;
    }

    public String key() {
        return "arcadia_dungeon.talent.answer." + name().toLowerCase(Locale.ROOT);
    }
}
