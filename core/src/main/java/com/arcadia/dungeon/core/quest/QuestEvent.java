package com.arcadia.dungeon.core.quest;

import com.arcadia.dungeon.core.gear.Rarity;

/** Ce qui fait avancer une quête, vu par le serveur. */
public sealed interface QuestEvent {

    /** Un ennemi de donjon vaincu par le joueur ou son groupe. */
    record Kill(String entity) implements QuestEvent {}

    /**
     * Fin de partie du joueur.
     *
     * @param died    le joueur est tombé au moins une fois
     * @param players joueurs présents à la fin
     */
    record DungeonEnd(String dungeon, boolean victory, long ticks, boolean died, int players) implements QuestEvent {}

    /** Une pièce d'équipement trouvée. */
    record Loot(Rarity rarity) implements QuestEvent {}

    /** Une compétence lancée (identifiant de l'effet : {@code bolt}, {@code meteor}...). */
    record Skill(String skill) implements QuestEvent {}
}
