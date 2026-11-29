package com.arcadia.dungeon.core.run;

import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.kit.Points;
import com.arcadia.dungeon.core.kit.PieceKind;
import com.arcadia.dungeon.core.kit.marker.MarkerType;

import java.util.ArrayList;
import java.util.List;

/** Les salles d'un plan qui comptent dans une partie. */
public final class RunRooms {

    private RunRooms() {}

    /**
     * Index, dans {@code layout.pieces()}, des pièces à vider : celles qui ont des points
     * {@code wave_spawns} ou des marqueurs {@code mob_spawn}, hors départ et salle du boss.
     */
    public static List<Integer> combatRooms(Layout layout) {
        List<Integer> rooms = new ArrayList<>();
        for (int i = 0; i < layout.pieces().size(); i++) {
            PlacedPiece piece = layout.pieces().get(i);
            PieceKind kind = piece.definition().kind();
            if (kind != PieceKind.START && kind != PieceKind.BOSS
                    && (!piece.definition().points(Points.WAVE_SPAWNS).isEmpty()
                        || piece.definition().hasMarker(MarkerType.MOB_SPAWN))) {
                rooms.add(i);
            }
        }
        return List.copyOf(rooms);
    }
}
