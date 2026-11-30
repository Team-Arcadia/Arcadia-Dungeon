package com.arcadia.dungeon.mist;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Gardé avec le monde : teinte de la boule et version de la salle déjà bâtie. */
public final class MistState extends SavedData {

    private static final String NAME = "arcadia_dungeon_mist";
    private int tint = OrbTint.BLUE.ordinal();
    private int built;

    public static MistState get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(MistState::new, MistState::load), NAME);
    }

    private static MistState load(CompoundTag tag, HolderLookup.Provider registries) {
        MistState state = new MistState();
        state.tint = OrbTint.byIndex(tag.getInt("tint")).ordinal();
        state.built = tag.getInt("built");
        return state;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("tint", tint);
        tag.putInt("built", built);
        return tag;
    }

    public OrbTint tint() {
        return OrbTint.byIndex(tint);
    }

    void setTint(OrbTint value) {
        tint = value.ordinal();
        setDirty();
    }

    int built() {
        return built;
    }

    void setBuilt(int version) {
        built = version;
        setDirty();
    }
}
