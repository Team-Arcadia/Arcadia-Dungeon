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
import com.arcadia.dungeon.player.PlayerData;
import com.arcadia.dungeon.player.PlayerSection;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Équipement de donjon des joueurs (sac, pièces portées, compteur de tirages), dans le fichier de chaque joueur
 * ({@link PlayerData}), à part de l'inventaire vanilla et de son isolation : une restauration ratée ou une déconnexion
 * n'y touchent jamais. Chaque changement passe par {@link #change} et n'est écrit que s'il change le sac.
 */
public final class GearStore {

    private static final String DRAWS = "draws";

    /** Sac et tirages de butin déjà faits (sel de la graine du butin, une valeur par partie). */
    static final class Gear {
        GearBag bag = new GearBag();
        long draws;
    }

    public static final PlayerSection<Gear> SECTION = new PlayerSection<>("gear", GearStore::readGear,
            GearStore::writeGear, Gear::new);

    private static GearStore cached;

    private final PlayerData data;

    private GearStore(PlayerData data) {
        this.data = data;
    }

    /** Vue sur d'autres données des joueurs (tests de migration). */
    public static GearStore of(PlayerData data) {
        return new GearStore(data);
    }

    public static GearStore get(MinecraftServer server) {
        PlayerData data = PlayerData.get(server);
        GearStore store = cached;
        if (store == null || store.data != data) {
            store = new GearStore(data);
            cached = store;
        }
        return store;
    }

    /** Sac du joueur, vide s'il n'en a pas ; à ne pas modifier hors de {@link #change}. */
    public GearBag bag(UUID player) {
        return data.read(player, SECTION).bag;
    }

    /** Modifie le sac du joueur ; marqué à écrire seulement si le sac a changé. */
    public <T> T change(UUID player, java.util.function.Function<GearBag, T> action) {
        GearBag bag = bag(player);
        int next = bag.nextId();
        List<GearPiece> pieces = bag.pieces();
        Map<GearSlot, Integer> worn = Map.copyOf(bag.wornIds());
        T result = action.apply(bag);
        if (bag.nextId() != next || !pieces.equals(bag.pieces()) || !worn.equals(Map.copyOf(bag.wornIds()))) {
            data.changed(player);
        }
        return result;
    }

    /** Nombre de tirages de butin déjà faits par le joueur. */
    public long draws(UUID player) {
        return data.read(player, SECTION).draws;
    }

    /** Numéro du prochain tirage du joueur, puis compteur avancé et marqué à écrire. */
    public long nextDraw(UUID player) {
        Gear gear = data.read(player, SECTION);
        long draw = gear.draws;
        gear.draws = draw + 1;
        data.changed(player);
        return draw;
    }

    /** Fixe le compteur de tirages (tests). */
    public void setDraws(UUID player, long value) {
        Gear gear = data.read(player, SECTION);
        if (gear.draws != Math.max(0, value)) {
            gear.draws = Math.max(0, value);
            data.changed(player);
        }
    }

    /** Vrai si une donnée d'un joueur en mémoire attend d'être écrite. */
    public boolean isDirty() {
        return data.anyDirty();
    }

    // ---------------------------------------------------------------- NBT

    /** Équipements à l'ancien format {uuid: sac}, détachés en mémoire (tests d'aller-retour). */
    public static GearStore load(CompoundTag tag, HolderLookup.Provider registries) {
        return new GearStore(PlayerData.detached(SECTION, tag));
    }

    /** Équipements des joueurs en mémoire à l'ancien format (tests d'aller-retour). */
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return data.export(SECTION, tag);
    }

    private static Gear readGear(CompoundTag entry) {
        Gear gear = new Gear();
        gear.bag = readBag(entry);
        gear.draws = Math.max(0, entry.getLong(DRAWS));
        return gear;
    }

    private static CompoundTag writeGear(Gear gear) {
        if (gear.draws == 0 && gear.bag.size() == 0 && gear.bag.nextId() <= 1) {
            return null;
        }
        CompoundTag tag = writeBag(gear.bag);
        if (gear.draws > 0) {
            tag.putLong(DRAWS, gear.draws);
        }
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
