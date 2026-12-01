package com.arcadia.dungeon.creator;

import com.arcadia.dungeon.core.creator.CreatorAssembly;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.kit.Kit;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Plan d'une partie : celui de l'assembleur par seed, ou celui des réglages du Créateur pour un donjon créé ou une
 * partie test. Appelé par la construction de l'instance.
 */
public final class CreatorLayouts {

    /** Réglages par identifiant de donjon (donjons créés et parties test en cours). */
    private static final Map<String, CreatorSpec> SPECS = new ConcurrentHashMap<>();

    private CreatorLayouts() {}

    public static Layout layout(DungeonDefinition definition, Kit kit, long seed) {
        CreatorSpec spec = SPECS.get(definition.id());
        return spec == null ? DungeonAssembler.assemble(kit, seed) : CreatorAssembly.layout(kit, spec, seed);
    }

    /**
     * Plan à calculer plus tard, hors du thread serveur : la spécification est lue tout de suite (thread serveur),
     * le calcul (pur) ne touche plus à rien de partagé.
     */
    public static java.util.function.Supplier<Layout> planner(DungeonDefinition definition, Kit kit, long seed) {
        CreatorSpec spec = SPECS.get(definition.id());
        return spec == null ? () -> DungeonAssembler.assemble(kit, seed) : () -> CreatorAssembly.layout(kit, spec, seed);
    }

    static void put(String dungeonId, CreatorSpec spec) {
        SPECS.put(dungeonId, spec);
    }

    static void remove(String dungeonId) {
        SPECS.remove(dungeonId);
    }

    static boolean has(String dungeonId) {
        return SPECS.containsKey(dungeonId);
    }

    static void clear() {
        SPECS.clear();
    }
}
