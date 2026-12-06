package com.arcadia.dungeon.data;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.DungeonLoot;
import com.arcadia.dungeon.core.talent.TalentParser;
import com.arcadia.dungeon.core.talent.TalentTree;
import com.arcadia.dungeon.core.gear.GearBase;
import com.arcadia.dungeon.core.gear.GearParser;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.EnemyParser;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.ClassParser;
import com.arcadia.dungeon.core.clazz.KitEntry;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonParser;
import com.arcadia.dungeon.core.dungeon.EffectSpec;
import com.arcadia.dungeon.core.dungeon.ItemReward;
import com.arcadia.dungeon.core.dungeon.MobGroup;
import com.arcadia.dungeon.core.dungeon.Reinforcement;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/** Les classes et les donjons des datapacks, vérifiés contre les registres du jeu. */
public final class GameContent {

    private GameContent() {}

    public static DataRegistry<ClassDefinition> classes() {
        return new DataRegistry<>("dungeon_class", ClassParser::parse, GameContent::classProblems);
    }

    public static DataRegistry<DungeonDefinition> dungeons() {
        return new DataRegistry<>("dungeon", DungeonParser::parse, GameContent::dungeonProblems);
    }

    public static DataRegistry<EnemyDefinition> enemies() {
        return new DataRegistry<>("dungeon_enemy", EnemyParser::parse, GameContent::enemyProblems);
    }

    /**
     * Ennemis génériques entièrement en données ({@code dungeon_custom_enemy/<id>.json}), nommés {@code custom:<id>}
     * partout où un ennemi est attendu. À lire avant les donjons, qui peuvent en faire leur boss.
     */
    public static DataRegistry<com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition> customEnemies() {
        return new DataRegistry<>("dungeon_custom_enemy",
                com.arcadia.dungeon.core.enemy.custom.CustomEnemyParser::parse, CustomEnemyContent::loadProblems);
    }

    /** Modèles des pièces d'équipement de donjon ({@code dungeon_gear/<id>.json}). */
    public static DataRegistry<GearBase> gear() {
        return new DataRegistry<>("dungeon_gear", GearParser::base, base -> List.of());
    }

    /**
     * Butin des donjons ({@code dungeon_loot/<donjon>.json}) ; une pièce inconnue d'une table est écartée au tirage,
     * le reste de la table sert.
     */
    public static DataRegistry<DungeonLoot> loot() {
        return new DataRegistry<>("dungeon_loot", GearParser::loot, table -> List.of());
    }

    /**
     * Arbres de talents ({@code dungeon_talent/<classe>.json}) ; leur accord avec la classe est vérifié à l'usage
     * (un arbre qui ne va pas avec sa classe est écarté et la classe se joue sans talent).
     */
    public static DataRegistry<TalentTree> talents() {
        return new DataRegistry<>("dungeon_talent", TalentParser::parse, tree -> List.of());
    }

    /**
     * Économie du lieu central ({@code dungeon_economy/default.json}) : une offre dont la pièce est inconnue est
     * écartée de la vitrine, le reste sert.
     */
    public static DataRegistry<com.arcadia.dungeon.core.economy.Economy> economies() {
        return new DataRegistry<>("dungeon_economy", com.arcadia.dungeon.core.economy.EconomyParser::parse,
                economy -> {
                    // Simple avertissement : le réglage reste servi, mais la revente rapporterait plus que l'achat.
                    economy.moneyLoops().forEach(loop ->
                            ArcadiaDungeon.LOGGER.warn("dungeon_economy : revente au-dessus de l'achat, {}", loop));
                    return List.of();
                });
    }

    /**
     * Dialogues des personnages ({@code dungeon_dialogue/<id>.json}, intro de boss : {@code boss/<donjon>.json}) ;
     * tout est vérifié à la lecture.
     */
    public static DataRegistry<com.arcadia.dungeon.core.dialogue.DialogueTree> dialogues() {
        return new DataRegistry<>("dungeon_dialogue", com.arcadia.dungeon.core.dialogue.DialogueParser::parse,
                tree -> List.of());
    }

