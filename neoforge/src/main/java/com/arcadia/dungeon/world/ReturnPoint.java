package com.arcadia.dungeon.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** Position d'un joueur avant son entrée en donjon, conservée avec ses données. */
public final class ReturnPoint {

    private static final String KEY = "arcadia_dungeon_return";

    private ReturnPoint() {}

    /** Ne remplace pas un point déjà mémorisé quand le joueur vient d'un autre donjon. */
    public static void remember(ServerPlayer player) {
        if (player.level().dimension() == DungeonDimension.KEY) {
            return;
        }
        CompoundTag tag = new CompoundTag();
        tag.putString("dimension", player.level().dimension().location().toString());
        tag.putDouble("x", player.getX());
        tag.putDouble("y", player.getY());
        tag.putDouble("z", player.getZ());
        tag.putFloat("yaw", player.getYRot());
        tag.putFloat("pitch", player.getXRot());
        player.getPersistentData().put(KEY, tag);
    }

    /** @return faux si le joueur n'est ni en donjon ni attendu quelque part */
    public static boolean sendBack(ServerPlayer player) {
        CompoundTag tag = player.getPersistentData().getCompound(KEY);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("dimension"));
        ServerLevel level = tag.isEmpty() || id == null
                ? null
                : player.server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (level != null) {
            player.teleportTo(level, tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"),
                    tag.getFloat("yaw"), tag.getFloat("pitch"));
        } else if (player.level().dimension() == DungeonDimension.KEY) {
            ServerLevel overworld = player.server.getLevel(Level.OVERWORLD);
            BlockPos spawn = overworld.getSharedSpawnPos();
            player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
        } else {
            return false;
        }
        player.getPersistentData().remove(KEY);
        return true;
    }
}
