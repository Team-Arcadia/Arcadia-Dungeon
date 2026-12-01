package com.arcadia.dungeon.core.enemy;

import com.arcadia.dungeon.core.json.JsonFields;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Lit le JSON d'un ennemi. Toute valeur hors bornes devient une {@code DataException} explicite. */
public final class EnemyParser {

    private static final int SCHEMA_VERSION = 1;

    private EnemyParser() {}

    /** @param id identifiant complet donné par le chemin du fichier (celui de l'entité) */
    public static EnemyDefinition parse(String id, String json) {
        return JsonFields.document(json, SCHEMA_VERSION, root -> {
            List<EnemyAttack> attacks = root.objects("attacks", EnemyParser::attack);
            Set<String> names = new HashSet<>();
            for (EnemyAttack attack : attacks) {
                if (!names.add(attack.id())) {
                    throw root.error("attacks", "attaque « " + attack.id() + " » en double");
                }
            }
            return new EnemyDefinition(id,
                    bounded(root, "health", 1, 4096),
                    bounded(root, "damage", 0, 256),
                    bounded(root, "armor", 0, 30),
                    bounded(root, "speed", 0.05, 1),
                    bounded(root, "knockback_resistance", 0, 1),
                    bounded(root, "follow_range", 4, 64),
                    attacks);
        });
    }

    private static EnemyAttack attack(JsonFields o) {
        String id = o.string("id");
        // la reprise du combo porte ses coups suivants : trop courte, elle les couperait
        return new EnemyAttack(id,
                ticks(o, "windup_ticks", 1),
                ticks(o, "recover_ticks", EnemyAttack.COMBO.equals(id) ? EnemyAttack.COMBO_MIN_RECOVER : 0),
                ticks(o, "cooldown_ticks", 0),
                bounded(o, "range", 0.5, EnemyAttack.MAX_RANGE),
                bounded(o, "radius", 0.25, 16),
                bounded(o, "damage", 0, 16));
    }

    private static int ticks(JsonFields o, String name, int min) {
        int value = o.integer(name);
        if (value < min || value > EnemyAttack.MAX_TICKS) {
            throw o.error(name, "attendu entre " + min + " et " + EnemyAttack.MAX_TICKS + ", reçu " + value);
        }
        return value;
    }

    private static double bounded(JsonFields o, String name, double min, double max) {
        double value = o.number(name);
        if (value < min || value > max) {
            throw o.error(name, "attendu entre " + min + " et " + max + ", reçu " + value);
        }
        return value;
    }
}
