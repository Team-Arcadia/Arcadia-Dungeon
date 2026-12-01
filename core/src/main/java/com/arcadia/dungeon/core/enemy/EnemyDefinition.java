package com.arcadia.dungeon.core.enemy;

import java.util.List;
import java.util.Optional;

/**
 * Caractéristiques d'un ennemi du mod, lues dans {@code data/<ns>/dungeon_enemy/<entité>.json} : l'identifiant du
 * fichier est celui de l'entité. Les vagues multiplient ensuite vie et dégâts selon le groupe et la profondeur ; le
 * donjon fixe ceux de son boss.
 *
 * @param speed      vitesse de déplacement (attribut vanilla, 0,25 pour un zombie)
 * @param knockback  résistance au recul, de 0 à 1
 * @param xp         orbes d'expérience lâchés à la mort sous les coups d'un joueur
 * @param lootChance chance qu'un ennemi vaincu en partie fasse tirer son butin (0 à 1)
 */
public record EnemyDefinition(String id, double health, double damage, double armor, double speed, double knockback,
                              double followRange, List<EnemyAttack> attacks, int xp, double lootChance) {

    public static final int MAX_XP = 1000;

    public EnemyDefinition {
        attacks = List.copyOf(attacks);
    }

    /** Sans expérience, butin toujours tiré. */
    public EnemyDefinition(String id, double health, double damage, double armor, double speed, double knockback,
                           double followRange, List<EnemyAttack> attacks) {
        this(id, health, damage, armor, speed, knockback, followRange, attacks, 0, 1);
    }

    public Optional<EnemyAttack> attack(String name) {
        for (int i = 0; i < attacks.size(); i++) {
            if (attacks.get(i).id().equals(name)) {
                return Optional.of(attacks.get(i));
            }
        }
        return Optional.empty();
    }
}
