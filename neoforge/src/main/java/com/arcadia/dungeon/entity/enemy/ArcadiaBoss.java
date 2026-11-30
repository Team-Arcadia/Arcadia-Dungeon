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
}
