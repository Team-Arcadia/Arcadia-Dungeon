package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.MarkerParams;
import com.arcadia.dungeon.core.kit.marker.ParamSpec;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

/**
 * Coffre rempli au début de la partie : par la table de butin du marqueur (tirage selon la seed de la
 * partie et la position) ou par sa liste d'objets. Sans coffre à cet endroit, un coffre est posé.
 */
public final class ChestMarker extends Mechanism {

    private final BlockPos pos;
    private boolean filled;

    ChestMarker(InstanceMarkers.Placed placed) {
        super(placed);
        this.pos = placed.min();
    }

    public BlockPos pos() {
        return pos;
    }

    public boolean isFilled() {
        return filled;
    }

    @Override
    void start(MarkerContext context) {
        ServerLevel level = context.level();
        if (!(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity)) {
            Facing facing = placed.marker().facing();
            Direction direction = facing == null ? Direction.NORTH : switch (facing) {
                case EAST -> Direction.EAST;
                case SOUTH -> Direction.SOUTH;
                case WEST -> Direction.WEST;
                default -> Direction.NORTH;
            };
            level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, direction), Block.UPDATE_CLIENTS);
        }
        if (!(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity chest)) {
            ArcadiaDungeon.LOGGER.warn("Marqueur {} : aucun coffre en {}", placed.id(), pos.toShortString());
            return;
        }
        chest.clearContent();
        MarkerParams params = placed.marker().params();
        String table = params.text("loot_table");
        if (table != null) {
            chest.setLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse(table)),
                    context.seed() * 31 + pos.asLong());
            chest.unpackLootTable(null);
        } else {
            int slot = 0;
            for (ParamSpec.ItemSpec spec : params.items("items")) {
                ResourceLocation id = ResourceLocation.parse(spec.item());
                if (!BuiltInRegistries.ITEM.containsKey(id)) {
                    ArcadiaDungeon.LOGGER.warn("Marqueur {} : objet inconnu {}", placed.id(), spec.item());
                    continue;
                }
                Item item = BuiltInRegistries.ITEM.get(id);
                if (slot < chest.getContainerSize()) {
                    chest.setItem(slot++, new ItemStack(item, Math.min(spec.count(), item.getDefaultMaxStackSize())));
                }
            }
        }
        chest.setChanged();
        filled = !chest.isEmpty();
        if (!filled) {
            ArcadiaDungeon.LOGGER.warn("Marqueur {} : coffre vide après remplissage ({})", placed.id(),
                    table != null ? "table " + table : "liste");
        }
    }
}
