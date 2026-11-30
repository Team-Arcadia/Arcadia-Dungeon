package com.arcadia.dungeon.mist;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** Point de départ d'un voyage dans la brume, gardé dans les données du joueur (survit à la déconnexion). */
final class MistOrigin {

    static final String KEY = "arcadia_dungeon_mist_origin";

    private MistOrigin() {}

    static boolean has(ServerPlayer player) {
        return player.getPersistentData().contains(KEY);
    }

    /** Mémorise la position actuelle ; un point déjà gardé (voyage non fini) n'est pas remplacé. */
    static void remember(ServerPlayer player) {
        if (has(player)) {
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

    /** Ramène le joueur à son point de départ (repli : point d'apparition du monde) et oublie le point. */
    static void restore(ServerPlayer player) {
        CompoundTag tag = player.getPersistentData().getCompound(KEY);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("dimension"));
        ServerLevel level = tag.isEmpty() || id == null
                ? null : player.server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        player.getPersistentData().remove(KEY);
        if (level == null) {
            toSpawn(player);
            return;
        }
        player.teleportTo(level, tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"),
                tag.getFloat("yaw"), tag.getFloat("pitch"));
        player.setDeltaMovement(0, 0, 0);
    }

    static void toSpawn(ServerPlayer player) {
        ServerLevel overworld = player.server.getLevel(Level.OVERWORLD);
        BlockPos spawn = overworld.getSharedSpawnPos();
        player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
    }
}
