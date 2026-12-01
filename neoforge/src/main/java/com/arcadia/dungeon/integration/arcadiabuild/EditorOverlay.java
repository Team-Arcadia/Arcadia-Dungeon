package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.kit.Doors;
import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.net.EditorState;
import fr.arcadia.build.api.PreviewShape;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Surimpressions de la pièce en édition : contour, grille des cellules de 16 blocs, ouvertures des
 * portes, un cadre et une étiquette par marqueur (couleur par famille), une ligne par lien. Recalculées
 * seulement quand un nouvel état arrive.
 */
final class EditorOverlay {

    static final int OUTLINE = 0xFFE8E4DA;
    static final int GRID = 0x80808898;
    static final int DOOR = 0xFF46E08A;
    static final int SPAWN = 0xFFFF5A5A;
    static final int LOOT = 0xFFFFC447;
    static final int TRAP = 0xFFFF8A2A;
    static final int PASSAGE = 0xFF4CC3FF;
    static final int WAVE = 0xFFC77DFF;

    private static int cachedRevision = -1;
    private static String cachedSelected;
    private static List<PreviewShape> cached = List.of();

    private EditorOverlay() {}

    static List<PreviewShape> shapes() {
        if (cachedRevision != EditorClientState.revision() || !java.util.Objects.equals(cachedSelected, EditorClient.selected)) {
            cachedRevision = EditorClientState.revision();
            cachedSelected = EditorClient.selected;
            cached = EditorClientState.active() ? List.copyOf(build(EditorClientState.state())) : List.of();
        }
        return cached;
    }

    static int color(MarkerType type) {
        return switch (type) {
            case MOB_SPAWN, BOSS_SPAWN -> SPAWN;
            case CHEST, REST_POINT, FRAGMENT -> LOOT;
            case WAVE_TRIGGER -> WAVE;
            case HIDDEN_DOOR, LEVER, TRIGGER_ZONE -> PASSAGE;
            default -> type.isTrap() ? TRAP : PASSAGE;
        };
    }

    private static List<PreviewShape> build(EditorState s) {
        List<PreviewShape> shapes = new ArrayList<>();
        BlockPos o = s.origin();
        shapes.add(PreviewShape.box(new AABB(o.getX(), o.getY(), o.getZ(),
                o.getX() + s.sizeX(), o.getY() + s.sizeY(), o.getZ() + s.sizeZ()), OUTLINE));
        if (s.sizeX() > Grid.CELL || s.sizeY() > Grid.CELL || s.sizeZ() > Grid.CELL) {
            for (int x = 0; x < s.sizeX(); x += Grid.CELL) {
                for (int y = 0; y < s.sizeY(); y += Grid.CELL) {
                    for (int z = 0; z < s.sizeZ(); z += Grid.CELL) {
                        shapes.add(PreviewShape.box(new AABB(o.getX() + x, o.getY() + y, o.getZ() + z,
                                o.getX() + x + Grid.CELL, o.getY() + y + Grid.CELL, o.getZ() + z + Grid.CELL)
                                .deflate(0.02), GRID));
                    }
                }
            }
        }
        shapes.add(PreviewShape.label(new Vec3(o.getX() + s.sizeX() / 2.0, o.getY() + s.sizeY() + 1.0,
                o.getZ() + s.sizeZ() / 2.0), s.kit() + " / " + s.piece() + " (v" + s.version() + ")", OUTLINE));
        for (Exit exit : EditorClientState.exits()) {
            BlockPoint[] b = Doors.bounds(exit);
            AABB door = AABB.encapsulatingFullBlocks(EditorClient.world(b[0]), EditorClient.world(b[1]));
            shapes.add(PreviewShape.box(door, DOOR));
            shapes.add(PreviewShape.label(door.getCenter(), exit.side().name().toLowerCase(Locale.ROOT), DOOR));
        }
        List<Marker> markers = EditorClientState.markers();
        int[] cells = {SpawnEditor.CELLS_TOTAL};
        for (Marker m : markers) {
            SpawnEditor.shapes(m, shapes, cells);
            int argb = color(m.type());
            AABB box = AABB.encapsulatingFullBlocks(EditorClient.world(m.min()), EditorClient.world(m.max()))
                    .deflate(0.04);
            shapes.add(PreviewShape.box(box, argb));
            if (m.id().equals(EditorClient.selected)) {
                shapes.add(PreviewShape.box(box.inflate(0.12), 0xFFFFFFFF));
            }
            String facing = m.facing() == null ? "" : " [" + m.facing().id() + "]";
            shapes.add(PreviewShape.label(new Vec3(box.getCenter().x, box.maxY + 0.4, box.getCenter().z),
                    m.type().id() + " : " + m.id() + facing, argb));
            for (String link : m.links()) {
                Marker target = EditorClientState.marker(link);
                if (target != null) {
                    shapes.add(PreviewShape.line(List.of(center(m), center(target)), argb));
                }
            }
        }
        return shapes;
    }

    private static BlockPos center(Marker m) {
        return EditorClient.world(new BlockPoint((m.min().x() + m.max().x()) / 2, (m.min().y() + m.max().y()) / 2,
                (m.min().z() + m.max().z()) / 2));
    }
}
