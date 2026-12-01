package com.arcadia.dungeon.mist;

import com.arcadia.dungeon.player.PlayerAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Point de départ d'un voyage dans la brume, porté par le joueur ({@link PlayerAttachments#MIST_ORIGIN} : écrit avec
 * ses données, gardé à la déconnexion, à la mort et au changement de dimension). L'ancien emplacement (données
 * persistantes brutes, perdues à la mort) est repris à la première lecture.
 */
final class MistOrigin {

    /** Ancien emplacement, dans {@code getPersistentData()}. */
    static final String KEY = "arcadia_dungeon_mist_origin";

    private MistOrigin() {}

    static boolean has(ServerPlayer player) {
        return !origin(player).isEmpty();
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
        player.setData(PlayerAttachments.MIST_ORIGIN, tag);
    }

    /** Ramène le joueur à son point de départ (repli : point d'apparition du monde) et oublie le point. */
    static void restore(ServerPlayer player) {
        CompoundTag tag = origin(player);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("dimension"));
        ServerLevel level = tag.isEmpty() || id == null
                ? null : player.server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        player.removeData(PlayerAttachments.MIST_ORIGIN);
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

    /** Point gardé (vide sans voyage) ; l'ancien emplacement est déplacé dans la donnée du joueur. */
    private static CompoundTag origin(ServerPlayer player) {
        CompoundTag legacy = player.getPersistentData();
        if (legacy.contains(KEY, Tag.TAG_COMPOUND)) {
            CompoundTag moved = legacy.getCompound(KEY);
            legacy.remove(KEY);
            if (!moved.isEmpty() && !player.hasData(PlayerAttachments.MIST_ORIGIN)) {
                player.setData(PlayerAttachments.MIST_ORIGIN, moved);
            }
        }
        return player.hasData(PlayerAttachments.MIST_ORIGIN) ? player.getData(PlayerAttachments.MIST_ORIGIN)
                : EMPTY;
    }

    private static final CompoundTag EMPTY = new CompoundTag();
}
