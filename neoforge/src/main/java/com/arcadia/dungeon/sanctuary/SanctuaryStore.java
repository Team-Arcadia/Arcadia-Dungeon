package com.arcadia.dungeon.sanctuary;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le lieu central posé (un seul par monde), enregistré avec le monde : dimension, étendue et point d'arrivée. Sert au
 * retour en fin de partie : qui est parti du lieu central y revient, à l'arrivée.
 */
public final class SanctuaryStore extends SavedData {

    private static final String NAME = "arcadia_dungeon_sanctuary";

    /** Lieu posé : étendue en coordonnées absolues, arrivée et orientation. */
    public record Site(ResourceKey<Level> dimension, BoundingBox bounds, double x, double y, double z, float yaw) {

        public boolean contains(ResourceKey<Level> level, double px, double py, double pz) {
            return level == dimension && bounds.isInside(BlockPos.containing(px, py, pz));
        }
    }

    private Site site;
    /** Numéro de la dernière pose : un personnage posé par une pose plus ancienne se retire de lui-même. */
    private long stamp;
    /** Version des blocs du lieu posé ({@link SanctuaryService#HALL_VERSION}) ; 0 : posé avant qu'on la compte. */
    private int hallVersion;

    private SanctuaryStore() {}

    public static SanctuaryStore get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(SanctuaryStore::new, SanctuaryStore::load), NAME);
    }

    /** Le lieu posé, {@code null} s'il n'y en a pas. */
    public Site site() {
        return site;
    }

    public void set(Site value) {
        site = value;
        stamp++;
        setDirty();
    }

    public int hallVersion() {
        return hallVersion;
    }

    public void hallVersion(int value) {
        hallVersion = value;
        setDirty();
    }

    /** Numéro de la pose en cours (change à chaque pose ou retrait). */
    public long stamp() {
        return stamp;
    }

    /**
     * Instantané pris au lieu central : la position enregistrée devient l'arrivée (retour au lieu central à la fin de
     * la partie, quelle qu'en soit l'issue).
     */
    public static void redirect(ServerPlayer player, CompoundTag snapshot) {
        Site here = get(player.server).site();
        if (here == null || !snapshot.contains("x")) {
            return;
        }
        ResourceLocation dimension = ResourceLocation.tryParse(snapshot.getString("dimension"));
        if (dimension == null || !here.contains(ResourceKey.create(Registries.DIMENSION, dimension),
                snapshot.getDouble("x"), snapshot.getDouble("y"), snapshot.getDouble("z"))) {
            return;
        }
        snapshot.putDouble("x", here.x());
        snapshot.putDouble("y", here.y());
        snapshot.putDouble("z", here.z());
        snapshot.putFloat("yaw", here.yaw());
        snapshot.putFloat("pitch", 0);
    }

    // ---------------------------------------------------------------- NBT

    /** Lecture du NBT sauvegardé (publique pour les tests d'aller-retour). */
    public static SanctuaryStore load(CompoundTag tag, HolderLookup.Provider registries) {
        SanctuaryStore store = new SanctuaryStore();
        store.stamp = tag.getLong("stamp");
        store.hallVersion = tag.getInt("hall_version");
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("dimension"));
        int[] box = tag.getIntArray("bounds");
        if (dimension != null && box.length == 6) {
            store.site = new Site(ResourceKey.create(Registries.DIMENSION, dimension),
                    new BoundingBox(box[0], box[1], box[2], box[3], box[4], box[5]),
                    tag.getDouble("x"), tag.getDouble("y"), tag.getDouble("z"), tag.getFloat("yaw"));
        }
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("stamp", stamp);
        tag.putInt("hall_version", hallVersion);
        if (site != null) {
            tag.putString("dimension", site.dimension().location().toString());
            BoundingBox b = site.bounds();
            tag.putIntArray("bounds", new int[] {b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()});
            tag.putDouble("x", site.x());
            tag.putDouble("y", site.y());
            tag.putDouble("z", site.z());
            tag.putFloat("yaw", site.yaw());
        }
        return tag;
    }
}
