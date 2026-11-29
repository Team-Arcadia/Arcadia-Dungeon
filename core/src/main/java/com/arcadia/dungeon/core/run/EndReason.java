package com.arcadia.dungeon.core.run;

public enum EndReason {
    BOSS_KILLED,
    NO_LIVES,
    TIME_UP,
    /** Plus aucun joueur, ou arrêt demandé. */
    ABANDONED,
    BUILD_FAILED
}
