package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Réglages des ennemis figés par partie : au début du combat d'une partie, les définitions en vigueur (datapack et
 * réglages du monde) sont copiées ; ses ennemis, marqués de sa marque, lisent cette copie. Un réglage fait en jeu vaut
 * ainsi pour les parties suivantes, pas pour celle en cours. Marque aussi les ennemis d'essai du menu
 * d'administration.
 */
public final class EnemyBook {

    /** Données persistantes d'un ennemi d'essai (menu d'administration). */
    public static final String TEST_TAG = "arcadia_dungeon_admin_test";
    /** Renfort hors partie d'un ennemi générique : UUID de son boss (audit M-2). */
    public static final String ADD_OF_TAG = "arcadia_dungeon_add_of";

    private static final Map<UUID, Map<String, EnemyDefinition>> RUNS = new ConcurrentHashMap<>();
    /** Ennemis génériques figés par partie, par clé ({@code custom:<id>}). */
    private static final Map<UUID, Map<String, CustomEnemyDefinition>> CUSTOM = new ConcurrentHashMap<>();
    private static volatile Predicate<UUID> tests = id -> false;
    private static volatile Predicate<UUID> dummies = id -> false;

    private EnemyBook() {}

    /** Fige les réglages de la partie marquée {@code token} (sans effet si déjà fait). */
    public static void open(UUID token) {
        RUNS.computeIfAbsent(token, key -> {
            Map<String, EnemyDefinition> copy = new HashMap<>();
            for (EnemyDefinition definition : ArcadiaDungeon.enemies().all()) {
                copy.put(definition.id(), definition);
            }
            return Map.copyOf(copy);
        });
        CUSTOM.computeIfAbsent(token, key -> {
            Map<String, CustomEnemyDefinition> copy = new HashMap<>();
            for (CustomEnemyDefinition definition : ArcadiaDungeon.customEnemies().all()) {
                copy.put(definition.key(), definition);
            }
            return Map.copyOf(copy);
        });
    }

    public static void close(UUID token) {
        RUNS.remove(token);
        CUSTOM.remove(token);
    }

    public static void clear() {
        RUNS.clear();
        CUSTOM.clear();
    }

    /** Nombre de parties dont les réglages sont figés (tests). */
    public static int open() {
        return RUNS.size();
    }

    /** Réglages figés de la partie de cet ennemi, {@code null} hors partie ou sans réglage pour lui. */
    static EnemyDefinition pinned(Entity enemy) {
        UUID token = MobSpawner.tokenOf(enemy);
        Map<String, EnemyDefinition> book = token == null ? null : RUNS.get(token);
        return book == null ? null : book.get(EnemyKey.of(enemy));
    }

    /** Définition générique figée de la partie de cet ennemi, {@code null} hors partie ou si elle n'y était pas. */
    static CustomEnemyDefinition pinnedCustom(Entity enemy) {
        UUID token = MobSpawner.tokenOf(enemy);
        Map<String, CustomEnemyDefinition> book = token == null ? null : CUSTOM.get(token);
        return book == null ? null : book.get(EnemyKey.of(enemy));
    }

    /** Définition générique figée d'une partie pour cette clé, {@code null} si elle n'y était pas. */
    static CustomEnemyDefinition pinnedCustom(UUID token, String key) {
        Map<String, CustomEnemyDefinition> book = token == null ? null : CUSTOM.get(token);
        return book == null ? null : book.get(key);
    }

    /** Branche le suivi des ennemis d'essai vivants (UUID des entités). */
    public static void useTests(Predicate<UUID> alive) {
        tests = alive == null ? id -> false : alive;
    }

    /** Branche le suivi des mannequins de l'Atelier (même marque, même retrait au chargement). */
    public static void useDummies(Predicate<UUID> alive) {
        dummies = alive == null ? id -> false : alive;
    }

    /** Renfort hors partie dont le boss n'est plus dans le monde (retiré, ou serveur relancé). */
    static boolean strayAdd(Entity enemy) {
        if (!(enemy.level() instanceof net.minecraft.server.level.ServerLevel level)
                || !enemy.getPersistentData().hasUUID(ADD_OF_TAG) || enemy.tickCount % 20 != 0) {
            return false;
        }
        Entity boss = level.getEntity(enemy.getPersistentData().getUUID(ADD_OF_TAG));
        return boss == null || !boss.isAlive();
    }

    /** Ennemi d'essai qu'aucun opérateur ne suit plus. */
    static boolean strayTest(Entity enemy) {
        return enemy.getPersistentData().getBoolean(TEST_TAG) && !tests.test(enemy.getUUID())
                && !dummies.test(enemy.getUUID());
    }
}