    /** Plans du lieu central ({@code dungeon_sanctuary/<id>.json}, écrits par tools/sanctuary). */
    /** Quêtes ({@code dungeon_quest/<nom>.json}) : quotidiennes et permanentes. */
    public static DataRegistry<com.arcadia.dungeon.core.quest.QuestDefinition> quests() {
        return new DataRegistry<>("dungeon_quest", com.arcadia.dungeon.core.quest.QuestParser::parse,
                GameContent::questProblems);
    }

    public static List<String> questProblems(com.arcadia.dungeon.core.quest.QuestDefinition quest) {
        List<String> problems = new ArrayList<>();
        com.arcadia.dungeon.core.quest.QuestObjective objective = quest.objective();
        if (objective.type() == com.arcadia.dungeon.core.quest.QuestObjective.Type.KILL
                && !com.arcadia.dungeon.core.quest.QuestObjective.ANY.equals(objective.target())) {
            requireMob(objective.target(), problems);
        }
        for (ItemReward item : quest.reward().items()) {
            requireIn(BuiltInRegistries.ITEM, item.item(), "objet", problems);
        }
        return problems;
    }

    public static DataRegistry<com.arcadia.dungeon.core.sanctuary.SanctuaryLayout> sanctuaries() {
        return new DataRegistry<>("dungeon_sanctuary", com.arcadia.dungeon.core.sanctuary.SanctuaryLayout::parse,
                layout -> List.of());
    }

    /** L'identifiant du fichier est celui de l'entité : elle doit exister et être un ennemi du mod. */
    public static List<String> enemyProblems(EnemyDefinition definition) {
        List<String> problems = new ArrayList<>();
        ResourceLocation id = ResourceLocation.tryParse(definition.id());
        if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)
                || !ModEnemies.enemies().contains(BuiltInRegistries.ENTITY_TYPE.get(id))) {
            problems.add("« " + definition.id() + " » n'est pas un ennemi du mod");
        }
        return problems;
    }

    static List<String> classProblems(ClassDefinition definition) {
        List<String> problems = new ArrayList<>();
        for (KitEntry entry : definition.kit()) {
            requireIn(BuiltInRegistries.ITEM, entry.item(), "objet", problems);
        }
        return problems;
    }

    public static List<String> dungeonProblems(DungeonDefinition definition) {
        List<String> problems = new ArrayList<>();
        for (MobGroup group : definition.mobGroups()) {
            requireMob(group.entity(), problems);
        }
        requireMob(definition.boss().entity(), problems);
        for (Reinforcement reinforcement : definition.boss().phaseTwo().reinforcements()) {
            requireMob(reinforcement.entity(), problems);
        }
        for (EffectSpec effect : definition.boss().phaseTwo().effects()) {
            requireIn(BuiltInRegistries.MOB_EFFECT, effect.effect(), "effet", problems);
        }
        for (ItemReward item : definition.rewards().items()) {
            requireIn(BuiltInRegistries.ITEM, item.item(), "objet", problems);
        }
        return problems;
    }

    /** Clé d'ennemi ({@link com.arcadia.dungeon.entity.enemy.EnemyKey}) : créature enregistrée ou générique connu. */
    private static void requireMob(String id, List<String> problems) {
        String problem = com.arcadia.dungeon.entity.enemy.EnemyKey.problem(id);
        if (problem != null) {
            problems.add(problem);
        }
    }

    private static boolean requireIn(Registry<?> registry, String id, String label, List<String> problems) {
        ResourceLocation location = ResourceLocation.tryParse(id);
        if (location == null || !registry.containsKey(location)) {
            problems.add(label + " inconnu : « " + id + " »");
            return false;
        }
        return true;
    }
}
