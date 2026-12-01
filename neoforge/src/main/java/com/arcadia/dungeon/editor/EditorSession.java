package com.arcadia.dungeon.editor;

import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.marker.Marker;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Une pièce en cours d'édition : qui l'édite, d'où elle vient, où elle est posée, et ses marqueurs
 * tels que l'opérateur les a modifiés (en blocs locaux). Vit sur le serveur seul, jusqu'à la fermeture.
 *
 * @param slot emplacement de l'atelier, -1 hors atelier (GameTests)
 */
public final class EditorSession {

    private final UUID player;
    private final ResourceLocation kit;
    private final ServerLevel level;
    private final BlockPos origin;
    private final int slot;
    private PieceDefinition piece;
    private int kitVersion;
    private final List<Marker> markers;

    EditorSession(UUID player, ResourceLocation kit, int kitVersion, PieceDefinition piece, ServerLevel level,
                  BlockPos origin, int slot) {
        this.player = player;
        this.kit = kit;
        this.kitVersion = kitVersion;
        this.piece = piece;
        this.level = level;
        this.origin = origin.immutable();
        this.slot = slot;
        this.markers = new ArrayList<>(piece.markers());
    }

    public UUID player() {
        return player;
    }

    public ResourceLocation kit() {
        return kit;
    }

    public PieceDefinition piece() {
        return piece;
    }

    public int kitVersion() {
        return kitVersion;
    }

    public ServerLevel level() {
        return level;
    }

    public BlockPos origin() {
        return origin;
    }

    public int slot() {
        return slot;
    }

    /** Copie des marqueurs actuels. */
    public List<Marker> markers() {
        return List.copyOf(markers);
    }

    List<Marker> editableMarkers() {
        return markers;
    }

    /** Clé d'unicité : une seule session par pièce. */
    String key() {
        return key(kit, piece.id());
    }

    static String key(ResourceLocation kit, String piece) {
        return kit + "/" + piece;
    }

    private boolean dirty;

    /** Vrai si la pièce a changé (marqueurs ou blocs) depuis son ouverture ou son dernier enregistrement. */
    public boolean dirty() {
        return dirty;
    }

    void edited() {
        dirty = true;
    }

    void clean() {
        dirty = false;
    }

    void saved(PieceDefinition piece, int kitVersion) {
        this.piece = piece;
        this.kitVersion = kitVersion;
    }

    /** Étendue de la pièce dans le monde. */
    public BoundingBox box() {
        return new BoundingBox(origin.getX(), origin.getY(), origin.getZ(),
                origin.getX() + piece.widthBlocks() - 1, origin.getY() + piece.heightBlocks() - 1,
                origin.getZ() + piece.depthBlocks() - 1);
    }

    /** La pièce et un bloc autour : chunks tenus, vidée à l'ouverture et à la fermeture. */
    BoundingBox margin() {
        return box().inflatedBy(1);
    }

    /** Dans l'ouverture de la première porte, au sol : toujours libre dans une pièce valide. */
    BlockPos entrance() {
        List<com.arcadia.dungeon.core.kit.Exit> exits = piece.exits();
        if (exits.isEmpty()) {
            return origin.offset(piece.widthBlocks() / 2, com.arcadia.dungeon.core.kit.Doors.FLOOR + 1,
                    piece.depthBlocks() / 2);
        }
        List<BlockPoint> opening = com.arcadia.dungeon.core.kit.Doors.opening(exits.getFirst());
        // Colonne du milieu, bloc du bas (l'ordre est : le long du mur, puis la hauteur).
        return world(opening.get((com.arcadia.dungeon.core.kit.Doors.LAST - com.arcadia.dungeon.core.kit.Doors.FIRST + 1)
                / 2 * com.arcadia.dungeon.core.kit.Doors.HEIGHT));
    }

    public BlockPoint local(BlockPos world) {
        return new BlockPoint(world.getX() - origin.getX(), world.getY() - origin.getY(), world.getZ() - origin.getZ());
    }

    public BlockPos world(BlockPoint local) {
        return origin.offset(local.x(), local.y(), local.z());
    }

    public boolean inside(BlockPoint local) {
        return local.x() >= 0 && local.y() >= 0 && local.z() >= 0
                && local.x() < piece.widthBlocks() && local.y() < piece.heightBlocks() && local.z() < piece.depthBlocks();
    }
}
