package com.arcadia.dungeon.data;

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
import net.minecraft.world.entity.MobCategory;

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

    static List<String> classProblems(ClassDefinition definition) {
        List<String> problems = new ArrayList<>();
        for (KitEntry entry : definition.kit()) {
            requireIn(BuiltInRegistries.ITEM, entry.item(), "objet", problems);
        }
        return problems;
    }

    static List<String> dungeonProblems(DungeonDefinition definition) {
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

    private static void requireMob(String id, List<String> problems) {
        if (requireIn(BuiltInRegistries.ENTITY_TYPE, id, "entité", problems)
                && BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id)).getCategory() == MobCategory.MISC) {
            problems.add("« " + id + " » n'est pas une créature");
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
