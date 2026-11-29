package com.arcadia.dungeon.world;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Dimension vide où les donjons sont construits (définie par les JSON du mod). */
public final class DungeonDimension {

    public static final ResourceKey<Level> KEY =
            ResourceKey.create(Registries.DIMENSION, ArcadiaDungeon.id("dungeon"));

    private DungeonDimension() {}
}
