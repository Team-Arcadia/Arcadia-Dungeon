package com.arcadia.dungeon.core.gear;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Butin d'un donjon ({@code dungeon_loot/<donjon>.json}, même identifiant que le donjon) : une table par source,
 * chacune facultative.
 */
public record DungeonLoot(String id, Map<LootSource, LootTable> tables) {

    public DungeonLoot {
        tables = tables.isEmpty() ? Map.of() : new EnumMap<>(tables);
    }

    public Optional<LootTable> table(LootSource source) {
        return Optional.ofNullable(tables.get(source));
    }
}
