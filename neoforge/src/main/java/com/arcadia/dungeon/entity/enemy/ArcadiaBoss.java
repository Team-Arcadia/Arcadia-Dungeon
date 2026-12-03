package com.arcadia.dungeon.entity.enemy;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Boss du mod, piloté par le combat de la partie : il reçoit l'étendue de son arène et l'ordre de passer en phase 2
 * (seuil du donjon). Il annonce lui-même ses coups : l'alerte générique des boss vanilla ne lui sert pas.
 */
public interface ArcadiaBoss {

    /** Salle du boss, ou {@code null} si inconnue (hors partie). */
    void arena(BoundingBox box);

    void enterPhaseTwo();

    boolean inPhaseTwo();

    /** Phase en cours, à partir de 1. */
    default int phase() {
        return inPhaseTwo() ? 2 : 1;
    }

    /** Nombre de phases du boss. */
    default int phaseCount() {
        return 2;
    }

    /** Passe à la phase {@code phase} si elle est plus loin que la sienne (les phases ne reculent pas). */
    default void enterPhase(int phase) {
        if (phase >= 2) {
            enterPhaseTwo();
        }
    }

    /**
     * Durée en ticks de son introduction mise en scène ({@code brief} : version courte des joueurs « droit au
     * but ») ; 0 : aucune, le combat joue l'apparition commune.
     */
    default int introTicks(boolean brief) {
        return 0;
    }

    /** Début de l'introduction : il la joue pendant {@code ticks}, figé et invulnérable (le combat s'en charge). */
    default void intro(int ticks) {}
}
