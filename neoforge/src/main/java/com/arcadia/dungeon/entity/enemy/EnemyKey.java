package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/**
 * Clé d'ennemi : ce qui nomme un ennemi partout où un id d'entité était attendu (donjons, renforts, quêtes,
 * réglages figés, crochets d'actions et liaisons). {@code custom:<id>} pour un ennemi générique (une définition de
 * {@code dungeon_custom_enemy}), l'id du type d'entité pour tous les autres.
 */
public final class EnemyKey {

    public static final String PREFIX = CustomEnemyDefinition.KEY_PREFIX;

    private EnemyKey() {}

    /** Clé de cette entité. Un générique sans définition posée rend l'id de son type. */
    public static String of(Entity entity) {
        if (entity instanceof CustomEnemyEntity custom && !custom.definitionId().isEmpty()) {
            return PREFIX + custom.definitionId();
        }
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    /** Vrai pour une clé d'ennemi générique ({@code custom:<id>}). */
    public static boolean custom(String key) {
        return key != null && key.startsWith(PREFIX);
    }

    /** Id de la définition d'un générique ({@code custom:<id>} → {@code <id>}) ; la clé telle quelle sinon. */
    public static String customId(String key) {
        return custom(key) ? key.substring(PREFIX.length()) : key;
    }

    /** Définition en vigueur d'une clé générique, {@code null} si absente ou si ce n'en est pas une. */
    public static CustomEnemyDefinition definition(String key) {
        return custom(key) ? ArcadiaDungeon.customEnemies().get(customId(key)).orElse(null) : null;
    }

    /**
     * Refus d'une clé là où une créature est attendue (donjon, quête, renfort), ou {@code null} : générique connu, ou
     * type d'entité enregistré qui n'est pas de la catégorie {@code MISC}.
     */
    public static String problem(String key) {
        if (custom(key)) {
            ResourceLocation id = ResourceLocation.tryParse(customId(key));
            return id != null && ArcadiaDungeon.customEnemies().get(id).isPresent() ? null
                    : "ennemi générique inconnu : « " + key + " »";
        }
        ResourceLocation id = key == null ? null : ResourceLocation.tryParse(key);
        if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
            return "entité inconnue : « " + key + " »";
        }
        if (BuiltInRegistries.ENTITY_TYPE.get(id).getCategory() == MobCategory.MISC) {
            return "« " + key + " » n'est pas une créature";
        }
        return null;
    }

    /** Vrai si la clé nomme une créature connue. */
    public static boolean exists(String key) {
        return problem(key) == null;
    }

    /**
     * Crée l'entité de cette clé sans l'ajouter au monde : un générique reçoit sa définition avant toute préparation.
     *
     * @return {@code null} si la clé est inconnue
     */
    public static Entity create(ServerLevel level, String key) {
        return create(level, key, null);
    }

    /**
     * Même chose pour une partie ({@code run} non nul) : un générique supprimé depuis son début est encore créé par
     * la définition figée de la partie (audit M-5).
     */
    public static Entity create(ServerLevel level, String key, java.util.UUID run) {
        if (custom(key)) {
            CustomEnemyDefinition definition = definition(key);
            if (definition == null && run != null) {
                definition = EnemyBook.pinnedCustom(run, key);
            }
            if (definition == null) {
                return null;
            }
            CustomEnemyEntity entity = ModEnemies.CUSTOM.get().create(level);
            if (entity != null) {
                entity.define(definition.id());
            }
            return entity;
        }
        EntityType<?> type = EntityType.byString(key).orElse(null);
        return type == null ? null : type.create(level);
    }
}
