package com.arcadia.dungeon.gear;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.GearBag;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.GearSpecial;
import com.arcadia.dungeon.core.gear.GearStat;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.gear.StatRoll;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Équipement de donjon des joueurs (sac et pièces portées), enregistré avec le monde, à part de l'inventaire vanilla
 * et de son isolation : une restauration ratée ou une déconnexion n'y touchent jamais. Chaque changement passe par
 * {@link #change} et marque les données à sauvegarder.
 */
public final class GearStore extends SavedData {

    private static final String NAME = "arcadia_dungeon_gear";
    private static final String DRAWS = "draws";

    private final Map<UUID, GearBag> bags = new HashMap<>();
    /** Tirages de butin déjà faits par joueur : sel de la graine du butin (une valeur par partie). */
    private final Map<UUID, Long> draws = new HashMap<>();

    private GearStore() {}

    public static GearStore get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(GearStore::new, GearStore::load), NAME);
    }

    /** Sac du joueur, vide s'il n'en a pas ; à ne pas modifier hors de {@link #change}. */
    public GearBag bag(UUID player) {
        GearBag bag = bags.get(player);
        return bag != null ? bag : new GearBag();
    }

    /** Modifie le sac du joueur et marque les données à sauvegarder. */
    public <T> T change(UUID player, java.util.function.Function<GearBag, T> action) {
        GearBag bag = bags.computeIfAbsent(player, id -> new GearBag());
        T result = action.apply(bag);
        setDirty();
        return result;
    }

    /** Nombre de tirages de butin déjà faits par le joueur. */
    public long draws(UUID player) {
        return draws.getOrDefault(player, 0L);
    }

    /** Numéro du prochain tirage du joueur, puis compteur avancé et marqué à sauvegarder. */
    public long nextDraw(UUID player) {
        long draw = draws(player);
        draws.put(player, draw + 1);
        setDirty();
        return draw;
    }

    /** Fixe le compteur de tirages (tests). */
    public void setDraws(UUID player, long value) {
        draws.put(player, Math.max(0, value));
        setDirty();
    }

    // ---------------------------------------------------------------- NBT

    /** Lecture du NBT sauvegardé (publique pour les tests d'aller-retour). */
    public static GearStore load(CompoundTag tag, HolderLookup.Provider registries) {
        GearStore store = new GearStore();
        for (String key : tag.getAllKeys()) {
            try {
                UUID player = UUID.fromString(key);
                CompoundTag entry = tag.getCompound(key);
                store.bags.put(player, readBag(entry));
                if (entry.getLong(DRAWS) > 0) {
                    store.draws.put(player, entry.getLong(DRAWS));
                }
            } catch (IllegalArgumentException e) {
                ArcadiaDungeon.LOGGER.error("Équipement {} illisible, ignoré : {}", key, e.getMessage());
            }
        }
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        bags.forEach((player, bag) -> tag.put(player.toString(), writeBag(bag)));
        draws.forEach((player, count) -> {
            if (!tag.contains(player.toString())) {
                tag.put(player.toString(), writeBag(new GearBag()));
            }
            tag.getCompound(player.toString()).putLong(DRAWS, count);
        });
        return tag;
    }

    private static CompoundTag writeBag(GearBag bag) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("next", bag.nextId());
        ListTag pieces = new ListTag();
        bag.pieces().forEach(piece -> pieces.add(writePiece(piece)));
        tag.put("pieces", pieces);
        CompoundTag worn = new CompoundTag();
        bag.wornIds().forEach((slot, id) -> worn.putInt(slot.id(), id));
        tag.put("worn", worn);
        return tag;
    }

    private static GearBag readBag(CompoundTag tag) {
        List<GearPiece> pieces = new ArrayList<>();
        ListTag list = tag.getList("pieces", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            try {
                pieces.add(readPiece(list.getCompound(i)));
            } catch (IllegalArgumentException e) {
                ArcadiaDungeon.LOGGER.error("Pièce d'équipement illisible, ignorée : {}", e.getMessage());
            }
        }
        Map<GearSlot, Integer> worn = new EnumMap<>(GearSlot.class);
        CompoundTag wornTag = tag.getCompound("worn");
        for (String key : wornTag.getAllKeys()) {
            GearSlot slot = GearSlot.byId(key);
            if (slot != null) {
                worn.put(slot, wornTag.getInt(key));
            }
        }
        return GearBag.restore(tag.getInt("next"), pieces, worn);
    }

    public static CompoundTag writePiece(GearPiece piece) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("id", piece.id());
        tag.putString("base", piece.baseId());
        tag.putString("name", piece.nameKey());
        tag.putString("slot", piece.slot().id());
        tag.putString("class", piece.classId());
        tag.putString("rarity", piece.rarity().id());
        tag.putInt("level", piece.itemLevel());
        ListTag stats = new ListTag();
        for (StatRoll roll : piece.stats()) {
            CompoundTag stat = new CompoundTag();
            stat.putString("stat", roll.stat().id());
            stat.putInt("value", roll.value());
            stats.add(stat);
        }
        tag.put("stats", stats);
        if (piece.special() != null) {
            tag.putString("special", piece.special().id());
            tag.putInt("special_value", piece.specialValue());
        }
        tag.putBoolean("fresh", piece.fresh());
        return tag;
    }

    public static GearPiece readPiece(CompoundTag tag) {
        GearSlot slot = GearSlot.byId(tag.getString("slot"));
        Rarity rarity = Rarity.byId(tag.getString("rarity"));
        List<StatRoll> stats = new ArrayList<>();
        ListTag list = tag.getList("stats", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            GearStat stat = GearStat.byId(list.getCompound(i).getString("stat"));
            if (stat == null) {
                throw new IllegalArgumentException("statistique inconnue " + list.getCompound(i).getString("stat"));
            }
            stats.add(new StatRoll(stat, list.getCompound(i).getInt("value")));
        }
        GearSpecial special = null;
        if (tag.contains("special")) {
            for (GearSpecial candidate : GearSpecial.values()) {
                if (candidate.id().equals(tag.getString("special"))) {
                    special = candidate;
                }
            }
        }
        return new GearPiece(tag.getInt("id"), tag.getString("base"), tag.getString("name"), slot,
                tag.getString("class"), rarity, tag.getInt("level"), stats, special,
                special == null ? 0 : tag.getInt("special_value"), tag.getBoolean("fresh"));
    }
}
