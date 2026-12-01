package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Ennemis qu'une entrée d'apparition peut nommer : les monstres du mod et ceux de Minecraft, hors boss et créatures
 * hors d'échelle. Le serveur refuse les autres à l'édition et à l'apparition ; le client en tire la liste de la
 * fenêtre Marqueur. Les registres sont les mêmes des deux côtés.
 */
public final class SpawnCatalog {

    /** Monstres refusés : boss, géants, les boss du mod (régent, champion des cimes : boss de salle, jamais en
     * vague) et la bannière du capitaine (plantée par lui seul). */
    private static final Set<String> DENIED = Set.of("minecraft:ender_dragon", "minecraft:wither", "minecraft:warden",
            "minecraft:elder_guardian", "minecraft:giant", "minecraft:illusioner",
            ArcadiaDungeon.MOD_ID + ":sanctum_regent", ArcadiaDungeon.MOD_ID + ":peaks_champion",
            ArcadiaDungeon.MOD_ID + ":peaks_banner");

    private static List<String> cached;

    private SpawnCatalog() {}

    /** Vrai si {@code id} est un monstre du mod ou de Minecraft accepté dans une vague. */
    public static boolean allowed(String id) {
        ResourceLocation key = id == null ? null : ResourceLocation.tryParse(id);
        if (key == null || DENIED.contains(id)
                || !key.getNamespace().equals("minecraft") && !key.getNamespace().equals(ArcadiaDungeon.MOD_ID)
                && !com.arcadia.dungeon.server.ServerSettings.extraMobNamespaces().contains(key.getNamespace())) {
            return false;
        }
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
        return type != null && type.getCategory() == MobCategory.MONSTER;
    }

    /** Identifiants acceptés, ceux du mod d'abord, puis par ordre alphabétique (liste gardée). */
    public static List<String> ids() {
        if (cached == null) {
            List<String> mod = new ArrayList<>();
            List<String> vanilla = new ArrayList<>();
            for (ResourceLocation key : BuiltInRegistries.ENTITY_TYPE.keySet()) {
                String id = key.toString();
                if (allowed(id)) {
                    (key.getNamespace().equals("minecraft") ? vanilla : mod).add(id);
                }
            }
            mod.sort(null);
            vanilla.sort(null);
            mod.addAll(vanilla);
            cached = List.copyOf(mod);
        }
        return cached;
    }
}
