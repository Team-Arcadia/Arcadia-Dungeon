package com.arcadia.dungeon.core.enemy;

import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Lit le JSON d'un ennemi. Toute valeur hors bornes devient une {@code DataException} explicite. Facultatifs : {@code xp}
 * (0), {@code loot_chance} (1), {@code model} (vide : modèle d'origine) et, par attaque, {@code enabled} (vrai).
 */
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
                    throw root.error("attacks", Problem.of("enemy_attack_duplicate", attack.id()));
                }
            }
            return new EnemyDefinition(id,
                    bounded(root, "health", 1, 4096),
                    bounded(root, "damage", 0, 256),
                    bounded(root, "armor", 0, 30),
                    bounded(root, "speed", 0.05, 1),
                    bounded(root, "knockback_resistance", 0, 1),
                    bounded(root, "follow_range", 4, 64),
                    attacks,
                    root.has("xp") ? ticks(root, "xp", 0, EnemyDefinition.MAX_XP) : 0,
                    root.has("loot_chance") ? bounded(root, "loot_chance", 0, 1) : 1,
                    root.has("model") ? model(root) : "",
                    com.arcadia.dungeon.core.model.BodyShape.read(root, root.has("model") ? root.string("model") : ""));
        });
    }

    private static String model(JsonFields root) {
        String model = root.string("model");
        if (!model.isEmpty() && !com.arcadia.dungeon.core.model.ModelLimits.usable(model)) {
            throw root.error("model", Problem.of("enemy_model_invalid", model));
        }
        return model;
    }

    private static EnemyAttack attack(JsonFields o) {
        String id = o.string("id");
        // la reprise de certains gestes porte leur suite (coups 2 et 3, onde, saisie, bond) : trop courte, elle la couperait
        return new EnemyAttack(id,
                ticks(o, "windup_ticks", EnemyAttack.MIN_WINDUP, EnemyAttack.MAX_TICKS),
                ticks(o, "recover_ticks", EnemyAttack.minRecover(id), EnemyAttack.MAX_TICKS),
                ticks(o, "cooldown_ticks", 0, EnemyAttack.MAX_TICKS),
                bounded(o, "range", 0.5, EnemyAttack.MAX_RANGE),
                bounded(o, "radius", 0.25, 16),
                bounded(o, "damage", 0, 16),
                !o.has("enabled") || o.bool("enabled"));
    }

    private static int ticks(JsonFields o, String name, int min, int max) {
        int value = o.integer(name);
        if (value < min || value > max) {
            throw o.error(name, Problem.of("json_range", min, max, value));
        }
        return value;
    }

    private static double bounded(JsonFields o, String name, double min, double max) {
        double value = o.number(name);
        if (value < min || value > max) {
            throw o.error(name, Problem.of("json_range", min, max, value));
        }
        return value;
    }
}
