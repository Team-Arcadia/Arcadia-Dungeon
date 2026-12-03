package com.arcadia.dungeon.core.fx;

/**
 * Événements visuels du boss (identifiants courts, durées en ticks), partagés serveur, client et tests.
 * Purement décoratif : aucune règle de jeu n'en dépend.
 */
public final class BossTimelines {

    public static final String SPAWN = "boss_spawn";
    public static final String TELEGRAPH = "boss_telegraph";
    public static final String PHASE_TWO = "boss_phase_two";
    public static final String DEATH = "boss_death";

    /** Colonne de lumière et onde d'apparition : le cercle se trace, puis la colonne s'abat à {@link #SPAWN_STRIKE}. */
    public static final int SPAWN_TICKS = 56;
    public static final int SPAWN_STRIKE = 12;
    /** Cercle d'alerte : il se remplit pendant {@link #TELEGRAPH_WARN} puis éclate. */
    public static final int TELEGRAPH_WARN = 16;
    /** Éruption après l'alerte, puis braises qui retombent jusqu'à la fin. */
    public static final int TELEGRAPH_ERUPT = 5;
    public static final int TELEGRAPH_TICKS = 32;
    /** Rayon du cercle d'alerte (blocs). */
    public static final float TELEGRAPH_RADIUS = 2.5f;
    /** Ticks minimum entre deux alertes d'un même boss. */
    public static final int TELEGRAPH_COOLDOWN = 60;
    /** Distance à la cible sous laquelle le boss prépare un coup lourd. */
    public static final double TELEGRAPH_RANGE = 4.5;
    public static final int PHASE_TWO_TICKS = 44;
    /** Image figée au passage en phase 2 (ticks). */
    public static final int FREEZE_TICKS = 3;
    public static final int DEATH_TICKS = 60;
    /** Ralenti visuel de la mort : les {@link #SLOW_TICKS} premiers ticks passent à {@link #SLOW_RATE}. */
    public static final int SLOW_TICKS = 20;
    public static final float SLOW_RATE = 0.35f;
    /** Caméra d'intro, au plus 3 s. */
    public static final int INTRO_TICKS = 60;
    /**
     * Introduction mise en scène d'un boss qui en a une (caméra libre autour de lui pendant qu'il se relève), à la
     * place de {@link #SPAWN} ; {@link #INTRO_BRIEF} : version courte des joueurs « droit au but ».
     */
    public static final String INTRO_STAGED = "boss_intro_staged";
    public static final String INTRO_BRIEF = "boss_intro_brief";
    /** Durée de la mise en scène (8 s) et de sa version courte (2 s). */
    public static final int STAGED_TICKS = 160;
    public static final int BRIEF_TICKS = 40;

    private BossTimelines() {}

    /** Durée d'un événement de boss, 0 si inconnu. */
    public static int duration(String event) {
        return switch (event) {
            case SPAWN -> SPAWN_TICKS;
            case TELEGRAPH -> TELEGRAPH_TICKS;
            case PHASE_TWO -> PHASE_TWO_TICKS;
            case DEATH -> DEATH_TICKS;
            case INTRO_STAGED -> STAGED_TICKS;
            case INTRO_BRIEF -> BRIEF_TICKS;
            default -> 0;
        };
    }

    /**
     * Âge visuel de la mort : ralenti au début puis rattrapage pour finir à l'heure. Monotone, continu,
     * {@code slowAge(DEATH_TICKS) == DEATH_TICKS}.
     */
    public static float slowAge(float age) {
        float slowEnd = SLOW_TICKS * SLOW_RATE;
        if (age <= SLOW_TICKS) {
            return Math.max(0, age) * SLOW_RATE;
        }
        float rest = (age - SLOW_TICKS) / (DEATH_TICKS - SLOW_TICKS);
        return slowEnd + Math.min(1, rest) * (DEATH_TICKS - slowEnd);
    }
}
