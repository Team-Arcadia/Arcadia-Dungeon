package com.arcadia.dungeon.talent;

import com.arcadia.dungeon.core.talent.TalentBuild;
import com.arcadia.dungeon.player.PlayerData;
import com.arcadia.dungeon.player.PlayerSection;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Talents des joueurs, par classe (rangs achetés, compétences des deux emplacements, points donnés en plus), dans le
 * fichier de chaque joueur ({@link PlayerData}), à part de la progression et de l'inventaire. Écrits seulement quand
 * ils changent.
 */
public final class TalentStore {

    /** Bornes de lecture : des données abîmées ne font jamais grossir la mémoire. */
    private static final int MAX_NODES = 64;
    private static final int MAX_CLASSES = 32;

    /** Points donnés en plus des niveaux par le menu d'administration, au plus {@value #MAX_BONUS} par classe. */
    public static final int MAX_BONUS = 100;

    /** Talents d'un joueur, par classe. */
    static final class Talents {
        final Map<String, TalentBuild> builds = new HashMap<>();
        final Map<String, Integer> bonuses = new HashMap<>();
    }

    public static final PlayerSection<Talents> SECTION = new PlayerSection<>("talents", TalentStore::read,
            TalentStore::write, Talents::new);

    private static TalentStore cached;

    private final PlayerData data;

    private TalentStore(PlayerData data) {
        this.data = data;
    }

    /** Vue sur d'autres données des joueurs (tests de migration). */
    public static TalentStore of(PlayerData data) {
        return new TalentStore(data);
    }

    public static TalentStore get(MinecraftServer server) {
        PlayerData data = PlayerData.get(server);
        TalentStore store = cached;
        if (store == null || store.data != data) {
            store = new TalentStore(data);
            cached = store;
        }
        return store;
    }

    /** Choix du joueur pour la classe, vides s'il n'en a fait aucun. */
    public TalentBuild build(UUID player, String classId) {
        TalentBuild build = data.read(player, SECTION).builds.get(classId);
        return build != null ? build : TalentBuild.EMPTY;
    }

    /** Enregistre les choix du joueur pour la classe. */
    public void put(UUID player, String classId, TalentBuild build) {
        if (build.equals(build(player, classId))) {
            return;
        }
        Talents talents = data.read(player, SECTION);
        if (build.equals(TalentBuild.EMPTY)) {
            talents.builds.remove(classId);
        } else {
            talents.builds.put(classId, build);
        }
        data.changed(player);
    }

    public int bonus(UUID player, String classId) {
        Integer value = data.read(player, SECTION).bonuses.get(classId);
        return value == null ? 0 : value;
    }

    /** Fixe les points donnés en plus, bornés de 0 à {@value #MAX_BONUS}. */
    public void setBonus(UUID player, String classId, int value) {
        int clamped = Math.max(0, Math.min(MAX_BONUS, value));
        if (clamped == bonus(player, classId)) {
            return;
        }
        Talents talents = data.read(player, SECTION);
        if (clamped == 0) {
            talents.bonuses.remove(classId);
        } else {
            talents.bonuses.put(classId, clamped);
        }
        data.changed(player);
    }

    // ---------------------------------------------------------------- NBT

    /** Talents à l'ancien format {uuid: {classe: talents}}, détachés en mémoire (tests d'aller-retour). */
    public static TalentStore load(CompoundTag tag, HolderLookup.Provider registries) {
        return new TalentStore(PlayerData.detached(SECTION, tag));
    }

    /** Talents des joueurs en mémoire à l'ancien format (tests d'aller-retour). */
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return data.export(SECTION, tag);
    }

    private static Talents read(CompoundTag classes) {
        Talents talents = new Talents();
        for (String classId : classes.getAllKeys()) {
            if (talents.builds.size() >= MAX_CLASSES) {
                break;
            }
            CompoundTag entry = classes.getCompound(classId);
            TalentBuild build = readBuild(entry);
            if (!build.equals(TalentBuild.EMPTY)) {
                talents.builds.put(classId, build);
            }
            int bonus = Math.max(0, Math.min(MAX_BONUS, entry.getInt("bonus")));
            if (bonus > 0) {
                talents.bonuses.put(classId, bonus);
            }
        }
        return talents;
    }

    private static CompoundTag write(Talents talents) {
        CompoundTag classes = new CompoundTag();
        talents.builds.forEach((classId, build) -> classes.put(classId, writeBuild(build)));
        talents.bonuses.forEach((classId, bonus) -> {
            CompoundTag entry = classes.contains(classId) ? classes.getCompound(classId) : writeBuild(TalentBuild.EMPTY);
            entry.putInt("bonus", bonus);
            classes.put(classId, entry);
        });
        return classes;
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
