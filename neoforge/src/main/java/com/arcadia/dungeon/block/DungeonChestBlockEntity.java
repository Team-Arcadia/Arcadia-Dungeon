package com.arcadia.dungeon.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Coffre de donjon posé : garde qui l'a déjà ouvert (état ouvert par joueur, gardé avec le monde). Le butin non pris
 * vit dans {@link com.arcadia.dungeon.gear.ChestLootService}, lié à la partie ; le client n'a besoin que de l'état du
 * bloc (orientation, allure) et des messages d'ouverture.
 */
public final class DungeonChestBlockEntity extends BlockEntity implements com.arcadia.dungeon.model.ClipHost {

    private static final String OPENED = "opened";
    /** Joueurs retenus au plus (bien au-delà d'un groupe). */
    private static final int MAX_OPENED = 64;

    private final Set<UUID> opened = new HashSet<>();

    public DungeonChestBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.DUNGEON_CHEST_ENTITY.get(), pos, state);
    }

    private static final String CLIP = "clip";
    /** État de clip forcé : envoyé aux clients à son changement, jamais écrit sur disque. */
    private String clip = "";

    @Override
    public String clipState() {
        return clip;
    }

    @Override
    public void playState(String state) {
        String next = state == null ? "" : state;
        if (next.equals(clip)) {
            return;
        }
        clip = next;
        if (level != null && !level.isClientSide) {
            // Paquet du bloc-entité aux joueurs qui le voient, groupé en fin de tick ; rien n'est marqué à sauver.
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }

    /** Paquet de mise à jour : l'état forcé seul (toujours présent, pour qu'un retour à vide arrive aussi). */
    @Override
    public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this, (entity, registries) -> {
            CompoundTag tag = new CompoundTag();
            tag.putString(CLIP, clip);
            return tag;
        });
    }

    /** Envoi du chunk : l'état forcé seulement s'il y en a un. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (!clip.isEmpty()) {
            tag.putString(CLIP, clip);
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        clip = tag.getString(CLIP);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection connection,
                             net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,
                             HolderLookup.Provider registries) {
        clip = packet.getTag().getString(CLIP);
    }

    public boolean openedBy(UUID player) {
        return opened.contains(player);
    }

    /** @return vrai à la première ouverture de ce joueur */
    public boolean markOpened(UUID player) {
        if (opened.size() >= MAX_OPENED || !opened.add(player)) {
            return false;
        }
        setChanged();
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (UUID id : opened) {
            list.add(NbtUtils.createUUID(id));
        }
        tag.put(OPENED, list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        opened.clear();
        ListTag list = tag.getList(OPENED, Tag.TAG_INT_ARRAY);
        for (int i = 0; i < list.size() && i < MAX_OPENED; i++) {
            opened.add(NbtUtils.loadUUID(list.get(i)));
        }
    }
}
