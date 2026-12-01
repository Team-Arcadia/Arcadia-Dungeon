package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.block.DungeonChestBlock;
import com.arcadia.dungeon.block.ModBlocks;
import com.arcadia.dungeon.core.gear.ChestStyle;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Coffre de donjon marqué. Au début de la partie, ce qui est à sa place (coffre vanilla d'un ancien kit ou d'une
 * structure, ou rien) devient un coffre du mod ({@link DungeonChestBlock}), orienté comme le coffre remplacé ou comme
 * le marqueur ; l'ancien contenu est vidé. Les objets du marqueur (table de butin ou liste) ne sont plus mis dans un
 * conteneur partagé : chaque joueur tire les siens à sa première ouverture ({@link #rollItems}).
 */
public final class ChestMarker extends Mechanism {

    /** Objets vanilla d'un coffre au plus, par joueur. */
    public static final int MAX_ITEMS = 27;

    private final BlockPos pos;
    private boolean filled;

    ChestMarker(InstanceMarkers.Placed placed) {
        super(placed);
        this.pos = placed.min();
    }

    public BlockPos pos() {
        return pos;
    }

    /** Table de butin du coffre (paramètre {@code loot}), vide : table par défaut. */
    public String lootTable() {
        String id = placed.marker().params().text("loot");
        return id == null ? "" : id;
    }

    /** Vrai si le marqueur donne des objets vanilla (tirage d'essai au départ non vide). */
    public boolean isFilled() {
        return filled;
    }

    @Override
    void start(MarkerContext context) {
        ServerLevel level = context.level();
        convert(level, pos, facing(level.getBlockState(pos)));
        if (!(level.getBlockState(pos).getBlock() instanceof DungeonChestBlock)) {
            ArcadiaDungeon.LOGGER.warn("Marqueur {} : coffre non posé en {}", placed.id(), pos.toShortString());
            return;
        }
        MarkerParams params = placed.marker().params();
        boolean wanted = params.text("loot_table") != null || !params.items("items").isEmpty();
        filled = wanted && !rollItems(level, context.seed(), null).isEmpty();
        if (wanted && !filled) {
            ArcadiaDungeon.LOGGER.warn("Marqueur {} : coffre vide après tirage d'essai", placed.id());
        }
    }

    /**
     * Pose un coffre du mod en place de ce qui s'y trouve (coffre vanilla compris, vidé d'abord pour ne rien lâcher) ;
     * l'allure est mise ensuite par {@link ChestReveal}. Sans effet si le coffre du mod y est déjà.
     */
    public static void convert(ServerLevel level, BlockPos pos, Direction facing) {
        BlockState current = level.getBlockState(pos);
        if (current.getBlock() instanceof DungeonChestBlock) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof Container container) {
            container.clearContent();
        }
        level.setBlock(pos, DungeonChestBlock.state(facing, ChestStyle.COMMON), Block.UPDATE_CLIENTS);
    }

    private Direction facing(BlockState current) {
        if (current.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return current.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        Facing facing = placed.marker().facing();
        return facing == null ? Direction.NORTH : switch (facing) {
            case EAST -> Direction.EAST;
            case SOUTH -> Direction.SOUTH;
            case WEST -> Direction.WEST;
            default -> Direction.NORTH;
        };
    }

    /**
     * Objets vanilla de ce coffre pour un joueur : tirés dans la table du marqueur (graine : seed de la partie,
     * position, joueur), ou copie de sa liste. Liste neuve, {@value #MAX_ITEMS} piles au plus.
     *
     * @param player {@code null} : tirage d'essai
     */
    public List<ItemStack> rollItems(ServerLevel level, long seed, ServerPlayer player) {
        MarkerParams params = placed.marker().params();
        List<ItemStack> out = new ArrayList<>();
        String table = params.text("loot_table");
        if (table != null) {
            ResourceLocation id = ResourceLocation.tryParse(table);
            if (id == null) {
                return out;
            }
            LootTable loot = level.getServer().reloadableRegistries()
                    .getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
            LootParams.Builder builder = new LootParams.Builder(level)
                    .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos));
            if (player != null) {
                builder.withLuck(player.getLuck()).withParameter(LootContextParams.THIS_ENTITY, player);
            }
            long salt = player == null ? 0 : player.getUUID().getMostSignificantBits() ^ player.getUUID().getLeastSignificantBits();
            for (ItemStack stack : loot.getRandomItems(builder.create(LootContextParamSets.CHEST), seed * 31 + pos.asLong() + salt)) {
                if (!stack.isEmpty() && out.size() < MAX_ITEMS) {
                    out.add(stack);
                }
            }
            return out;
        }
        for (ParamSpec.ItemSpec spec : params.items("items")) {
            ResourceLocation id = ResourceLocation.tryParse(spec.item());
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
                ArcadiaDungeon.LOGGER.warn("Marqueur {} : objet inconnu {}", placed.id(), spec.item());
                continue;
            }
            Item item = BuiltInRegistries.ITEM.get(id);
            if (out.size() < MAX_ITEMS) {
                out.add(new ItemStack(item, Math.min(spec.count(), item.getDefaultMaxStackSize())));
            }
        }
        return out;
    }

    /** Vrai si le bloc à cette position est un coffre du mod (tests, conversion). */
    public static boolean isDungeonChest(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(ModBlocks.DUNGEON_CHEST.get());
    }
}
