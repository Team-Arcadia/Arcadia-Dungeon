package com.arcadia.dungeon.world;

import com.arcadia.dungeon.core.generation.GenerationSettings;
import com.arcadia.dungeon.core.grid.Grid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * Emplacements des instances, mémorisés avec le monde. Une partie occupe un emplacement avec
 * l'étendue de son donjon ; il est libéré après le nettoyage et réutilisé ensuite. Un emplacement
 * encore occupé au démarrage vient d'une partie perdue à l'arrêt : il est à nettoyer.
 */
public final class InstanceSlots extends SavedData {

    /** Écart entre deux instances : plus large que le plus grand donjon autorisé. */
    public static final int SPACING = 1024;
    private static final int BASE_Y = 64;
    private static final String NAME = "arcadia_dungeon_slots";

    static {
        if ((2 * GenerationSettings.RADIUS_LIMIT + 2) * Grid.CELL >= SPACING) {
            throw new IllegalStateException("instances trop rapprochées");
        }
    }

    /** Emplacement pris par une partie. */
    public record Slot(int index, BlockPos origin, BoundingBox bounds) {}

    private int next;
    private final TreeSet<Integer> free = new TreeSet<>();
    private final Map<Integer, BoundingBox> occupied = new TreeMap<>();

    private InstanceSlots() {}

    /** Lecture du NBT sauvegardé (publique pour les tests d'aller-retour). */
    public static InstanceSlots load(CompoundTag tag, HolderLookup.Provider registries) {
        InstanceSlots slots = new InstanceSlots();
        slots.next = tag.getInt("next");
        for (int index : tag.getIntArray("free")) {
            slots.free.add(index);
        }
        ListTag used = tag.getList("occupied", Tag.TAG_COMPOUND);
        for (int i = 0; i < used.size(); i++) {
            CompoundTag entry = used.getCompound(i);
            int[] box = entry.getIntArray("bounds");
            if (box.length == 6) {
                slots.occupied.put(entry.getInt("index"),
                        new BoundingBox(box[0], box[1], box[2], box[3], box[4], box[5]));
            }
        }
        return slots;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("next", next);
        tag.putIntArray("free", free.stream().mapToInt(Integer::intValue).toArray());
        ListTag used = new ListTag();
        occupied.forEach((index, box) -> {
            CompoundTag entry = new CompoundTag();
            entry.putInt("index", index);
            entry.putIntArray("bounds", new int[] {
                    box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()});
            used.add(entry);
        });
        tag.put("occupied", used);
        return tag;
    }

    public static InstanceSlots of(ServerLevel level) {
        return level.getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(InstanceSlots::new, InstanceSlots::load), NAME);
    }

    /** Origine d'un emplacement neuf, jamais réutilisé (commande {@code generate}). */
    public static BlockPos allocate(ServerLevel level) {
        InstanceSlots slots = of(level);
        BlockPos origin = new BlockPos(slots.next * SPACING, BASE_Y, 0);
        slots.next++;
        slots.setDirty();
        return origin;
    }

    /**
     * Occupe le premier emplacement libre.
     *
     * @param base   origine de l'emplacement 0 (le bloc {@code y} compris)
     * @param bounds étendue du donjon selon son origine
     */
    public static Slot claim(ServerLevel level, BlockPos base, Function<BlockPos, BoundingBox> bounds) {
        InstanceSlots slots = of(level);
        Integer reused = slots.free.pollFirst();
        int index = reused != null ? reused : slots.next++;
        BlockPos origin = base.offset(index * SPACING, 0, 0);
        BoundingBox box = bounds.apply(origin);
        slots.occupied.put(index, box);
        slots.setDirty();
        return new Slot(index, origin, box);
    }

    /** À appeler une fois l'emplacement nettoyé. */
    public static void release(ServerLevel level, int index) {
        InstanceSlots slots = of(level);
        if (slots.occupied.remove(index) != null) {
            slots.free.add(index);
            slots.setDirty();
        }
    }

    /** Emplacements occupés, avec leur étendue. */
    public static Map<Integer, BoundingBox> occupied(ServerLevel level) {
        return Map.copyOf(of(level).occupied);
    }
}
