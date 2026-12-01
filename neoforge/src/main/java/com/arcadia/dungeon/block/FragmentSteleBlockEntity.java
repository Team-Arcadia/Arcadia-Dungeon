package com.arcadia.dungeon.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Le fragment porté par une stèle (id de {@code dungeon_fragment}), envoyé au client avec le bloc : il sait ainsi quelle
 * stèle il n'a pas encore lue (lueur d'indice), jamais son texte.
 */
public final class FragmentSteleBlockEntity extends BlockEntity {

    /** Stèles chargées côté client : position → fragment (lu par la lueur d'indice). */
    public static final Map<Long, String> CLIENT = new ConcurrentHashMap<>();

    private String fragment = "";

    public FragmentSteleBlockEntity(BlockPos pos, BlockState state) {
        super(FragmentBlocks.FRAGMENT_STELE_ENTITY.get(), pos, state);
    }

    public String fragment() {
        return fragment;
    }

    public void setFragment(String fragment) {
        this.fragment = fragment == null ? "" : fragment;
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("fragment", fragment);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fragment = tag.getString("fragment");
        if (level != null && level.isClientSide()) {
            CLIENT.put(worldPosition.asLong(), fragment);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putString("fragment", fragment);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide()) {
            CLIENT.put(worldPosition.asLong(), fragment);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && level.isClientSide()) {
            CLIENT.remove(worldPosition.asLong());
        }
    }
}
