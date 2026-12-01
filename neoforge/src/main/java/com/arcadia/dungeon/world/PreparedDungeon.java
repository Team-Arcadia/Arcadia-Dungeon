package com.arcadia.dungeon.world;

import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.kit.Points;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.ArrayList;
import java.util.List;

/** Un plan dont toutes les structures ont été chargées et vérifiées, prêt à être posé. */
public record PreparedDungeon(Layout layout, List<StructureTemplate> templates) {

    /** Vérifie tout avant de toucher au monde. */
    public static PreparedDungeon prepare(StructureTemplateManager manager, Layout layout) {
        List<StructureTemplate> templates = new ArrayList<>(layout.pieces().size());
        for (PlacedPiece piece : layout.pieces()) {
            PieceDefinition definition = piece.definition();
            ResourceLocation id = ResourceLocation.tryParse(definition.structure());
            StructureTemplate template = id == null ? null : manager.get(id).orElse(null);
            if (template == null) {
                throw new IllegalStateException("structure introuvable : " + definition.structure());
            }
            Vec3i expected = new Vec3i(definition.widthBlocks(), definition.heightBlocks(), definition.depthBlocks());
            if (!template.getSize().equals(expected)) {
                throw new IllegalStateException(definition.structure() + " mesure " + template.getSize().toShortString()
                        + " au lieu de " + expected.toShortString());
            }
            templates.add(template);
        }
        return new PreparedDungeon(layout, List.copyOf(templates));
    }

    public int size() {
        return templates.size();
    }

    public void place(ServerLevel level, BlockPos origin, int index) {
        PlacedPiece piece = layout.pieces().get(index);
        PieceDefinition definition = piece.definition();
        BlockPos corner = at(origin, piece.blockOrigin());
        BlockPos position = at(corner, Grid.placementOffset(
                definition.widthBlocks(), definition.depthBlocks(), piece.rotation()));
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation(piece.rotation()));
        // Le contenu des coffres dépend de la seed et de la pièce.
        RandomSource random = RandomSource.create(layout.seed() * 31 + index);
        if (!templates.get(index).placeInWorld(level, position, position, settings, random, Block.UPDATE_CLIENTS)) {
            throw new IllegalStateException("pose impossible : " + definition.structure() + " en "
                    + position.toShortString());
        }
    }

    /**
     * Pose découpée d'une pièce (même résultat que {@link #place} une fois la passe des formes faite) : drapeaux
     * sans voisins, même graine de butin.
     */
    public TemplatePlacement placement(BlockPos origin, int index) {
        PlacedPiece piece = layout.pieces().get(index);
        PieceDefinition definition = piece.definition();
        BlockPos position = at(at(origin, piece.blockOrigin()), Grid.placementOffset(
                definition.widthBlocks(), definition.depthBlocks(), piece.rotation()));
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation(piece.rotation()));
        return new TemplatePlacement(templates.get(index), position, settings,
                RandomSource.create(layout.seed() * 31 + index));
    }

    /** Chunks réellement occupés par les pièces (pas toute la boîte englobante). */
    public long[] occupiedChunks(BlockPos origin) {
        List<BoundingBox> boxes = new ArrayList<>(layout.pieces().size());
        for (int i = 0; i < layout.pieces().size(); i++) {
            boxes.add(pieceBounds(origin, i));
        }
        return InstanceChunks.chunksOf(boxes);
    }

    /** Premier point d'apparition des joueurs. */
    public BlockPos playerSpawn(BlockPos origin) {
        return at(origin, layout.start().points(Points.PLAYER_SPAWNS).getFirst());
    }

    /** Marqueurs typés et points de mobs en coordonnées du monde, pour une instance posée en {@code origin}. */
    public InstanceMarkers markers(BlockPos origin) {
        return InstanceMarkers.of(layout, origin);
    }

    /** Étendue de tout le donjon, en blocs. */
    public BoundingBox bounds(BlockPos origin) {
        List<Cell> cells = new ArrayList<>();
        layout.pieces().forEach(piece -> cells.addAll(piece.footprint()));
        return cellBox(origin, cells);
    }

    /** Étendue d'une pièce, en blocs. */
    public BoundingBox pieceBounds(BlockPos origin, int index) {
        return cellBox(origin, layout.pieces().get(index).footprint());
    }

    private static BoundingBox cellBox(BlockPos origin, List<Cell> cells) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Cell cell : cells) {
            minX = Math.min(minX, cell.x());
            minY = Math.min(minY, cell.y());
            minZ = Math.min(minZ, cell.z());
            maxX = Math.max(maxX, cell.x());
            maxY = Math.max(maxY, cell.y());
            maxZ = Math.max(maxZ, cell.z());
        }
        return new BoundingBox(
                origin.getX() + minX * Grid.CELL, origin.getY() + minY * Grid.CELL, origin.getZ() + minZ * Grid.CELL,
                origin.getX() + (maxX + 1) * Grid.CELL - 1, origin.getY() + (maxY + 1) * Grid.CELL - 1,
                origin.getZ() + (maxZ + 1) * Grid.CELL - 1);
    }

    public static BlockPos at(BlockPos origin, BlockPoint offset) {
        return origin.offset(offset.x(), offset.y(), offset.z());
    }

    private static Rotation rotation(int quarterTurns) {
        return switch (quarterTurns) {
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }
}
