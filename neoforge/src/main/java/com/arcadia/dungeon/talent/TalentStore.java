package com.arcadia.dungeon.talent;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.talent.TalentBuild;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Talents des joueurs, par classe (rangs achetés, compétences des deux emplacements), enregistrés avec le monde, à
 * part de la progression et de l'inventaire. Chaque changement passe par {@link #put} et marque les données à
 * sauvegarder.
 */
public final class TalentStore extends SavedData {

    private static final String NAME = "arcadia_dungeon_talents";
    /** Bornes de lecture : des données abîmées ne font jamais grossir la mémoire. */
    private static final int MAX_NODES = 64;

    private final Map<UUID, Map<String, TalentBuild>> builds = new HashMap<>();

    private TalentStore() {}

    public static TalentStore get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(TalentStore::new, TalentStore::load), NAME);
    }

    /** Choix du joueur pour la classe, vides s'il n'en a fait aucun. */
    public TalentBuild build(UUID player, String classId) {
        Map<String, TalentBuild> perClass = builds.get(player);
        TalentBuild build = perClass == null ? null : perClass.get(classId);
        return build != null ? build : TalentBuild.EMPTY;
    }

    /** Enregistre les choix du joueur pour la classe. */
    public void put(UUID player, String classId, TalentBuild build) {
        Map<String, TalentBuild> perClass = builds.computeIfAbsent(player, id -> new HashMap<>());
        if (build.equals(TalentBuild.EMPTY)) {
            perClass.remove(classId);
        } else {
            perClass.put(classId, build);
        }
        setDirty();
    }

    // ---------------------------------------------------------------- NBT

    /** Lecture du NBT sauvegardé (publique pour les tests d'aller-retour). */
    public static TalentStore load(CompoundTag tag, HolderLookup.Provider registries) {
        TalentStore store = new TalentStore();
        for (String key : tag.getAllKeys()) {
            try {
                UUID player = UUID.fromString(key);
                CompoundTag classes = tag.getCompound(key);
                Map<String, TalentBuild> perClass = new HashMap<>();
                for (String classId : classes.getAllKeys()) {
                    perClass.put(classId, readBuild(classes.getCompound(classId)));
                }
                store.builds.put(player, perClass);
            } catch (IllegalArgumentException e) {
                ArcadiaDungeon.LOGGER.error("Talents {} illisibles, ignorés : {}", key, e.getMessage());
            }
        }
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        builds.forEach((player, perClass) -> {
            CompoundTag classes = new CompoundTag();
            perClass.forEach((classId, build) -> classes.put(classId, writeBuild(build)));
            tag.put(player.toString(), classes);
        });
        return tag;
    }

    private static CompoundTag writeBuild(TalentBuild build) {
        CompoundTag tag = new CompoundTag();
        CompoundTag ranks = new CompoundTag();
        build.ranks().forEach(ranks::putInt);
        tag.put("ranks", ranks);
        ListTag slots = new ListTag();
        build.slots().forEach(slot -> slots.add(StringTag.valueOf(slot)));
        tag.put("slots", slots);
        return tag;
    }

    private static TalentBuild readBuild(CompoundTag tag) {
        Map<String, Integer> ranks = new HashMap<>();
        CompoundTag rankTag = tag.getCompound("ranks");
        for (String node : rankTag.getAllKeys()) {
            if (ranks.size() < MAX_NODES) {
                ranks.put(node, Math.max(0, rankTag.getInt(node)));
            }
        }
        List<String> slots = new ArrayList<>();
        ListTag slotTag = tag.getList("slots", Tag.TAG_STRING);
        for (int i = 0; i < Math.min(2, slotTag.size()); i++) {
            slots.add(slotTag.getString(i));
        }
        return new TalentBuild(ranks, slots);
    }
}
