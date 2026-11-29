package com.arcadia.dungeon.core.grid;

/** Position en blocs, indépendante de Minecraft. */
public record BlockPoint(int x, int y, int z) {

    public BlockPoint plus(BlockPoint other) {
        return new BlockPoint(x + other.x, y + other.y, z + other.z);
    }
}
