package com.arcadia.dungeon.data;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyValidator;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.entity.enemy.EnemyKey;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.model.ModelStore;
import com.arcadia.dungeon.skill.Actions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import java.util.ArrayList;
import java.util.List;

/**
 * Contenu publié vu par le serveur, pour juger une définition d'ennemi générique ({@link CustomEnemyValidator}) :
 * modèle (d'origine, ou personnalisé publié dans {@link ModelStore}), actions publiées, clés d'ennemis
 * ({@link EnemyKey}). Thread serveur.
 */
public final class CustomEnemyContent implements CustomEnemyValidator.Content {

    /** Contenu en vigueur. */
    public static final CustomEnemyContent LIVE = new CustomEnemyContent();

    private CustomEnemyContent() {}

    @Override
    public boolean modelPublished(String model) {
        return ModelLimits.usable(model) && (!ModelLimits.custom(model) || ModelStore.get(model) != null);
    }

    @Override
    public boolean actionPublished(String action) {
        return Actions.get(action) != null;
    }

    @Override
    public CustomEnemyValidator.EnemyKind enemy(String key) {
        if (EnemyKey.custom(key)) {
            CustomEnemyDefinition definition = EnemyKey.definition(key);
            return definition == null ? null
                    : definition.isBoss() ? CustomEnemyValidator.EnemyKind.BOSS : CustomEnemyValidator.EnemyKind.ENEMY;
        }
        if (!EnemyKey.exists(key)) {
            return null;
        }
        return codedBoss(key) ? CustomEnemyValidator.EnemyKind.BOSS : CustomEnemyValidator.EnemyKind.ENEMY;
    }

    /** Boss codés du mod (ceux qui pilotent leurs phases) : jamais des renforts. */
    static boolean codedBoss(String key) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(key));
        return type == ModEnemies.REGENT.get() || type == ModEnemies.PEAKS_CHAMPION.get();
    }

    private static final java.util.Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Vérifie à l'usage (le contenu est publié après les datapacks) le modèle et les actions d'un générique, et
     * journalise un avertissement par id et par champ, une seule fois : sans cela une action absente devient un coup
     * au contact sans qu'on sache pourquoi.
     */
    public static void warnUnpublished(CustomEnemyDefinition definition) {
        if (!LIVE.modelPublished(definition.model()) && WARNED.add(definition.id() + "|model|" + definition.model())) {
            ArcadiaDungeon.LOGGER.warn("dungeon_custom_enemy {} : champ model « {} » non publié", definition.id(),
                    definition.model());
        }
        for (CustomEnemyDefinition.Attack attack : definition.attacks()) {
            if (attack.hasAction() && !LIVE.actionPublished(attack.action())
                    && WARNED.add(definition.id() + "|" + attack.id() + "|" + attack.action())) {
                ArcadiaDungeon.LOGGER.warn("dungeon_custom_enemy {} : champ attacks.{}.action « {} » non publié,"
                        + " coup au contact à la place", definition.id(), attack.id(), attack.action());
            }
        }
    }

    /** Toutes les règles, contenu publié compris (édition en jeu, MCP, essais). */
    public static List<String> problems(CustomEnemyDefinition definition) {
        return CustomEnemyValidator.problems(definition, LIVE);
    }

    /**
     * Règles vérifiables à la lecture des datapacks : internes, et renforts codés existants et non boss. Le modèle et
     * les actions sont publiés avec le monde, après les datapacks : ils sont jugés à l'usage (une attaque dont
     * l'action manque devient un coup au contact) ; un renfort générique inconnu est écarté à l'appel.
     */
    static List<String> loadProblems(CustomEnemyDefinition definition) {
        List<String> out = new ArrayList<>(CustomEnemyValidator.problems(definition));
        if (definition.boss() != null) {
            for (CustomEnemyDefinition.Phase phase : definition.boss().phases()) {
                for (CustomEnemyDefinition.Reinforcement r : phase.reinforcements()) {
                    if (r.entity().equals(definition.key())) {
                        out.add(com.arcadia.dungeon.core.model.Problem.of("custom_enemy_entity_boss", r.entity()));
                    } else if (!EnemyKey.custom(r.entity())) {
                        String problem = EnemyKey.problem(r.entity());
                        if (problem != null) {
                            out.add(problem);
                        } else if (codedBoss(r.entity())) {
                            out.add(com.arcadia.dungeon.core.model.Problem.of("custom_enemy_entity_boss", r.entity()));
                        }
                    } else if (!CustomEnemyValidator.validKey(r.entity())) {
                        out.add(com.arcadia.dungeon.core.model.Problem.of("custom_enemy_entity_missing", r.entity()));
                    }
                }
            }
        }
        if (!ModelLimits.usable(definition.model())) {
            ArcadiaDungeon.LOGGER.warn("dungeon_custom_enemy {} : modèle « {} » inutilisable", definition.id(),
                    definition.model());
        }
        return out;
    }
}
