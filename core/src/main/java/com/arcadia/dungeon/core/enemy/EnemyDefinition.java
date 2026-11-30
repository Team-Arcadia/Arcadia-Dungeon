package com.arcadia.dungeon.core.enemy;

import java.util.List;
import java.util.Optional;

/**
 * Caractéristiques d'un ennemi du mod, lues dans {@code data/<ns>/dungeon_enemy/<entité>.json} : l'identifiant du
 * fichier est celui de l'entité. Les vagues multiplient ensuite vie et dégâts selon le groupe et la profondeur ; le
 * donjon fixe ceux de son boss.
 *
 * @param speed     vitesse de déplacement (attribut vanilla, 0,25 pour un zombie)
 * @param knockback résistance au recul, de 0 à 1
 */
public record EnemyDefinition(String id, double health, double damage, double armor, double speed, double knockback,
                              double followRange, List<EnemyAttack> attacks) {

    public Optional<EnemyAttack> attack(String name) {
        for (int i = 0; i < attacks.size(); i++) {
            if (attacks.get(i).id().equals(name)) {
                return Optional.of(attacks.get(i));
            }
        }
        return Optional.empty();
    }
}
