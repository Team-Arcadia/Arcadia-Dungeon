package com.arcadia.dungeon.world;

import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.generation.TrapDraw;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.kit.Points;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Les marqueurs d'une instance en coordonnées du monde, calculés une fois à la construction : tournés
 * avec leur pièce, pièges tirés selon la seed ({@link TrapDraw}), puis décalés à l'origine du donjon.
 * Lecture seule.
 */
public final class InstanceMarkers {

    public static final InstanceMarkers EMPTY = new InstanceMarkers(List.of(), Map.of(), Map.of());

    /**
     * Un marqueur posé.
     *
     * @param room   index de la pièce dans le plan
     * @param marker marqueur en coordonnées du monde
     */
    public record Placed(int room, Marker marker, BlockPos min, BlockPos max) {

        public static Placed of(int room, Marker world) {
            return new Placed(room, world, at(world.min()), at(world.max()));
        }

        public String id() {
            return marker.id();
        }

        public MarkerType type() {
            return marker.type();
        }
    }

    /**
     * Point d'apparition d'un mob de salle.
     *
     * @param entity type imposé par le marqueur, {@code null} : celui tiré pour la salle
     */
    public record SpawnPoint(BlockPos pos, String entity) {}

    private final List<Placed> all;
    private final Map<Integer, List<SpawnPoint>> spawns;
    private final Map<Integer, BlockPos> bossSpawns;

    private InstanceMarkers(List<Placed> all, Map<Integer, List<SpawnPoint>> spawns, Map<Integer, BlockPos> bossSpawns) {
        this.all = List.copyOf(all);
        this.spawns = Map.copyOf(spawns);
        this.bossSpawns = Map.copyOf(bossSpawns);
    }

    public static InstanceMarkers of(Layout layout, BlockPos origin) {
        BlockPoint offset = new BlockPoint(origin.getX(), origin.getY(), origin.getZ());
        List<Placed> all = new ArrayList<>();
        Map<Integer, List<SpawnPoint>> spawns = new HashMap<>();
        Map<Integer, BlockPos> bossSpawns = new HashMap<>();
        for (int room = 0; room < layout.pieces().size(); room++) {
            PlacedPiece piece = layout.pieces().get(room);
            List<SpawnPoint> points = new ArrayList<>();
            for (Marker marker : TrapDraw.markers(layout, room)) {
                Placed placed = Placed.of(room, marker.translate(offset));
                all.add(placed);
                if (marker.type() == MarkerType.MOB_SPAWN) {
                    // Le poids répète le point : les mobs de la salle s'y répartissent dans cet ordre.
                    for (int i = 0; i < marker.params().integer("weight"); i++) {
                        points.add(new SpawnPoint(placed.min(), marker.params().text("group")));
                    }
                } else if (marker.type() == MarkerType.BOSS_SPAWN) {
                    bossSpawns.putIfAbsent(room, placed.min());
                }
            }
            if (points.isEmpty()) {
                for (BlockPoint point : piece.points(Points.WAVE_SPAWNS)) {
                    points.add(new SpawnPoint(PreparedDungeon.at(origin, point), null));
                }
            }
            if (!points.isEmpty()) {
                spawns.put(room, List.copyOf(points));
            }
            if (!bossSpawns.containsKey(room) && !piece.points(Points.BOSS_SPAWNS).isEmpty()) {
                bossSpawns.put(room, PreparedDungeon.at(origin, piece.points(Points.BOSS_SPAWNS).getFirst()));
            }
        }
        return new InstanceMarkers(all, spawns, bossSpawns);
    }

    /** Tous les marqueurs typés, dans l'ordre du plan puis du manifeste. */
    public List<Placed> all() {
        return all;
    }

    /**
     * Points d'apparition des mobs d'une salle : ses {@code mob_spawn} répétés selon leur poids, sinon
     * ses points {@code wave_spawns}. Le i-ème mob va au point {@code i % size}.
     */
    public List<SpawnPoint> spawnPoints(int room) {
        return spawns.getOrDefault(room, List.of());
    }

    /** Point du boss : marqueur {@code boss_spawn}, sinon premier point {@code boss_spawns}. */
    public Optional<BlockPos> bossSpawn(int room) {
        return Optional.ofNullable(bossSpawns.get(room));
    }

    public Optional<Placed> find(int room, String id) {
        for (Placed placed : all) {
            if (placed.room() == room && placed.id().equals(id)) {
                return Optional.of(placed);
            }
        }
        return Optional.empty();
    }

    private static BlockPos at(BlockPoint point) {
        return new BlockPos(point.x(), point.y(), point.z());
    }
}
