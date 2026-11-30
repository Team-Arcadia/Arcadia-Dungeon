package com.arcadia.dungeon.core.dialogue;

/** Ce que les conditions d'un dialogue savent du joueur ; fourni par le serveur. */
public interface DialogueFacts {

    /** Niveau de la classe choisie, 0 sans classe. */
    int level();

    /** Classe choisie, {@code null} sans classe. */
    String classId();

    boolean questActive(String quest);

    /** Vrai si la quête a atteint son but et attend d'être réclamée. */
    default boolean questReady(String quest) {
        return false;
    }

    boolean questDone(String quest);

    /** Vrai si le joueur n'a encore jamais fini ce dialogue. */
    boolean firstVisit();

    boolean flag(String flag);
}
