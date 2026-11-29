package com.arcadia.dungeon.core.run;

/** Réponse à la demande d'un joueur. {@link #NONE} : acceptée. */
public enum Refusal {
    NONE,
    NOT_IN_LOBBY,
    ALREADY_MEMBER,
    NOT_MEMBER,
    NOT_HOST,
    FULL,
    NOT_ENOUGH_PLAYERS
}
