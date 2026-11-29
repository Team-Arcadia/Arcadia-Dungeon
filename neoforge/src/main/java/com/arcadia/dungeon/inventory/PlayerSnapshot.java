package com.arcadia.dungeon.inventory;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.GameType;

/**
 * État complet d'un joueur, en NBT : inventaire (armure et main secondaire comprises), mode de jeu,
 * expérience, santé, faim, effets et position.
 */
public final class PlayerSnapshot {

    private PlayerSnapshot() {}

    public static CompoundTag capture(ServerPlayer player) {
        CompoundTag tag = new CompoundTag();
        tag.put("inventory", player.getInventory().save(new ListTag()));
        tag.putInt("selected_slot", player.getInventory().selected);
        tag.putString("game_mode", player.gameMode.getGameModeForPlayer().getName());
        tag.putInt("xp_level", player.experienceLevel);
        tag.putInt("xp_total", player.totalExperience);
        tag.putFloat("xp_progress", player.experienceProgress);
        tag.putFloat("health", player.getHealth());
        tag.putInt("food", player.getFoodData().getFoodLevel());
        tag.putFloat("saturation", player.getFoodData().getSaturationLevel());
        ListTag effects = new ListTag();
        for (MobEffectInstance effect : player.getActiveEffects()) {
            effects.add(effect.save());
        }
        tag.put("effects", effects);
        tag.putString("dimension", player.level().dimension().location().toString());
        tag.putDouble("x", player.getX());
        tag.putDouble("y", player.getY());
        tag.putDouble("z", player.getZ());
        tag.putFloat("yaw", player.getYRot());
        tag.putFloat("pitch", player.getXRot());
        return tag;
    }

    /**
     * Remet le joueur dans l'état enregistré.
     *
     * @throws IllegalStateException si l'enregistrement est illisible ; le joueur peut alors être
     *                               à moitié restauré, l'enregistrement doit être gardé
     */
    public static void restore(ServerPlayer player, CompoundTag tag, Teleporter teleporter) {
        if (!tag.contains("inventory", Tag.TAG_LIST)) {
            throw new IllegalStateException("enregistrement sans inventaire");
        }
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("dimension"));
        ServerLevel level = dimension == null ? null
                : player.server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        if (level == null) {
            // Dimension disparue : le point d'apparition du monde.
            level = player.server.overworld();
        }
        player.getInventory().clearContent();
        player.getInventory().load(tag.getList("inventory", Tag.TAG_COMPOUND));
        player.getInventory().selected = Math.clamp(tag.getInt("selected_slot"), 0, 8);
        player.setGameMode(GameType.byName(tag.getString("game_mode"), GameType.SURVIVAL));
        player.experienceLevel = tag.getInt("xp_level");
        player.totalExperience = tag.getInt("xp_total");
        player.experienceProgress = tag.getFloat("xp_progress");
        player.removeAllEffects();
        ListTag effects = tag.getList("effects", Tag.TAG_COMPOUND);
        for (int i = 0; i < effects.size(); i++) {
            MobEffectInstance effect = MobEffectInstance.load(effects.getCompound(i));
            if (effect != null) {
                player.addEffect(effect);
            }
        }
        player.getFoodData().setFoodLevel(tag.getInt("food"));
        player.getFoodData().setSaturation(tag.getFloat("saturation"));
        player.setHealth(Math.max(1, Math.min(tag.getFloat("health"), player.getMaxHealth())));
        player.clearFire();
        player.fallDistance = 0;
        if (tag.contains("x")) {
            teleporter.teleport(player, level, tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"),
                    tag.getFloat("yaw"), tag.getFloat("pitch"));
        } else {
            var spawn = level.getSharedSpawnPos();
            teleporter.teleport(player, level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
        }
        player.inventoryMenu.broadcastChanges();
    }

    /** Déplacement autorisé par le mod, malgré la protection des parties. */
    @FunctionalInterface
    public interface Teleporter {
        void teleport(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch);
    }
}
